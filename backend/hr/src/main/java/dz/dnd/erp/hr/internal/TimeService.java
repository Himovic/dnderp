package dz.dnd.erp.hr.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leave and absences (SCE-033): monthly acquisition of paid leave, requests in working days, approval by the
 * manager of the employee's unit (or HR), never by the requester; balance checked; year-end carry-over capped by
 * {@code hr.leave-carry-max}; absences recorded with their pay impact.
 */
@Service
@Transactional
public class TimeService {

  private final JdbcTemplate jdbc;
  private final HrSupport support;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final AuditTrail audit;
  private final Notifications notifications;

  TimeService(JdbcTemplate jdbc, HrSupport support, AccessControl access, SegregationOfDuties sod, ControlRules rules,
      Parameters parameters, AuditTrail audit, Notifications notifications) {
    this.jdbc = jdbc;
    this.support = support;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.audit = audit;
    this.notifications = notifications;
  }

  /** Default leave types of a company, created at first use (editable afterwards). */
  void ensureTypes(UUID companyId) {
    jdbc.update("INSERT INTO hr.leave_type (company_id, code, name, paid, uses_balance) VALUES (?, 'ANNUAL', "
        + "'Congé annuel', TRUE, TRUE), (?, 'EXCEPTIONAL', 'Congé exceptionnel', TRUE, FALSE), (?, 'UNPAID', 'Congé "
        + "sans solde', FALSE, FALSE) ON CONFLICT DO NOTHING", companyId, companyId, companyId);
  }

  Set<DayOfWeek> weekend(UUID companyId) {
    return java.util.Arrays.stream(parameters.string("hr.weekend-days", companyId, "FRIDAY,SATURDAY").split(","))
        .map(String::trim).filter(s -> !s.isEmpty()).map(s -> DayOfWeek.valueOf(s.toUpperCase(Locale.ROOT)))
        .collect(Collectors.toSet());
  }

  /** Working days between two dates (inclusive), weekends excluded. */
  BigDecimal workingDays(UUID companyId, LocalDate from, LocalDate to) {
    Set<DayOfWeek> weekend = weekend(companyId);
    long n = from.datesUntil(to.plusDays(1)).filter(d -> !weekend.contains(d.getDayOfWeek())).count();
    return BigDecimal.valueOf(n);
  }

  /** Paid-leave balance of a year: acquired (per month worked) + carried − approved − pending. */
  @Transactional(readOnly = true)
  public Map<String, Object> balance(UUID employeeId, int year) {
    Map<String, Object> e = support.row("employee", employeeId);
    UUID company = (UUID) e.get("company_id");
    LocalDate hire = ((java.sql.Date) e.get("hire_date")).toLocalDate();
    LocalDate start = LocalDate.of(year, 1, 1).isBefore(hire) ? hire : LocalDate.of(year, 1, 1);
    LocalDate end = LocalDate.now().getYear() == year ? LocalDate.now() : LocalDate.of(year, 12, 31);
    long months = end.isBefore(start) ? 0 : Math.min(12, java.time.temporal.ChronoUnit.MONTHS.between(
        start.withDayOfMonth(1), end.withDayOfMonth(1)) + 1);
    BigDecimal perMonth = new BigDecimal(parameters.string("hr.leave-days-per-month", company, "2.5"));
    BigDecimal acquired = perMonth.multiply(BigDecimal.valueOf(months));
    BigDecimal carried = jdbc.queryForList("SELECT carried_days FROM hr.leave_carry WHERE employee_id = ? AND year = ?",
        BigDecimal.class, employeeId, year).stream().findFirst().orElse(BigDecimal.ZERO);
    BigDecimal taken = sum(employeeId, year, "APPROVED");
    BigDecimal pending = sum(employeeId, year, "SUBMITTED");
    Map<String, Object> b = new LinkedHashMap<>();
    b.put("year", year);
    b.put("acquired", acquired);
    b.put("carried", carried);
    b.put("taken", taken);
    b.put("pending", pending);
    b.put("available", acquired.add(carried).subtract(taken).subtract(pending));
    return b;
  }

  private BigDecimal sum(UUID employeeId, int year, String status) {
    return jdbc.queryForObject("SELECT coalesce(sum(days), 0) FROM hr.leave_request WHERE employee_id = ? AND "
        + "leave_type = 'ANNUAL' AND status = ? AND extract(year FROM start_date) = ?", BigDecimal.class, employeeId,
        status, year);
  }

  /** Leave request: by the employee (self-service) or by HR on his behalf; annual leave within the balance. */
  public Map<String, Object> request(UUID employeeId, String type, LocalDate start, LocalDate end, String reason) {
    access.require("hr:leave:create");
    Map<String, Object> e = support.row("employee", employeeId);
    HrSupport.requireStatus(e, "ACTIVE");
    if (!support.me().equals(e.get("username"))) {
      access.require("hr:leave:update");
    }
    UUID company = (UUID) e.get("company_id");
    ensureTypes(company);
    Map<String, Object> t = jdbc.queryForList("SELECT * FROM hr.leave_type WHERE company_id = ? AND code = ?", company,
        type).stream().findFirst().orElseThrow(() -> new BusinessException("HR_LEAVE_TYPE_UNKNOWN", type));
    if (end.isBefore(start)) {
      throw new BusinessException("HR_DATES_INVALID");
    }
    BigDecimal days = workingDays(company, start, end);
    if (days.signum() == 0) {
      throw new BusinessException("HR_DATES_INVALID");
    }
    if (Boolean.TRUE.equals(t.get("uses_balance"))) {
      BigDecimal available = (BigDecimal) balance(employeeId, start.getYear()).get("available");
      rules.enforce("HR_LEAVE_BALANCE_INSUFFICIENT", company, days.compareTo(available) > 0, e.get("matricule"),
          days.toPlainString(), available.toPlainString());
    }
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO hr.leave_request (id, employee_id, leave_type, start_date, end_date, days, reason, "
        + "requested_by, requested_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, now())", id, employeeId, type, start, end, days,
        reason, support.me());
    String manager = jdbc.queryForObject("SELECT manager_username FROM hr.org_unit WHERE id = ?", String.class,
        e.get("org_unit_id"));
    if (manager != null) {
      notifications.notifyUser(manager, "HR", "Demande de congé : " + e.get("first_name") + " " + e.get("last_name"),
          start + " → " + end + " (" + days + " j)", "/hr/leave");
    }
    return support.row("leave_request", id);
  }

  /** Approval by the manager of the employee's unit or by HR, never by the requester nor the employee. */
  public Map<String, Object> decide(UUID requestId, boolean approve, String comment) {
    Map<String, Object> r = support.lock("leave_request", requestId);
    HrSupport.requireStatus(r, "SUBMITTED");
    Map<String, Object> e = support.row("employee", (UUID) r.get("employee_id"));
    String manager = jdbc.queryForObject("SELECT manager_username FROM hr.org_unit WHERE id = ?", String.class,
        e.get("org_unit_id"));
    if (!support.me().equals(manager)) {
      access.require("hr:leave:validate");
    }
    sod.assertDistinct("HR_LEAVE_APPROVAL", (String) r.get("requested_by"), support.me());
    if (e.get("username") != null) {
      sod.assertDistinct("HR_LEAVE_APPROVAL", (String) e.get("username"), support.me());
    }
    if (approve && "ANNUAL".equals(r.get("leave_type"))) {
      LocalDate start = ((java.sql.Date) r.get("start_date")).toLocalDate();
      BigDecimal available = ((BigDecimal) balance((UUID) e.get("id"), start.getYear()).get("available"))
          .add((BigDecimal) r.get("days"));
      rules.enforce("HR_LEAVE_BALANCE_INSUFFICIENT", (UUID) e.get("company_id"), ((BigDecimal) r.get("days"))
          .compareTo(available) > 0, e.get("matricule"), r.get("days"), available);
    }
    String status = approve ? "APPROVED" : "REJECTED";
    jdbc.update("UPDATE hr.leave_request SET status = ?, decided_by = ?, decided_at = now(), decision_comment = ? "
        + "WHERE "
        + "id = ?", status, support.me(), comment, requestId);
    audit.record("hr", "LeaveRequest", requestId.toString(), "DECIDE", Map.of("status", "SUBMITTED"),
        Map.of("status", status, "days", String.valueOf(r.get("days"))), comment, (UUID) e.get("company_id"));
    if (e.get("username") != null) {
      notifications.notifyUser((String) e.get("username"), "HR", "Congé " + ("APPROVED".equals(status) ? "accordé"
          : "refusé"), r.get("start_date") + " → " + r.get("end_date"), "/hr/leave");
    }
    return support.row("leave_request", requestId);
  }

  /** Year-end closing: the remaining balance is carried over to the next year, capped (SCE-033 "reporter"). */
  public int closeYear(UUID companyId, int year) {
    access.require("hr:leave:admin");
    BigDecimal cap = new BigDecimal(parameters.string("hr.leave-carry-max", companyId, "30"));
    int n = 0;
    for (UUID employee : jdbc.queryForList("SELECT id FROM hr.employee WHERE company_id = ? AND status IN ('ACTIVE', "
        + "'EXITING')", UUID.class, companyId)) {
      BigDecimal available = ((BigDecimal) balance(employee, year).get("available")).max(BigDecimal.ZERO).min(cap);
      n += jdbc.update("INSERT INTO hr.leave_carry (employee_id, year, carried_days, closed_by, closed_at) VALUES "
          + "(?, ?, "
          + "?, ?, now()) ON CONFLICT (employee_id, year) DO NOTHING", employee, year + 1, available, support.me());
    }
    audit.record("hr", "LeaveYear", String.valueOf(year), "CLOSE", null, Map.of("employees", n), null, companyId);
    return n;
  }

  public Map<String, Object> recordAbsence(UUID employeeId, String kind, LocalDate start, LocalDate end,
      String comment) {
    access.require("hr:absence:create");
    Map<String, Object> e = support.row("employee", employeeId);
    UUID company = (UUID) e.get("company_id");
    if (end.isBefore(start)) {
      throw new BusinessException("HR_DATES_INVALID");
    }
    boolean paid = !"UNJUSTIFIED".equals(kind);
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO hr.absence (id, employee_id, kind, start_date, end_date, days, paid, comment, "
        + "recorded_by, "
        + "recorded_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, now())", id, employeeId, kind, start, end,
        workingDays(company, start, end), paid, comment, support.me());
    audit.record("hr", "Absence", id.toString(), "CREATE", null, Map.of("kind", kind, "employee", e.get("matricule")),
        comment, company);
    return support.row("absence", id);
  }

  /** Unpaid days of a month: unpaid leave and unjustified absences overlapping it (working days). */
  BigDecimal unpaidDays(UUID employeeId, LocalDate month) {
    Map<String, Object> e = support.row("employee", employeeId);
    UUID company = (UUID) e.get("company_id");
    LocalDate first = month.withDayOfMonth(1);
    LocalDate last = month.withDayOfMonth(month.lengthOfMonth());
    List<Map<String, Object>> spans = new ArrayList<>(jdbc.queryForList("SELECT start_date, end_date FROM "
        + "hr.leave_request WHERE employee_id = ? AND leave_type = 'UNPAID' AND status = 'APPROVED' AND start_date "
        + "<= ? "
        + "AND end_date >= ?", employeeId, last, first));
    spans.addAll(jdbc.queryForList("SELECT start_date, end_date FROM hr.absence WHERE employee_id = ? AND NOT paid AND "
        + "start_date <= ? AND end_date >= ?", employeeId, last, first));
    BigDecimal days = BigDecimal.ZERO;
    for (Map<String, Object> s : spans) {
      LocalDate a = ((java.sql.Date) s.get("start_date")).toLocalDate();
      LocalDate b = ((java.sql.Date) s.get("end_date")).toLocalDate();
      days = days.add(workingDays(company, a.isBefore(first) ? first : a, b.isAfter(last) ? last : b));
    }
    return days.setScale(2, RoundingMode.HALF_UP);
  }

  /** Self-service: the connected employee's file summary, leave balance and requests. */
  @Transactional(readOnly = true)
  public Map<String, Object> self(UUID companyId) {
    access.require("hr:leave:create");
    Map<String, Object> e = jdbc.queryForList("SELECT id, matricule, first_name, last_name, hire_date, status FROM "
        + "hr.employee WHERE company_id = ? AND username = ?", companyId, support.me()).stream().findFirst()
        .orElseThrow(() -> new BusinessException("HR_NO_EMPLOYEE_FILE"));
    Map<String, Object> out = new LinkedHashMap<>(e);
    out.put("balance", balance((UUID) e.get("id"), LocalDate.now().getYear()));
    out.put("requests", jdbc.queryForList("SELECT * FROM hr.leave_request WHERE employee_id = ? ORDER BY start_date "
        + "DESC", e.get("id")));
    return out;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> leaveOf(UUID employeeId) {
    access.require("hr:leave:read");
    return jdbc.queryForList("SELECT * FROM hr.leave_request WHERE employee_id = ? ORDER BY start_date DESC",
        employeeId);
  }

  /** Requests waiting for the current user: as manager of their units, or all of them for HR. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> toDecide(UUID companyId) {
    boolean hr = access.has("hr:leave:validate");
    return jdbc.queryForList("SELECT r.*, e.matricule, e.first_name, e.last_name FROM hr.leave_request r JOIN "
        + "hr.employee e ON e.id = r.employee_id JOIN hr.org_unit u ON u.id = e.org_unit_id WHERE e.company_id = ? AND "
        + "r.status = 'SUBMITTED' AND (? OR u.manager_username = ?) ORDER BY r.start_date", companyId, hr,
        support.me());
  }
}
