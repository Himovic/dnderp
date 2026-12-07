package dz.dnd.erp.hr.internal;

import static dz.dnd.erp.platform.api.KpiSupport.args;

import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiSupport;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** HR indicators (Annexe H): headcount, absenteeism, turnover, training plan completion, skill gaps. */
@Component
class HrKpis implements KpiProvider {

  private final JdbcTemplate jdbc;

  HrKpis(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<Definition> definitions() {
    List<String> unit = List.of("UNIT");
    return List.of(
        new Definition("HR_HEADCOUNT", "HR", Unit.COUNT, true, null, null, unit, false, "Effectif", "Headcount",
            "التعداد"),
        new Definition("HR_ABSENTEEISM", "HR", Unit.PERCENT, false, new BigDecimal("4"), new BigDecimal("6"), unit,
            false, "Taux d'absentéisme", "Absenteeism rate", "نسبة الغياب"),
        new Definition("HR_TURNOVER", "HR", Unit.PERCENT, false, new BigDecimal("2"), new BigDecimal("4"), unit, false,
            "Turnover", "Turnover", "دوران العمل"),
        new Definition("HR_TRAINING_RATE", "HR", Unit.PERCENT, true, new BigDecimal("80"), new BigDecimal("60"), unit,
            false, "Réalisation du plan de formation", "Training plan completion", "إنجاز مخطط التكوين"),
        new Definition("HR_SKILL_GAPS", "HR", Unit.COUNT, false, new BigDecimal("5"), new BigDecimal("15"),
            List.of("POSITION", "UNIT"), false, "Écarts de compétences", "Skill gaps", "فجوات الكفاءات"));
  }

  /** Employees present at the end of the period. */
  private static final String PRESENT = " FROM hr.employee e JOIN hr.org_unit u ON u.id = e.org_unit_id WHERE "
      + "e.company_id = ? AND e.status <> 'DRAFT' AND e.hire_date <= ? AND (e.exit_date IS NULL OR e.exit_date > ?)";
  private static final String GAPS = " FROM hr.employee e JOIN hr.org_unit u ON u.id = e.org_unit_id JOIN "
      + "hr.position p "
      + "ON p.id = e.position_id JOIN hr.position_skill ps ON ps.position_id = p.id JOIN hr.skill s ON s.id = "
      + "ps.skill_id "
      + "LEFT JOIN hr.employee_skill es ON es.employee_id = e.id AND es.skill_id = ps.skill_id WHERE e.company_id = "
      + "? AND "
      + "e.status = 'ACTIVE' AND (es.level IS NULL OR es.level < ps.required_level OR es.expires_on < ?)";

  private static String unit(Query q) {
    if (q.filteredOn("UNIT")) {
      return " AND u.code = ?";
    }
    return q.filteredOn("POSITION") ? " AND p.code = ?" : "";
  }

  private static Object[] f(Query q) {
    return q.filteredOn("UNIT") || q.filteredOn("POSITION") ? new Object[] {q.dimensionValue()} : new Object[0];
  }

  private long headcount(Query q) {
    return jdbc.queryForObject("SELECT count(*)" + PRESENT + unit(q), Long.class, args(q.companyId(), q.to(), q.to(),
        f(q)));
  }

  private static BigDecimal workingDays(Query q) {
    long days = ChronoUnit.DAYS.between(q.from(), q.to()) + 1;
    return BigDecimal.valueOf(days * 5).divide(BigDecimal.valueOf(7), 2, RoundingMode.HALF_UP);
  }

  @Override
  public BigDecimal value(String code, Query q) {
    return switch (code) {
      case "HR_HEADCOUNT" -> BigDecimal.valueOf(headcount(q));
      case "HR_ABSENTEEISM" -> {
        BigDecimal absent = jdbc.queryForObject("SELECT coalesce(sum(a.days), 0) FROM hr.absence a JOIN hr.employee "
            + "e ON "
            + "e.id = a.employee_id JOIN hr.org_unit u ON u.id = e.org_unit_id WHERE e.company_id = ? AND a.start_date "
            + "BETWEEN ? AND ?" + unit(q), BigDecimal.class, args(q.companyId(), q.from(), q.to(), f(q)));
        yield KpiSupport.pct(absent, workingDays(q).multiply(BigDecimal.valueOf(headcount(q))));
      }
      case "HR_TURNOVER" -> {
        BigDecimal exits = jdbc.queryForObject("SELECT count(*) FROM hr.employee e JOIN hr.org_unit u ON u.id = "
            + "e.org_unit_id WHERE e.company_id = ? AND e.exit_date BETWEEN ? AND ?" + unit(q), BigDecimal.class,
            args(q.companyId(), q.from(), q.to(), f(q)));
        yield KpiSupport.pct(exits, BigDecimal.valueOf(headcount(q)));
      }
      case "HR_TRAINING_RATE" -> {
        Map<String, Object> r = jdbc.queryForMap("SELECT count(*) AS n, count(*) FILTER (WHERE n.status = 'DONE') "
            + "AS ok "
            + "FROM hr.training_need n JOIN hr.employee e ON e.id = n.employee_id JOIN hr.org_unit u ON u.id = "
            + "e.org_unit_id WHERE n.company_id = ? AND n.created_at >= ? AND n.created_at < ?" + unit(q),
            args(q.companyId(), java.sql.Timestamp.valueOf(q.to().withDayOfYear(1).atStartOfDay()), KpiSupport.end(q),
            f(q)));
        yield KpiSupport.pct(KpiSupport.decimal(r.get("ok")), KpiSupport.decimal(r.get("n")));
      }
      case "HR_SKILL_GAPS" -> jdbc.queryForObject("SELECT count(*)" + GAPS + unit(q), BigDecimal.class,
          args(q.companyId(), q.to(), f(q)));
      default -> null;
    };
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    String key = "POSITION".equals(dimension) ? "p.code" : "u.code";
    String label = "POSITION".equals(dimension) ? "p.code || ' — ' || p.title" : "u.code || ' — ' || u.name";
    return switch (code) {
      case "HR_HEADCOUNT" -> KpiSupport.points(jdbc, "SELECT u.code AS k, u.code || ' — ' || u.name AS l, count(*) AS "
          + "v" + PRESENT + " GROUP BY u.code, u.name ORDER BY 3 DESC", null, q.companyId(), q.to(), q.to());
      case "HR_ABSENTEEISM" -> KpiSupport.points(jdbc, "SELECT u.code AS k, u.code || ' — ' || u.name AS l, "
          + "sum(a.days) AS v FROM hr.absence a JOIN hr.employee e ON e.id = a.employee_id JOIN hr.org_unit u ON "
          + "u.id = "
          + "e.org_unit_id WHERE e.company_id = ? AND a.start_date BETWEEN ? AND ? GROUP BY u.code, u.name ORDER BY 3 "
          + "DESC", null, q.companyId(), q.from(), q.to());
      case "HR_SKILL_GAPS" -> KpiSupport.points(jdbc, "SELECT " + key + " AS k, " + label + " AS l, count(*) AS "
          + "v" + GAPS
          + " GROUP BY 1, 2 ORDER BY 3 DESC", null, q.companyId(), q.to());
      default -> List.of();
    };
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    if ("HR_SKILL_GAPS".equals(code)) {
      return KpiSupport.page(jdbc, "SELECT e.matricule, e.first_name, e.last_name, p.code AS position, s.code AS "
          + "skill, "
          + "ps.required_level, es.level, es.expires_on, '/hr/employees/' || e.id AS link", GAPS + unit(q),
          "e.matricule, s.code", page, size, args(q.companyId(), q.to(), f(q)));
    }
    if ("HR_ABSENTEEISM".equals(code)) {
      return KpiSupport.page(jdbc, "SELECT e.matricule, e.first_name, e.last_name, u.code AS unit, a.kind, "
          + "a.start_date, "
          + "a.end_date, a.days, '/hr/employees/' || e.id AS link", "FROM hr.absence a JOIN hr.employee e ON e.id = "
          + "a.employee_id JOIN hr.org_unit u ON u.id = e.org_unit_id WHERE e.company_id = ? AND a.start_date "
          + "BETWEEN ? "
          + "AND ?" + unit(q), "a.start_date DESC", page, size, args(q.companyId(), q.from(), q.to(), f(q)));
    }
    return KpiSupport.page(jdbc, "SELECT e.matricule, e.first_name, e.last_name, u.code AS unit, e.hire_date, "
        + "e.exit_date, e.status, '/hr/employees/' || e.id AS link", PRESENT + unit(q), "e.matricule", page, size,
        args(q.companyId(), q.to(), q.to(), f(q)));
  }
}
