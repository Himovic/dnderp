package dz.dnd.erp.payroll.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.hr.Employees;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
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
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Monthly payroll (H2R PCI 2): pay items and dated income-tax brackets are parameters (defaults created at first use,
 * to be validated by the company's payroll expert); variable elements are capped (overtime); the run is computed from
 * the HR files and unpaid days, recomputable until validated; the validation — by another user than the calculator —
 * checks the variation of the payroll mass against the previous month and posts the payroll per cost centre; the
 * salary transfer is executed by treasury, never by the calculator. Exports: bank transfer list, CNAS declaration.
 */
@Service
@Transactional
public class PayrollService {

  private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

  public record Element(UUID employeeId, String itemCode, BigDecimal quantity, BigDecimal amount, String comment) {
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
  private final CurrentUserProvider users;

  PayrollService(JdbcTemplate jdbc, Employees employees, Ledger ledger, AccessControl access, SegregationOfDuties sod,
      ControlRules rules, Parameters parameters, NumberingService numbering, AuditTrail audit,
      CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.employees = employees;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  private BigDecimal decimal(String key, UUID company, String fallback) {
    return new BigDecimal(parameters.string(key, company, fallback));
  }

  /** Default pay items and income-tax brackets of a company (editable afterwards). */
  void ensureDefaults(UUID companyId) {
    jdbc.update("INSERT INTO payroll.pay_item (company_id, code, name, kind, contributory, taxable, hourly) VALUES "
        + "(?, 'OVERTIME', 'Heures supplémentaires', 'GAIN', TRUE, TRUE, TRUE), (?, 'BONUS', 'Prime de rendement', "
        + "'GAIN', TRUE, TRUE, FALSE), (?, 'MEAL', 'Indemnité de panier', 'GAIN', FALSE, TRUE, FALSE), (?, "
        + "'TRANSPORT', "
        + "'Indemnité de transport', 'GAIN', FALSE, TRUE, FALSE) ON CONFLICT DO NOTHING", companyId, companyId,
        companyId, companyId);
    Long brackets = jdbc.queryForObject("SELECT count(*) FROM payroll.tax_bracket WHERE company_id = ?", Long.class,
        companyId);
    if (brackets == 0) {
      Object[][] b = {{"0", "20000", "0"}, {"20000", "40000", "23"}, {"40000", "80000", "27"},
          {"80000", "160000", "30"}, {"160000", "320000", "33"}, {"320000", null, "35"}};
      for (Object[] r : b) {
        jdbc.update("INSERT INTO payroll.tax_bracket (id, company_id, valid_from, lower_bound, upper_bound, rate) "
            + "VALUES "
            + "(?, ?, DATE '2022-01-01', ?, ?, ?)", UUID.randomUUID(), companyId, new BigDecimal((String) r[0]),
            r[1] == null ? null : new BigDecimal((String) r[1]), new BigDecimal((String) r[2]));
      }
    }
  }

  // ------------------------------------------------------------------ variable elements

  /** Variable element of a month; overtime hours are capped by rule {@code PAY_OVERTIME_CAP} (PCI 2). */
  public UUID addElement(UUID companyId, LocalDate period, Element e) {
    access.require("payroll:element:create");
    ensureDefaults(companyId);
    LocalDate month = period.withDayOfMonth(1);
    requireOpen(companyId, month);
    Map<String, Object> item = jdbc.queryForList("SELECT * FROM payroll.pay_item WHERE company_id = ? AND code = ?",
        companyId, e.itemCode()).stream().findFirst().orElseThrow(() -> new BusinessException("PAY_ITEM_UNKNOWN",
            e.itemCode()));
    Employees.EmployeeView emp = employees.find(e.employeeId()).filter(x -> companyId.equals(x.companyId()))
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "employee", e.employeeId()));
    if (Boolean.TRUE.equals(item.get("hourly"))) {
      BigDecimal hours = jdbc.queryForObject("SELECT coalesce(sum(quantity), 0) FROM payroll.variable_element WHERE "
          + "company_id = ? AND period = ? AND employee_id = ? AND item_code = ?", BigDecimal.class, companyId, month,
          e.employeeId(), e.itemCode()).add(e.quantity() == null ? BigDecimal.ZERO : e.quantity());
      rules.enforceMax("PAY_OVERTIME_CAP", companyId, hours, emp.matricule(), hours.toPlainString());
    }
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO payroll.variable_element (id, company_id, employee_id, period, item_code, quantity, "
        + "amount, comment, recorded_by, recorded_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, now())", id, companyId,
        e.employeeId(), month, e.itemCode(), e.quantity(), e.amount(), e.comment(), me());
    audit.record("payroll", "VariableElement", emp.matricule() + "/" + month, "CREATE", null, Map.of("item",
        e.itemCode(), "quantity", String.valueOf(e.quantity()), "amount", String.valueOf(e.amount())), e.comment(),
        companyId);
    return id;
  }

  private void requireOpen(UUID companyId, LocalDate month) {
    String status = jdbc.queryForList("SELECT status FROM payroll.payroll_run WHERE company_id = ? AND period = ?",
        String.class, companyId, month).stream().findFirst().orElse(null);
    if (status != null && !"COMPUTED".equals(status)) {
      throw new BusinessException(HttpStatus.CONFLICT, "PAY_PERIOD_CLOSED", month);
    }
  }

  // ------------------------------------------------------------------ computation

  /** Income tax on the monthly taxable amount: brackets, allowance, exemption, rounded down to 10 DA. */
  BigDecimal irg(UUID companyId, LocalDate period, BigDecimal taxable) {
    if (taxable.compareTo(decimal("payroll.irg-exemption", companyId, "30000")) <= 0) {
      return BigDecimal.ZERO;
    }
    BigDecimal base = taxable.divide(BigDecimal.TEN, 0, RoundingMode.DOWN).multiply(BigDecimal.TEN);
    LocalDate from = jdbc.queryForObject("SELECT max(valid_from) FROM payroll.tax_bracket WHERE company_id = ? AND "
        + "valid_from <= ?", LocalDate.class, companyId, period);
    BigDecimal tax = BigDecimal.ZERO;
    for (Map<String, Object> b : jdbc.queryForList("SELECT * FROM payroll.tax_bracket WHERE company_id = ? AND "
        + "valid_from = ? ORDER BY lower_bound", companyId, from)) {
      BigDecimal lower = (BigDecimal) b.get("lower_bound");
      BigDecimal upper = (BigDecimal) b.get("upper_bound");
      if (base.compareTo(lower) <= 0) {
        break;
      }
      BigDecimal slice = (upper == null ? base : base.min(upper)).subtract(lower);
      tax = tax.add(slice.multiply((BigDecimal) b.get("rate")).divide(HUNDRED, 2, RoundingMode.HALF_UP));
    }
    BigDecimal allowance = tax.multiply(decimal("payroll.irg-allowance-rate", companyId, "40")).divide(HUNDRED, 2,
        RoundingMode.HALF_UP).max(decimal("payroll.irg-allowance-min", companyId, "1000"))
        .min(decimal("payroll.irg-allowance-max", companyId, "1500"));
    return tax.subtract(allowance).max(BigDecimal.ZERO).setScale(0, RoundingMode.DOWN).setScale(2);
  }

  /** Computes (or recomputes while not validated) the payroll of a month. */
  public Map<String, Object> compute(UUID companyId, LocalDate period) {
    access.require("payroll:run:create");
    ensureDefaults(companyId);
    LocalDate month = period.withDayOfMonth(1);
    Map<String, Object> existing = jdbc.queryForList("SELECT * FROM payroll.payroll_run WHERE company_id = ? AND "
        + "period "
        + "= ? FOR UPDATE", companyId, month).stream().findFirst().orElse(null);
    if (existing != null && !"COMPUTED".equals(existing.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PAY_PERIOD_CLOSED", month);
    }
    UUID runId = existing == null ? UUID.randomUUID() : (UUID) existing.get("id");
    if (existing != null) {
      jdbc.update("DELETE FROM payroll.payslip_line WHERE payslip_id IN (SELECT id FROM payroll.payslip WHERE run_id = "
          + "?)", runId);
      jdbc.update("DELETE FROM payroll.payslip WHERE run_id = ?", runId);
    } else {
      jdbc.update("INSERT INTO payroll.payroll_run (id, company_id, number, period, headcount, gross_total, "
          + "cnas_employee, cnas_employer, irg_total, net_total, computed_by, computed_at) VALUES (?, ?, ?, ?, 0, "
          + "0, 0, 0, "
          + "0, 0, ?, now())", runId, companyId, numbering.next(companyId, "PAYROLL_RUN", month), month, me());
    }
    BigDecimal daysPerMonth = decimal("payroll.days-per-month", companyId, "22");
    BigDecimal hoursPerMonth = decimal("payroll.hours-per-month", companyId, "173.33");
    BigDecimal overtimeRate = decimal("payroll.overtime-rate", companyId, "1.5");
    BigDecimal cnasRate = decimal("payroll.cnas-employee-rate", companyId, "9");
    BigDecimal employerRate = decimal("payroll.cnas-employer-rate", companyId, "26");
    BigDecimal ceiling = decimal("payroll.cnas-ceiling", companyId, "0");
    BigDecimal[] totals = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    int headcount = 0;
    for (Employees.EmployeeView e : employees.payable(companyId, month)) {
      List<Object[]> lines = new ArrayList<>();
      BigDecimal base = e.baseSalary();
      BigDecimal unpaid = employees.unpaidDays(e.id(), month);
      BigDecimal absence = base.multiply(unpaid).divide(daysPerMonth, 2, RoundingMode.HALF_UP).min(base);
      BigDecimal contributory = base.subtract(absence);
      BigDecimal taxableGains = BigDecimal.ZERO;
      BigDecimal deductions = BigDecimal.ZERO;
      lines.add(new Object[] {"BASE", "Salaire de base", base, null, base});
      if (absence.signum() > 0) {
        lines.add(new Object[] {"ABSENCE", "Absences non rémunérées", unpaid, null, absence.negate()});
      }
      for (Map<String, Object> v : jdbc.queryForList("SELECT v.item_code, i.name, i.kind, i.contributory, i.taxable, "
          + "i.hourly, sum(v.quantity) AS quantity, sum(v.amount) AS amount FROM payroll.variable_element v JOIN "
          + "payroll.pay_item i ON i.company_id = v.company_id AND i.code = v.item_code WHERE v.company_id = ? AND "
          + "v.period = ? AND v.employee_id = ? GROUP BY v.item_code, i.name, i.kind, i.contributory, i.taxable, "
          + "i.hourly ORDER BY v.item_code", companyId, month, e.id())) {
        BigDecimal amount;
        BigDecimal rate = null;
        if (Boolean.TRUE.equals(v.get("hourly"))) {
          rate = base.divide(hoursPerMonth, 4, RoundingMode.HALF_UP).multiply(overtimeRate);
          amount = ((BigDecimal) v.get("quantity")).multiply(rate).setScale(2, RoundingMode.HALF_UP);
        } else {
          amount = v.get("amount") == null ? BigDecimal.ZERO : (BigDecimal) v.get("amount");
        }
        if ("DEDUCTION".equals(v.get("kind"))) {
          deductions = deductions.add(amount);
          lines.add(new Object[] {v.get("item_code"), v.get("name"), null, null, amount.negate()});
          continue;
        }
        if (Boolean.TRUE.equals(v.get("contributory"))) {
          contributory = contributory.add(amount);
        } else if (Boolean.TRUE.equals(v.get("taxable"))) {
          taxableGains = taxableGains.add(amount);
        }
        lines.add(new Object[] {v.get("item_code"), v.get("name"), v.get("quantity"), rate, amount});
      }
      BigDecimal gross = contributory.add(taxableGains);
      BigDecimal cnasBase = ceiling.signum() > 0 ? contributory.min(ceiling) : contributory;
      BigDecimal cnas = cnasBase.multiply(cnasRate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
      BigDecimal employer = cnasBase.multiply(employerRate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
      BigDecimal taxable = gross.subtract(cnas);
      BigDecimal irg = irg(companyId, month, taxable);
      BigDecimal net = gross.subtract(cnas).subtract(irg).subtract(deductions);
      lines.add(new Object[] {"CNAS", "Retenue sécurité sociale", cnasBase, cnasRate, cnas.negate()});
      lines.add(new Object[] {"IRG", "Impôt sur le revenu (IRG)", taxable, null, irg.negate()});
      UUID slip = UUID.randomUUID();
      jdbc.update("INSERT INTO payroll.payslip (id, run_id, employee_id, matricule, full_name, cost_center, "
          + "base_salary, "
          + "unpaid_days, gross, cnas_base, cnas_employee, taxable, irg, net, cnas_employer, cnas_number, bank_rib) "
          + "VALUES "
          + "(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", slip, runId, e.id(), e.matricule(), e.fullName(),
          e.costCenter(), base, unpaid, gross, cnasBase, cnas, taxable, irg, net, employer, e.cnasNumber(),
          e.bankRib());
      int seq = 10;
      for (Object[] l : lines) {
        jdbc.update("INSERT INTO payroll.payslip_line (payslip_id, seq, code, label, base, rate, amount) VALUES (?, "
            + "?, ?, "
            + "?, ?, ?, ?)", slip, seq, l[0], l[1], l[2], l[3], l[4]);
        seq += 10;
      }
      totals[0] = totals[0].add(gross);
      totals[1] = totals[1].add(cnas);
      totals[2] = totals[2].add(employer);
      totals[3] = totals[3].add(irg);
      totals[4] = totals[4].add(net);
      headcount++;
    }
    BigDecimal previous = jdbc.queryForList("SELECT gross_total FROM payroll.payroll_run WHERE company_id = ? AND "
        + "period "
        + "< ? AND status IN ('VALIDATED', 'PAID') ORDER BY period DESC LIMIT 1", BigDecimal.class, companyId, month)
        .stream().findFirst().orElse(null);
    BigDecimal variation = previous == null || previous.signum() == 0 ? null : totals[0].subtract(previous)
        .multiply(HUNDRED).divide(previous, 2, RoundingMode.HALF_UP);
    jdbc.update("UPDATE payroll.payroll_run SET headcount = ?, gross_total = ?, cnas_employee = ?, cnas_employer = ?, "
        + "irg_total = ?, net_total = ?, previous_gross = ?, variation_pct = ?, computed_by = ?, computed_at = now(), "
        + "version = version + 1 WHERE id = ?", headcount, totals[0], totals[1], totals[2], totals[3], totals[4],
        previous, variation, me(), runId);
    audit.record("payroll", "PayrollRun", month.toString(), "COMPUTE", null, Map.of("headcount", headcount, "gross",
        totals[0].toPlainString(), "net", totals[4].toPlainString()), null, companyId);
    return run(runId);
  }

  /**
   * Validation (PCI 2): by another user than the calculator; a variation of the payroll mass beyond the threshold of
   * {@code PAY_MASS_VARIATION} needs a written justification; the payroll is posted per cost centre.
   */
  public Map<String, Object> validate(UUID runId, String justification) {
    access.require("payroll:run:validate");
    Map<String, Object> r = lock(runId);
    requireStatus(r, "COMPUTED");
    sod.assertDistinct("PAY_VALIDATION", (String) r.get("computed_by"), me());
    UUID company = (UUID) r.get("company_id");
    BigDecimal variation = (BigDecimal) r.get("variation_pct");
    boolean justified = justification != null && justification.trim().length() >= 20;
    if (variation != null && !justified) {
      rules.enforceMax("PAY_MASS_VARIATION", company, variation.abs(), r.get("period"), variation.toPlainString());
    }
    LocalDate month = ((java.sql.Date) r.get("period")).toLocalDate();
    BigDecimal deductions = jdbc.queryForObject("SELECT coalesce(sum(gross - cnas_employee - irg - net), 0) FROM "
        + "payroll.payslip WHERE run_id = ?", BigDecimal.class, runId);
    if (deductions.signum() != 0) {
      throw new BusinessException("PAY_DEDUCTIONS_NOT_POSTABLE", deductions.toPlainString());
    }
    // one entry per employee: the net due is kept in the employee sub-ledger (421)
    for (Map<String, Object> s : jdbc.queryForList("SELECT * FROM payroll.payslip WHERE run_id = ? ORDER BY matricule",
        runId)) {
      String cc = (String) s.get("cost_center");
      ledger.post(new Ledger.PostingRequest(company, "PAYROLL", month.withDayOfMonth(month.lengthOfMonth()),
          (String) r.get("number"), "Paie " + month.getMonthValue() + "/" + month.getYear() + " — " + s.get(
              "matricule"), (UUID) s.get("employee_id"), null, Map.of("gross", (BigDecimal) s.get("gross"),
                  "employerContributions", (BigDecimal) s.get("cnas_employer"), "socialContributions",
                  ((BigDecimal) s.get("cnas_employee")).add((BigDecimal) s.get("cnas_employer")), "irg",
                  (BigDecimal) s.get("irg"), "net", (BigDecimal) s.get("net")), Map.of(), cc == null ? Map.of()
                  : Map.of("CC", cc), "payroll", "Payslip", s.get("id").toString()));
    }
    jdbc.update("UPDATE payroll.payroll_run SET status = 'VALIDATED', validated_by = ?, validated_at = now(), "
        + "justification = ?, version = version + 1 WHERE id = ?", me(), justification, runId);
    audit.record("payroll", "PayrollRun", (String) r.get("number"), "VALIDATE", Map.of("status", "COMPUTED"),
        Map.of("status", "VALIDATED", "variation", String.valueOf(variation)), justification, company);
    return run(runId);
  }

  /** Salary transfer (PCI 2): executed by treasury, never by the calculator nor the validator. */
  public Map<String, Object> pay(UUID runId) {
    access.require("payroll:payment:create");
    Map<String, Object> r = lock(runId);
    requireStatus(r, "VALIDATED");
    sod.assertDistinct("PAY_PAYMENT", (String) r.get("computed_by"), me());
    sod.assertDistinct("PAY_PAYMENT", (String) r.get("validated_by"), me());
    UUID company = (UUID) r.get("company_id");
    LocalDate month = ((java.sql.Date) r.get("period")).toLocalDate();
    String bank = parameters.string("payroll.bank-account", company, "512");
    for (Map<String, Object> s : jdbc.queryForList("SELECT id, employee_id, matricule, net FROM payroll.payslip WHERE "
        + "run_id = ? AND net > 0 ORDER BY matricule", runId)) {
      ledger.post(new Ledger.PostingRequest(company, "PAYROLL_PAYMENT", LocalDate.now(), (String) r.get("number"),
          "Virement salaire " + month.getMonthValue() + "/" + month.getYear() + " — " + s.get("matricule"),
          (UUID) s.get("employee_id"), null, Map.of("value", (BigDecimal) s.get("net")), Map.of("bankAccount", bank),
          Map.of(), "payroll", "PayslipPayment", s.get("id").toString()));
    }
    jdbc.update("UPDATE payroll.payroll_run SET status = 'PAID', paid_by = ?, paid_at = now(), version = version + 1 "
        + "WHERE id = ?", me(), runId);
    audit.record("payroll", "PayrollRun", (String) r.get("number"), "PAY", Map.of("status", "VALIDATED"),
        Map.of("status", "PAID", "net", String.valueOf(r.get("net_total"))), null, company);
    return run(runId);
  }

  private Map<String, Object> lock(UUID runId) {
    return jdbc.queryForList("SELECT * FROM payroll.payroll_run WHERE id = ? FOR UPDATE", runId).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "payroll_run", runId));
  }

  private static void requireStatus(Map<String, Object> r, String status) {
    if (!status.equals(r.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PAY_STATUS_INVALID", r.get("number"), r.get("status"));
    }
  }

  // ------------------------------------------------------------------ queries and exports

  @Transactional(readOnly = true)
  public Map<String, Object> run(UUID runId) {
    access.require("payroll:run:read");
    Map<String, Object> r = new LinkedHashMap<>(jdbc.queryForMap("SELECT * FROM payroll.payroll_run WHERE id = ?",
        runId));
    r.put("payslips", jdbc.queryForList("SELECT id, employee_id, matricule, full_name, cost_center, base_salary, "
        + "unpaid_days, gross, cnas_employee, irg, net, cnas_employer FROM payroll.payslip WHERE run_id = ? ORDER BY "
        + "matricule", runId));
    return r;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> runs(UUID companyId, int page, int size) {
    access.require("payroll:run:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM payroll.payroll_run WHERE company_id = ?", Long.class,
        companyId);
    return new PageResponse<>(jdbc.queryForList("SELECT * FROM payroll.payroll_run WHERE company_id = ? ORDER BY "
        + "period "
        + "DESC LIMIT ? OFFSET ?", companyId, s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> payslip(UUID payslipId) {
    Map<String, Object> p = new LinkedHashMap<>(jdbc.queryForMap("SELECT s.*, r.period, r.number AS run_number, "
        + "r.status AS run_status FROM payroll.payslip s JOIN payroll.payroll_run r ON r.id = s.run_id WHERE s.id = ?",
        payslipId));
    if (!access.has("payroll:payslip:read")) {
      access.require("payroll:self:read");
      boolean own = employees.find((UUID) p.get("employee_id")).map(e -> me().equals(e.username())).orElse(false);
      if (!own || "COMPUTED".equals(p.get("run_status"))) {
        throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED");
      }
    }
    p.put("lines", jdbc.queryForList("SELECT * FROM payroll.payslip_line WHERE payslip_id = ? ORDER BY seq",
        payslipId));
    p.remove("bank_rib");
    return p;
  }

  /** Own payslips of the connected employee (self-service). */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> myPayslips(UUID companyId) {
    access.require("payroll:self:read");
    UUID employee = employees.byUsername(companyId, me()).map(Employees.EmployeeView::id)
        .orElseThrow(() -> new BusinessException("PAY_NO_EMPLOYEE_FILE"));
    return jdbc.queryForList("SELECT s.id, r.period, s.gross, s.net FROM payroll.payslip s JOIN payroll.payroll_run r "
        + "ON r.id = s.run_id WHERE s.employee_id = ? AND r.status IN ('VALIDATED', 'PAID') ORDER BY r.period DESC",
        employee);
  }

  /** Bank transfer list (RIB, net) of a validated run, for the treasury. */
  public String transferFile(UUID runId) {
    access.require("payroll:payment:read");
    StringBuilder csv = new StringBuilder("matricule;nom;rib;net\n");
    for (Map<String, Object> s : jdbc.queryForList("SELECT matricule, full_name, bank_rib, net FROM payroll.payslip "
        + "WHERE run_id = ? ORDER BY matricule", runId)) {
      csv.append(s.get("matricule")).append(';').append(s.get("full_name")).append(';').append(s.get("bank_rib"))
          .append(';').append(s.get("net")).append('\n');
    }
    audit.record("payroll", "PayrollRun", runId.toString(), "EXPORT_TRANSFER", null, Map.of(), null,
        jdbc.queryForObject("SELECT company_id FROM payroll.payroll_run WHERE id = ?", UUID.class, runId));
    return csv.toString();
  }

  /** Monthly CNAS declaration (RH-136 interface): contribution bases and amounts per insured person. */
  @Transactional(readOnly = true)
  public String cnasDeclaration(UUID runId) {
    access.require("payroll:run:read");
    StringBuilder csv = new StringBuilder("matricule;numero_assure;nom;assiette;part_salariale;part_patronale\n");
    for (Map<String, Object> s : jdbc.queryForList("SELECT matricule, cnas_number, full_name, cnas_base, "
        + "cnas_employee, cnas_employer FROM payroll.payslip WHERE run_id = ? ORDER BY matricule", runId)) {
      csv.append(s.get("matricule")).append(';').append(s.get("cnas_number")).append(';').append(s.get("full_name"))
          .append(';').append(s.get("cnas_base")).append(';').append(s.get("cnas_employee")).append(';')
          .append(s.get("cnas_employer")).append('\n');
    }
    return csv.toString();
  }
}
