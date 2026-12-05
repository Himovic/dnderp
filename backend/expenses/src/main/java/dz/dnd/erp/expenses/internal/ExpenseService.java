package dz.dnd.erp.expenses.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.hr.Employees;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Expense reports: lines checked against the per-category limits ({@code expenses.limits}, mileage at
 * {@code expenses.km-rate}); a receipt is required above {@code expenses.receipt-threshold}; over-limit lines need a
 * justification; approval by the employee's manager (or the expense validator), never by the requester; accounting
 * control posts the report (expense accounts by category, cost centre of the employee's unit); reimbursement by
 * treasury, by another user than the approver and the controller.
 */
@Service
@Transactional
public class ExpenseService {

  private static final Set<String> CATEGORIES = Set.of("MEAL", "HOTEL", "TRANSPORT", "MILEAGE", "OTHER");

  public record Line(LocalDate date, String category, String description, BigDecimal quantity, BigDecimal amount,
      BigDecimal vat, String justification) {
  }

  private final JdbcTemplate jdbc;
  private final Employees employees;
  private final Ledger ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final DocumentStore documents;
  private final CurrentUserProvider users;

  ExpenseService(JdbcTemplate jdbc, Employees employees, Ledger ledger, AccessControl access, SegregationOfDuties sod,
      ControlRules rules, Parameters parameters, NumberingService numbering, AuditTrail audit,
      Notifications notifications, DocumentStore documents, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.employees = employees;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.notifications = notifications;
    this.documents = documents;
    this.users = users;
  }

  private String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  private Map<String, Object> lock(UUID id) {
    return jdbc.queryForList("SELECT * FROM expenses.expense_report WHERE id = ? FOR UPDATE", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "expense_report", id));
  }

  private static void requireStatus(Map<String, Object> r, String status) {
    if (!status.equals(r.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "EXP_STATUS_INVALID", r.get("number"), r.get("status"));
    }
  }

  private static Map<String, String> pairs(String spec) {
    Map<String, String> m = new LinkedHashMap<>();
    for (String p : spec.split(",")) {
      String[] kv = p.trim().split(":");
      if (kv.length == 2) {
        m.put(kv[0].trim(), kv[1].trim());
      }
    }
    return m;
  }

  /** New report of the connected employee (self-service). */
  public UUID create(UUID companyId, String title) {
    access.require("expenses:report:create");
    Employees.EmployeeView e = employees.byUsername(companyId, me()).orElseThrow(() -> new BusinessException(
        "EXP_NO_EMPLOYEE_FILE"));
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO expenses.expense_report (id, company_id, number, employee_id, title, created_by, "
        + "created_at) VALUES (?, ?, ?, ?, ?, ?, now())", id, companyId, numbering.next(companyId, "EXPENSE_REPORT",
            LocalDate.now()), e.id(), title, me());
    return id;
  }

  /** Line of a draft report; mileage lines are valued at the kilometre rate. */
  public Map<String, Object> addLine(UUID reportId, Line l) {
    access.require("expenses:report:create");
    Map<String, Object> r = lock(reportId);
    requireStatus(r, "DRAFT");
    if (!me().equals(r.get("created_by"))) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    }
    if (!CATEGORIES.contains(l.category())) {
      throw new BusinessException("EXP_CATEGORY_INVALID", l.category());
    }
    UUID company = (UUID) r.get("company_id");
    BigDecimal amount = l.amount();
    if ("MILEAGE".equals(l.category())) {
      amount = (l.quantity() == null ? BigDecimal.ZERO : l.quantity()).multiply(new BigDecimal(parameters.string(
          "expenses.km-rate", company, "20"))).setScale(2, RoundingMode.HALF_UP);
    }
    if (amount == null || amount.signum() <= 0 || l.description() == null || l.description().isBlank()) {
      throw new BusinessException("EXP_LINE_INVALID");
    }
    String limit = pairs(parameters.string("expenses.limits", company, "MEAL:2500,HOTEL:12000,OTHER:5000"))
        .get(l.category());
    boolean over = limit != null && amount.compareTo(new BigDecimal(limit)) > 0;
    jdbc.update("INSERT INTO expenses.expense_line (id, report_id, expense_date, category, description, quantity, "
        + "amount, vat, over_policy, justification) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), reportId,
        l.date(), l.category(), l.description(), l.quantity(), amount, l.vat() == null ? BigDecimal.ZERO : l.vat(),
        over, l.justification());
    jdbc.update("UPDATE expenses.expense_report SET total = (SELECT coalesce(sum(amount), 0) FROM "
        + "expenses.expense_line "
        + "WHERE report_id = ?), version = version + 1 WHERE id = ?", reportId, reportId);
    return get(reportId);
  }

  public Map<String, Object> removeLine(UUID reportId, UUID lineId) {
    access.require("expenses:report:create");
    Map<String, Object> r = lock(reportId);
    requireStatus(r, "DRAFT");
    if (!me().equals(r.get("created_by"))) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    }
    jdbc.update("DELETE FROM expenses.expense_line WHERE id = ? AND report_id = ?", lineId, reportId);
    jdbc.update("UPDATE expenses.expense_report SET total = (SELECT coalesce(sum(amount), 0) FROM "
        + "expenses.expense_line "
        + "WHERE report_id = ?), version = version + 1 WHERE id = ?", reportId, reportId);
    return get(reportId);
  }

  public Map<String, Object> attachReceipt(UUID reportId, UUID lineId, String filename, String contentType,
      byte[] content) {
    access.require("expenses:report:create");
    Map<String, Object> r = lock(reportId);
    documents.attach((UUID) r.get("company_id"), "ExpenseLine", lineId.toString(), "RECEIPT", "Justificatif "
        + r.get("number"), filename, contentType, content);
    return get(reportId);
  }

  /** Submission: receipts above the threshold and justifications of over-limit lines are mandatory. */
  public Map<String, Object> submit(UUID reportId) {
    access.require("expenses:report:create");
    Map<String, Object> r = lock(reportId);
    requireStatus(r, "DRAFT");
    UUID company = (UUID) r.get("company_id");
    List<Map<String, Object>> lines = jdbc.queryForList("SELECT * FROM expenses.expense_line WHERE report_id = ?",
        reportId);
    if (lines.isEmpty()) {
      throw new BusinessException("EXP_LINE_INVALID");
    }
    BigDecimal threshold = new BigDecimal(parameters.string("expenses.receipt-threshold", company, "1000"));
    List<String> noReceipt = new ArrayList<>();
    List<String> unjustified = new ArrayList<>();
    for (Map<String, Object> l : lines) {
      if (((BigDecimal) l.get("amount")).compareTo(threshold) > 0 && !"MILEAGE".equals(l.get("category"))
          && !documents.hasDocument("ExpenseLine", l.get("id").toString(), "RECEIPT")) {
        noReceipt.add((String) l.get("description"));
      }
      if (Boolean.TRUE.equals(l.get("over_policy")) && (l.get("justification") == null
          || ((String) l.get("justification")).trim().length() < 15)) {
        unjustified.add((String) l.get("description"));
      }
    }
    rules.enforce("EXP_RECEIPT_REQUIRED", company, !noReceipt.isEmpty(), r.get("number"), String.join(", ",
        noReceipt));
    rules.enforce("EXP_POLICY_EXCEEDED", company, !unjustified.isEmpty(), r.get("number"), String.join(", ",
        unjustified));
    jdbc.update("UPDATE expenses.expense_report SET status = 'SUBMITTED', submitted_at = now(), version = version + 1 "
        + "WHERE id = ?", reportId);
    Employees.EmployeeView e = employees.find((UUID) r.get("employee_id")).orElseThrow();
    if (e.managerUsername() != null) {
      notifications.notifyUser(e.managerUsername(), "EXPENSES", "Note de frais à approuver : " + r.get("number"),
          e.fullName() + " — " + r.get("total") + " DA", "/expenses");
    }
    audit.record("expenses", "ExpenseReport", (String) r.get("number"), "SUBMIT", Map.of("status", "DRAFT"),
        Map.of("status", "SUBMITTED", "total", String.valueOf(r.get("total"))), null, company);
    return get(reportId);
  }

  /** Approval by the employee's manager (or an expense validator), never by the requester. */
  public Map<String, Object> approve(UUID reportId, boolean approve, String comment) {
    Map<String, Object> r = lock(reportId);
    requireStatus(r, "SUBMITTED");
    Employees.EmployeeView e = employees.find((UUID) r.get("employee_id")).orElseThrow();
    if (!me().equals(e.managerUsername())) {
      access.require("expenses:report:validate");
    }
    sod.assertDistinct("EXP_APPROVAL", (String) r.get("created_by"), me());
    if (!approve && (comment == null || comment.trim().length() < 10)) {
      throw new BusinessException("REASON_REQUIRED");
    }
    String status = approve ? "APPROVED" : "REJECTED";
    jdbc.update("UPDATE expenses.expense_report SET status = ?, approved_by = ?, approved_at = now(), decision_comment "
        + "= ?, version = version + 1 WHERE id = ?", status, me(), comment, reportId);
    audit.record("expenses", "ExpenseReport", (String) r.get("number"), "APPROVE", Map.of("status", "SUBMITTED"),
        Map.of("status", status), comment, (UUID) r.get("company_id"));
    return get(reportId);
  }

  /** Accounting control: the report is posted (expense account per category, cost centre of the unit). */
  public Map<String, Object> check(UUID reportId) {
    access.require("expenses:control:validate");
    Map<String, Object> r = lock(reportId);
    requireStatus(r, "APPROVED");
    sod.assertDistinct("EXP_APPROVAL", (String) r.get("created_by"), me());
    UUID company = (UUID) r.get("company_id");
    Employees.EmployeeView e = employees.find((UUID) r.get("employee_id")).orElseThrow();
    Map<String, String> accounts = pairs(parameters.string("expenses.accounts", company, "MEAL:625,HOTEL:625,"
        + "TRANSPORT:625,MILEAGE:625,OTHER:625"));
    for (Map<String, Object> c : jdbc.queryForList("SELECT category, sum(amount) AS total, sum(vat) AS vat FROM "
        + "expenses.expense_line WHERE report_id = ? GROUP BY category ORDER BY category", reportId)) {
      BigDecimal total = (BigDecimal) c.get("total");
      BigDecimal vat = (BigDecimal) c.get("vat");
      ledger.post(new Ledger.PostingRequest(company, "EXPENSE_REPORT", LocalDate.now(), (String) r.get("number"),
          "Note de frais " + r.get("number") + " — " + e.fullName(), null, null, Map.of("net", total.subtract(vat),
              "vat", vat, "total", total), Map.of("expenseAccount", accounts.getOrDefault((String) c.get("category"),
                  "625")), e.costCenter() == null ? Map.of() : Map.of("CC", e.costCenter()), "expenses",
          "ExpenseReport", reportId + "/" + c.get("category")));
    }
    jdbc.update("UPDATE expenses.expense_report SET status = 'CHECKED', checked_by = ?, checked_at = now(), version = "
        + "version + 1 WHERE id = ?", me(), reportId);
    audit.record("expenses", "ExpenseReport", (String) r.get("number"), "CHECK", Map.of("status", "APPROVED"),
        Map.of("status", "CHECKED"), null, company);
    return get(reportId);
  }

  /** Reimbursement by treasury, by another user than the approver and the controller. */
  public Map<String, Object> pay(UUID reportId) {
    access.require("expenses:payment:create");
    Map<String, Object> r = lock(reportId);
    requireStatus(r, "CHECKED");
    sod.assertDistinct("EXP_PAYMENT", (String) r.get("approved_by"), me());
    sod.assertDistinct("EXP_PAYMENT", (String) r.get("checked_by"), me());
    UUID company = (UUID) r.get("company_id");
    ledger.post(new Ledger.PostingRequest(company, "EXPENSE_PAYMENT", LocalDate.now(), (String) r.get("number"),
        "Remboursement " + r.get("number"), null, null, Map.of("value", (BigDecimal) r.get("total")),
        Map.of("bankAccount", parameters.string("expenses.bank-account", company, "512")), Map.of(), "expenses",
        "ExpensePayment", reportId.toString()));
    jdbc.update("UPDATE expenses.expense_report SET status = 'PAID', paid_by = ?, paid_at = now(), version = version + "
        + "1 WHERE id = ?", me(), reportId);
    audit.record("expenses", "ExpenseReport", (String) r.get("number"), "PAY", Map.of("status", "CHECKED"),
        Map.of("status", "PAID"), null, company);
    return get(reportId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID reportId) {
    Map<String, Object> r = new LinkedHashMap<>(jdbc.queryForMap("SELECT * FROM expenses.expense_report WHERE id = ?",
        reportId));
    Employees.EmployeeView e = employees.find((UUID) r.get("employee_id")).orElseThrow();
    if (!me().equals(r.get("created_by")) && !me().equals(e.managerUsername())) {
      access.require("expenses:report:read");
    }
    r.put("employee_name", e.fullName());
    r.put("lines", jdbc.queryForList("SELECT * FROM expenses.expense_line WHERE report_id = ? ORDER BY expense_date",
        reportId).stream().map(l -> {
          Map<String, Object> m = new LinkedHashMap<>(l);
          m.put("receipt", documents.hasDocument("ExpenseLine", l.get("id").toString(), "RECEIPT"));
          return m;
        }).toList());
    return r;
  }

  /** Reports of the company (validators, accounting, treasury) or the connected employee's own reports. */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, boolean mine, int page, int size) {
    if (!mine) {
      access.require("expenses:report:read");
    }
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    String st = status == null ? "" : status;
    String where = " FROM expenses.expense_report WHERE company_id = ? AND (? = '' OR status = ?) AND (? = FALSE OR "
        + "created_by = ?)";
    long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, companyId, st, st, mine, me());
    return new PageResponse<>(jdbc.queryForList("SELECT *" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
        companyId, st, st, mine, me(), s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }
}
