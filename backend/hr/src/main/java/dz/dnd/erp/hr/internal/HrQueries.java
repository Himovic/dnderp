package dz.dnd.erp.hr.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** HR reporting (RH-135): headcount by unit, turnover, absenteeism, leave balances, training hours. */
@Service
@Transactional(readOnly = true)
public class HrQueries {

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final HrSupport support;

  HrQueries(JdbcTemplate jdbc, AccessControl access, HrSupport support) {
    this.jdbc = jdbc;
    this.access = access;
    this.support = support;
  }

  public Map<String, Object> report(UUID companyId, int year) {
    access.require("hr:report:read");
    LocalDate from = LocalDate.of(year, 1, 1);
    LocalDate to = LocalDate.of(year, 12, 31);
    Map<String, Object> r = new LinkedHashMap<>();
    r.put("year", year);
    r.put("headcount", jdbc.queryForObject("SELECT count(*) FROM hr.employee WHERE company_id = ? AND status IN "
        + "('ACTIVE', 'EXITING')", Long.class, companyId));
    r.put("by_unit", jdbc.queryForList("SELECT u.code, u.name, count(e.id) AS headcount, coalesce(sum(e.base_salary), "
        + "0) AS payroll_base FROM hr.org_unit u LEFT JOIN hr.employee e ON e.org_unit_id = u.id AND e.status IN "
        + "('ACTIVE', 'EXITING') WHERE u.company_id = ? GROUP BY u.code, u.name ORDER BY u.code", companyId));
    long hires = jdbc.queryForObject("SELECT count(*) FROM hr.employee WHERE company_id = ? AND hire_date BETWEEN ? "
        + "AND "
        + "?", Long.class, companyId, from, to);
    long exits = jdbc.queryForObject("SELECT count(*) FROM hr.employee WHERE company_id = ? AND exit_date BETWEEN ? "
        + "AND "
        + "?", Long.class, companyId, from, to);
    long headcount = ((Number) r.get("headcount")).longValue();
    r.put("hires", hires);
    r.put("exits", exits);
    r.put("turnover_pct", headcount == 0 ? null : BigDecimal.valueOf(exits * 100).divide(BigDecimal.valueOf(headcount),
        1, RoundingMode.HALF_UP));
    BigDecimal absent = jdbc.queryForObject("SELECT coalesce(sum(a.days), 0) FROM hr.absence a JOIN hr.employee e ON "
        + "e.id = a.employee_id WHERE e.company_id = ? AND a.start_date BETWEEN ? AND ?", BigDecimal.class, companyId,
        from, to);
    r.put("absence_days", absent);
    r.put("absenteeism_pct", headcount == 0 ? null : absent.multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(
        headcount * 220L), 2, RoundingMode.HALF_UP));
    r.put("leave_days_taken", jdbc.queryForObject("SELECT coalesce(sum(l.days), 0) FROM hr.leave_request l JOIN "
        + "hr.employee e ON e.id = l.employee_id WHERE e.company_id = ? AND l.status = 'APPROVED' AND l.start_date "
        + "BETWEEN ? AND ?", BigDecimal.class, companyId, from, to));
    r.put("training_hours", jdbc.queryForObject("SELECT coalesce(sum(s.hours), 0) FROM hr.training_enrolment t JOIN "
        + "hr.training_session s ON s.id = t.session_id WHERE s.company_id = ? AND t.attended AND s.start_date BETWEEN "
        + "? AND ?", BigDecimal.class, companyId, from, to));
    r.put("training_cost", jdbc.queryForObject("SELECT coalesce(sum(cost), 0) FROM hr.training_session WHERE "
        + "company_id = ? AND status = 'PAID' AND start_date BETWEEN ? AND ?", BigDecimal.class, companyId, from, to));
    r.put("authorizations_expired", jdbc.queryForObject("SELECT count(*) FROM hr.employee_skill es JOIN hr.employee e "
        + "ON e.id = es.employee_id WHERE e.company_id = ? AND e.status = 'ACTIVE' AND es.expires_on < current_date",
        Long.class, companyId));
    return r;
  }

  public PageResponse<Map<String, Object>> leaveRequests(UUID companyId, String status, int page, int size) {
    access.require("hr:leave:read");
    String st = status == null ? "" : status;
    String where = " FROM hr.leave_request r JOIN hr.employee e ON e.id = r.employee_id WHERE e.company_id = ? AND "
        + "(? = "
        + "'' OR r.status = ?)";
    return support.page("SELECT r.*, e.matricule, e.first_name, e.last_name" + where + " ORDER BY r.start_date DESC",
        "SELECT count(*)" + where, List.of(companyId, st, st), page, size);
  }
}
