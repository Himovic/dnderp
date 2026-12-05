package dz.dnd.erp.hr.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
 * Organisation, positions and hiring (H2R PCI 0), employee files and integration (PCI 1), career history and exits
 * (PCI 5): a hire needs a budgeted vacancy and a salary in the grade (out of grid only with a motivated HR decision),
 * never decided by its requester; an employee enters the payroll once another user validated the complete file;
 * an exit is closed once the discharge is signed and the security administration revoked the accesses.
 */
@Service
@Transactional
public class OrganisationService {

  public record EmployeeCommand(String matricule, String firstName, String lastName, LocalDate birthDate, String nin,
      String cnasNumber, UUID positionId, BigDecimal baseSalary, String contractType, LocalDate hireDate,
      LocalDate contractEnd, String username, String bankRib) {
  }

  private final JdbcTemplate jdbc;
  private final HrSupport support;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final DocumentStore documents;

  OrganisationService(JdbcTemplate jdbc, HrSupport support, AccessControl access, SegregationOfDuties sod,
      ControlRules rules, Parameters parameters, NumberingService numbering, AuditTrail audit,
      Notifications notifications, DocumentStore documents) {
    this.jdbc = jdbc;
    this.support = support;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.notifications = notifications;
    this.documents = documents;
  }

  // ------------------------------------------------------------------ organisation

  public UUID addOrgUnit(UUID companyId, String code, String name, UUID parentId, String manager, String costCenter) {
    access.require("hr:organisation:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO hr.org_unit (id, company_id, code, name, parent_id, manager_username, cost_center, "
        + "created_at) VALUES (?, ?, ?, ?, ?, ?, ?, now())", id, companyId, code, name, parentId, manager, costCenter);
    audit.record("hr", "OrgUnit", code, "CREATE", null, Map.of("manager", String.valueOf(manager)), null, companyId);
    return id;
  }

  public UUID addGrade(UUID companyId, String code, String name, BigDecimal min, BigDecimal max) {
    access.require("hr:organisation:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO hr.grade (id, company_id, code, name, min_salary, max_salary) VALUES (?, ?, ?, ?, ?, ?)",
        id, companyId, code, name, min, max);
    return id;
  }

  public UUID addPosition(UUID companyId, String code, String title, UUID orgUnitId, UUID gradeId, int headcount) {
    access.require("hr:organisation:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO hr.position (id, company_id, code, title, org_unit_id, grade_id, headcount_budget) VALUES "
        + "(?, ?, ?, ?, ?, ?, ?)", id, companyId, code, title, orgUnitId, gradeId, headcount);
    audit.record("hr", "Position", code, "CREATE", null, Map.of("headcount", headcount), null, companyId);
    return id;
  }

  /** Headcount plan change (history in the audit trail). */
  public void setHeadcount(UUID positionId, int headcount, String reason) {
    access.require("hr:organisation:update");
    HrSupport.requireText(reason, 10, "REASON_REQUIRED");
    Map<String, Object> p = support.row("position", positionId);
    jdbc.update("UPDATE hr.position SET headcount_budget = ? WHERE id = ?", headcount, positionId);
    audit.record("hr", "Position", (String) p.get("code"), "HEADCOUNT", Map.of("headcount", p.get("headcount_budget")),
        Map.of("headcount", headcount), reason, (UUID) p.get("company_id"));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> organisation(UUID companyId) {
    access.require("hr:organisation:read");
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("units", jdbc.queryForList("WITH RECURSIVE t AS (SELECT u.*, 0 AS depth, CAST(u.code AS VARCHAR(4000)) AS "
        + "path FROM hr.org_unit u WHERE u.company_id = ? AND u.parent_id IS NULL UNION ALL SELECT c.*, t.depth + 1, "
        + "CAST(t.path || '/' || c.code AS VARCHAR(4000)) FROM hr.org_unit c JOIN t ON c.parent_id = t.id) SELECT t.*, "
        + "(SELECT count(*) FROM hr.employee e WHERE e.org_unit_id = t.id AND e.status IN ('ACTIVE', 'EXITING')) AS "
        + "headcount FROM t ORDER BY path", companyId));
    out.put("positions", jdbc.queryForList("SELECT p.*, g.code AS grade_code, g.min_salary, g.max_salary, u.code AS "
        + "org_unit_code, (SELECT count(*) FROM hr.employee e WHERE e.position_id = p.id AND e.status IN ('DRAFT', "
        + "'ACTIVE', 'EXITING')) AS filled FROM hr.position p JOIN hr.grade g ON g.id = p.grade_id JOIN hr.org_unit u "
        + "ON u.id = p.org_unit_id WHERE p.company_id = ? ORDER BY p.code", companyId));
    out.put("grades", jdbc.queryForList("SELECT * FROM hr.grade WHERE company_id = ? ORDER BY code", companyId));
    return out;
  }

  // ------------------------------------------------------------------ hiring (PCI 0)

  private long vacancies(UUID positionId) {
    return jdbc.queryForObject("SELECT p.headcount_budget - (SELECT count(*) FROM hr.employee e WHERE e.position_id = "
        + "p.id AND e.status IN ('DRAFT', 'ACTIVE', 'EXITING')) - (SELECT count(*) FROM hr.hiring_request h WHERE "
        + "h.position_id = p.id AND h.status IN ('SUBMITTED', 'APPROVED')) FROM hr.position p WHERE p.id = ?",
        Long.class, positionId);
  }

  /** Hiring request by a manager: budgeted vacancy (PCI 0); out-of-grid salaries are flagged for the HR decision. */
  public UUID requestHire(UUID companyId, UUID positionId, String candidate, BigDecimal salary, String contractType,
      LocalDate start, String justification) {
    access.require("hr:offer:create");
    HrSupport.requireText(justification, 15, "HR_JUSTIFICATION_REQUIRED");
    HrSupport.requireText(candidate, 3, "HR_CANDIDATE_REQUIRED");
    Map<String, Object> p = support.lock("position", positionId);
    rules.enforce("HR_POSITION_NOT_BUDGETED", companyId, vacancies(positionId) <= 0, p.get("code"),
        p.get("headcount_budget"));
    Map<String, Object> g = support.row("grade", (UUID) p.get("grade_id"));
    boolean outOfGrid = salary.compareTo((BigDecimal) g.get("min_salary")) < 0
        || salary.compareTo((BigDecimal) g.get("max_salary")) > 0;
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "HR_HIRING", LocalDate.now());
    jdbc.update("INSERT INTO hr.hiring_request (id, company_id, number, position_id, candidate_name, proposed_salary, "
        + "contract_type, start_date, justification, out_of_grid, requested_by, requested_at) VALUES (?, ?, ?, ?, "
        + "?, ?, "
        + "?, ?, ?, ?, ?, now())", id, companyId, number, positionId, candidate, salary, contractType, start,
        justification, outOfGrid, support.me());
    audit.record("hr", "HiringRequest", number, "CREATE", null, Map.of("position", p.get("code"), "salary",
        salary.toPlainString(), "outOfGrid", outOfGrid), justification, companyId);
    notifications.notifyRole("HR_MANAGER", "HR", "Demande d’embauche " + number, candidate + " — " + p.get("title"),
        "/hr/hiring");
    return id;
  }

  /**
   * HR decision (PCI 0): never by the requester; a salary outside the grade needs a motivated derogation (rule
   * {@code HR_SALARY_OUT_OF_GRID}); approval creates the employee file in DRAFT.
   */
  public Map<String, Object> decideHire(UUID requestId, boolean approve, String comment, String matricule) {
    access.require("hr:offer:validate");
    Map<String, Object> h = support.lock("hiring_request", requestId);
    HrSupport.requireStatus(h, "SUBMITTED");
    sod.assertDistinct("HR_HIRING", (String) h.get("requested_by"), support.me());
    UUID company = (UUID) h.get("company_id");
    if (approve && Boolean.TRUE.equals(h.get("out_of_grid"))) {
      rules.enforce("HR_SALARY_OUT_OF_GRID", company, comment == null || comment.trim().length() < 20,
          h.get("number"), h.get("proposed_salary"));
    }
    if (!approve) {
      HrSupport.requireText(comment, 10, "REASON_REQUIRED");
      jdbc.update("UPDATE hr.hiring_request SET status = 'REJECTED', decided_by = ?, decision_comment = ? WHERE id = ?",
          support.me(), comment, requestId);
      return support.row("hiring_request", requestId);
    }
    Map<String, Object> p = support.row("position", (UUID) h.get("position_id"));
    String[] names = ((String) h.get("candidate_name")).trim().split("\\s+", 2);
    UUID employee = createEmployee(company, new EmployeeCommand(matricule, names[0], names.length > 1 ? names[1]
        : names[0], null, null, null, (UUID) p.get("id"), (BigDecimal) h.get("proposed_salary"),
        (String) h.get("contract_type"), ((java.sql.Date) h.get("start_date")).toLocalDate(), null, null, null), true);
    jdbc.update("UPDATE hr.hiring_request SET status = 'HIRED', decided_by = ?, decision_comment = ?, employee_id = ? "
        + "WHERE id = ?", support.me(), comment, employee, requestId);
    audit.record("hr", "HiringRequest", (String) h.get("number"), "APPROVE", Map.of("status", "SUBMITTED"),
        Map.of("status", "HIRED"), comment, company);
    return support.row("hiring_request", requestId);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> hiringRequests(UUID companyId, int page, int size) {
    access.require("hr:offer:read");
    return support.page("SELECT h.*, p.code AS position_code, p.title AS position_title FROM hr.hiring_request h JOIN "
        + "hr.position p ON p.id = h.position_id WHERE h.company_id = ? ORDER BY h.requested_at DESC",
        "SELECT count(*) FROM hr.hiring_request WHERE company_id = ?", List.of(companyId), page, size);
  }

  // ------------------------------------------------------------------ employees (PCI 1)

  public UUID createEmployee(UUID companyId, EmployeeCommand c) {
    access.require("hr:employee:create");
    Map<String, Object> p = support.lock("position", c.positionId());
    rules.enforce("HR_POSITION_NOT_BUDGETED", companyId, vacancies(c.positionId()) <= 0, p.get("code"),
        p.get("headcount_budget"));
    Map<String, Object> g = support.row("grade", (UUID) p.get("grade_id"));
    boolean outOfGrid = c.baseSalary().compareTo((BigDecimal) g.get("min_salary")) < 0
        || c.baseSalary().compareTo((BigDecimal) g.get("max_salary")) > 0;
    rules.enforce("HR_SALARY_OUT_OF_GRID", companyId, outOfGrid, c.matricule(), c.baseSalary());
    return createEmployee(companyId, c, false);
  }

  private UUID createEmployee(UUID companyId, EmployeeCommand c, boolean fromHiring) {
    HrSupport.requireText(c.matricule(), 1, "HR_MATRICULE_REQUIRED");
    Map<String, Object> p = support.row("position", c.positionId());
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO hr.employee (id, company_id, matricule, first_name, last_name, birth_date, nin, "
        + "cnas_number, org_unit_id, position_id, grade_id, base_salary, contract_type, hire_date, contract_end, "
        + "username, bank_rib, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
        + "now())", id, companyId, c.matricule(), c.firstName(), c.lastName(), c.birthDate(), c.nin(), c.cnasNumber(),
        p.get("org_unit_id"), c.positionId(), p.get("grade_id"), c.baseSalary(), c.contractType() == null ? "CDI"
            : c.contractType(), c.hireDate(), c.contractEnd(), c.username(), c.bankRib(), support.me());
    event(id, "HIRE", c.hireDate(), null, p.get("title") + " / " + c.baseSalary().toPlainString(), fromHiring
        ? "Recrutement" : null);
    audit.record("hr", "Employee", c.matricule(), "CREATE", null, Map.of("position", p.get("code"), "salary",
        c.baseSalary().toPlainString()), null, companyId);
    return id;
  }

  /** Completes the administrative file (identity, CNAS affiliation, bank account, SSO account) while in DRAFT. */
  public Map<String, Object> completeFile(UUID employeeId, LocalDate birthDate, String nin, String cnasNumber,
      String bankRib, String username) {
    access.require("hr:employee:update");
    Map<String, Object> e = support.lock("employee", employeeId);
    HrSupport.requireStatus(e, "DRAFT", "ACTIVE");
    jdbc.update("UPDATE hr.employee SET birth_date = coalesce(?, birth_date), nin = coalesce(?, nin), cnas_number = "
        + "coalesce(?, cnas_number), bank_rib = coalesce(?, bank_rib), username = coalesce(?, username), version = "
        + "version + 1 WHERE id = ?", birthDate, nin, cnasNumber, bankRib, username, employeeId);
    audit.record("hr", "Employee", (String) e.get("matricule"), "FILE", null,
        Map.of("cnas", String.valueOf(cnasNumber)),
        null, (UUID) e.get("company_id"));
    return employee(employeeId);
  }

  public Map<String, Object> attach(UUID employeeId, String docType, String title, String filename, String contentType,
      byte[] content) {
    access.require("hr:document:create");
    Map<String, Object> e = support.row("employee", employeeId);
    documents.attach((UUID) e.get("company_id"), "Employee", employeeId.toString(), docType, title, filename,
        contentType, content);
    return employee(employeeId);
  }

  /**
   * Integration into the payroll (PCI 1): complete legal file (documents of {@code hr.onboarding-documents}, CNAS
   * number, bank account), validated by another user than the creator of the file.
   */
  public Map<String, Object> validateIntegration(UUID employeeId) {
    access.require("payroll:enrolment:validate");
    Map<String, Object> e = support.lock("employee", employeeId);
    HrSupport.requireStatus(e, "DRAFT");
    sod.assertDistinct("HR_INTEGRATION", (String) e.get("created_by"), support.me());
    UUID company = (UUID) e.get("company_id");
    List<String> missing = new ArrayList<>();
    for (String doc : parameters.string("hr.onboarding-documents", company, "DIPLOMA,MEDICAL_FITNESS,CNAS_AFFILIATION")
        .split(",")) {
      if (!doc.isBlank() && !documents.hasDocument("Employee", employeeId.toString(), doc.trim())) {
        missing.add(doc.trim());
      }
    }
    if (e.get("cnas_number") == null) {
      missing.add("CNAS_NUMBER");
    }
    if (e.get("bank_rib") == null) {
      missing.add("BANK_RIB");
    }
    rules.enforce("HR_ONBOARDING_INCOMPLETE", company, !missing.isEmpty(), e.get("matricule"), String.join(", ",
        missing));
    jdbc.update("UPDATE hr.employee SET status = 'ACTIVE', validated_by = ?, validated_at = now(), version = version + "
        + "1 WHERE id = ?", support.me(), employeeId);
    audit.record("hr", "Employee", (String) e.get("matricule"), "VALIDATE", Map.of("status", "DRAFT"),
        Map.of("status", "ACTIVE"), null, company);
    return employee(employeeId);
  }

  /** Career change (position, salary) within the grade of the target position; history kept. */
  public Map<String, Object> changeAssignment(UUID employeeId, UUID positionId, BigDecimal salary, LocalDate effective,
      String reason) {
    access.require("hr:employee:update");
    HrSupport.requireText(reason, 10, "REASON_REQUIRED");
    Map<String, Object> e = support.lock("employee", employeeId);
    HrSupport.requireStatus(e, "ACTIVE");
    UUID company = (UUID) e.get("company_id");
    UUID target = positionId == null ? (UUID) e.get("position_id") : positionId;
    Map<String, Object> p = support.row("position", target);
    if (!target.equals(e.get("position_id"))) {
      rules.enforce("HR_POSITION_NOT_BUDGETED", company, vacancies(target) <= 0, p.get("code"),
          p.get("headcount_budget"));
    }
    Map<String, Object> g = support.row("grade", (UUID) p.get("grade_id"));
    BigDecimal newSalary = salary == null ? (BigDecimal) e.get("base_salary") : salary;
    rules.enforce("HR_SALARY_OUT_OF_GRID", company, newSalary.compareTo((BigDecimal) g.get("min_salary")) < 0
        || newSalary.compareTo((BigDecimal) g.get("max_salary")) > 0, e.get("matricule"), newSalary);
    jdbc.update("UPDATE hr.employee SET position_id = ?, org_unit_id = ?, grade_id = ?, base_salary = ?, version = "
        + "version + 1 WHERE id = ?", target, p.get("org_unit_id"), p.get("grade_id"), newSalary, employeeId);
    Map<String, Object> before = support.row("position", (UUID) e.get("position_id"));
    event(employeeId, target.equals(e.get("position_id")) ? "SALARY_CHANGE" : "POSITION_CHANGE", effective == null
        ? LocalDate.now() : effective, before.get("title") + " / " + e.get("base_salary"), p.get("title") + " / "
        + newSalary.toPlainString(), reason);
    return employee(employeeId);
  }

  private void event(UUID employeeId, String kind, LocalDate date, String before, String after, String comment) {
    jdbc.update("INSERT INTO hr.employee_event (id, employee_id, kind, effective_date, before_value, after_value, "
        + "comment, recorded_by, recorded_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, now())", UUID.randomUUID(), employeeId,
        kind, date, before, after, comment, support.me());
  }

  // ------------------------------------------------------------------ exit (PCI 5)

  /**
   * Exit and final settlement (STC): remaining leave paid at the daily rate (salary / 30) and the severance of
   * {@code hr.severance-months-per-year} months per year of service for dismissals.
   */
  public Map<String, Object> startExit(UUID employeeId, LocalDate exitDate, String reason, BigDecimal leaveDays) {
    access.require("hr:exit:create");
    Map<String, Object> e = support.lock("employee", employeeId);
    HrSupport.requireStatus(e, "ACTIVE");
    UUID company = (UUID) e.get("company_id");
    BigDecimal salary = (BigDecimal) e.get("base_salary");
    BigDecimal daily = salary.divide(BigDecimal.valueOf(30), 4, RoundingMode.HALF_UP);
    BigDecimal days = leaveDays == null ? BigDecimal.ZERO : leaveDays;
    BigDecimal indemnity = daily.multiply(days).setScale(2, RoundingMode.HALF_UP);
    BigDecimal severance = BigDecimal.ZERO;
    if ("DISMISSAL".equals(reason) || "MUTUAL".equals(reason)) {
      long years = ChronoUnit.YEARS.between(((java.sql.Date) e.get("hire_date")).toLocalDate(), exitDate);
      BigDecimal months = new BigDecimal(parameters.string("hr.severance-months-per-year", company, "1"));
      severance = salary.multiply(months).multiply(BigDecimal.valueOf(years)).setScale(2, RoundingMode.HALF_UP);
    }
    jdbc.update("INSERT INTO hr.employee_exit (id, employee_id, exit_date, reason, leave_days, leave_indemnity, "
        + "severance, total, computed_by, computed_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, now())", UUID.randomUUID(),
        employeeId, exitDate, reason, days, indemnity, severance, indemnity.add(severance), support.me());
    jdbc.update("UPDATE hr.employee SET status = 'EXITING', exit_date = ?, version = version + 1 WHERE id = ?",
        exitDate, employeeId);
    notifications.notifyRole("SECURITY_ADMIN", "SECURITY", "Révocation des accès : " + e.get("first_name") + " "
        + e.get("last_name"), "Sortie le " + exitDate + (e.get("username") == null ? "" : " — compte " + e.get(
            "username")), "/hr/employees/" + employeeId);
    audit.record("hr", "Employee", (String) e.get("matricule"), "EXIT", Map.of("status", "ACTIVE"),
        Map.of("status", "EXITING", "total", indemnity.add(severance).toPlainString()), reason, company);
    return employee(employeeId);
  }

  /** Discharge: equipment, badge and vehicle returned, signed by the employee. */
  public Map<String, Object> discharge(UUID employeeId, boolean it, boolean badge, boolean vehicle, boolean signed) {
    access.require("hr:exit:update");
    Map<String, Object> x = exit(employeeId);
    jdbc.update("UPDATE hr.employee_exit SET it_returned = ?, badge_returned = ?, vehicle_returned = ?, "
        + "discharge_signed = ? WHERE id = ?", it, badge, vehicle, signed, x.get("id"));
    return employee(employeeId);
  }

  /** Revocation of the network and building accesses: the security administration only (PCI 5). */
  public Map<String, Object> revokeAccess(UUID employeeId) {
    access.require("platform:user:admin");
    Map<String, Object> x = exit(employeeId);
    sod.assertDistinct("HR_EXIT", (String) x.get("computed_by"), support.me());
    jdbc.update("UPDATE hr.employee_exit SET access_revoked_by = ?, access_revoked_at = now() WHERE id = ?",
        support.me(), x.get("id"));
    Map<String, Object> e = support.row("employee", employeeId);
    audit.record("hr", "Employee", (String) e.get("matricule"), "ACCESS_REVOKED", null, Map.of("username",
        String.valueOf(e.get("username"))), null, (UUID) e.get("company_id"));
    return support.row("employee_exit", (UUID) x.get("id"));
  }

  /** Closing of the exit (PCI 5): discharge complete and accesses revoked. */
  public Map<String, Object> closeExit(UUID employeeId) {
    access.require("hr:exit:validate");
    Map<String, Object> x = exit(employeeId);
    Map<String, Object> e = support.lock("employee", employeeId);
    boolean incomplete = !Boolean.TRUE.equals(x.get("it_returned")) || !Boolean.TRUE.equals(x.get("badge_returned"))
        || !Boolean.TRUE.equals(x.get("vehicle_returned")) || !Boolean.TRUE.equals(x.get("discharge_signed"))
        || x.get("access_revoked_by") == null;
    rules.enforce("HR_EXIT_INCOMPLETE", (UUID) e.get("company_id"), incomplete, e.get("matricule"));
    jdbc.update("UPDATE hr.employee_exit SET status = 'CLOSED', closed_by = ?, closed_at = now() WHERE id = ?",
        support.me(), x.get("id"));
    jdbc.update("UPDATE hr.employee SET status = 'EXITED', version = version + 1 WHERE id = ?", employeeId);
    event(employeeId, "EXIT", ((java.sql.Date) x.get("exit_date")).toLocalDate(), null, (String) x.get("reason"),
        "STC " + x.get("total"));
    return employee(employeeId);
  }

  private Map<String, Object> exit(UUID employeeId) {
    return jdbc.queryForList("SELECT * FROM hr.employee_exit WHERE employee_id = ? AND status = 'OPEN' FOR UPDATE",
        employeeId).stream().findFirst().orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT,
            "HR_STATUS_INVALID", employeeId, "NO_EXIT"));
  }

  // ------------------------------------------------------------------ queries

  @Transactional(readOnly = true)
  public Map<String, Object> employee(UUID employeeId) {
    access.require("hr:employee:read");
    Map<String, Object> e = new LinkedHashMap<>(jdbc.queryForMap("SELECT e.*, p.code AS position_code, p.title AS "
        + "position_title, u.code AS org_unit_code, u.name AS org_unit_name, u.manager_username, g.code AS grade_code "
        + "FROM hr.employee e JOIN hr.position p ON p.id = e.position_id JOIN hr.org_unit u ON u.id = e.org_unit_id "
        + "JOIN hr.grade g ON g.id = e.grade_id WHERE e.id = ?", employeeId));
    e.put("events", jdbc.queryForList("SELECT * FROM hr.employee_event WHERE employee_id = ? ORDER BY effective_date "
        + "DESC, recorded_at DESC", employeeId));
    e.put("documents", documents.list("Employee", employeeId.toString()));
    e.put("skills", jdbc.queryForList("SELECT s.code, s.name, s.kind, es.level, es.obtained_on, es.expires_on FROM "
        + "hr.employee_skill es JOIN hr.skill s ON s.id = es.skill_id WHERE es.employee_id = ? ORDER BY s.code",
        employeeId));
    e.put("exit", jdbc.queryForList("SELECT * FROM hr.employee_exit WHERE employee_id = ?", employeeId).stream()
        .findFirst().orElse(null));
    e.remove("bank_rib");
    return e;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> employees(UUID companyId, String status, String q, int page, int size) {
    access.require("hr:employee:read");
    String st = status == null ? "" : status;
    String like = "%" + (q == null ? "" : q.trim().toLowerCase(java.util.Locale.ROOT)) + "%";
    String where = " FROM hr.employee e JOIN hr.position p ON p.id = e.position_id JOIN hr.org_unit u ON u.id = "
        + "e.org_unit_id WHERE e.company_id = ? AND (? = '' OR e.status = ?) AND lower(e.matricule || ' ' || "
        + "e.first_name || ' ' || e.last_name) LIKE ?";
    return support.page("SELECT e.id, e.matricule, e.first_name, e.last_name, e.status, e.hire_date, e.contract_type, "
        + "p.title AS position_title, u.code AS org_unit_code" + where + " ORDER BY e.last_name, e.first_name",
        "SELECT count(*)" + where, List.of(companyId, st, st, like), page, size);
  }
}
