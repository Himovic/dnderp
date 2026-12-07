package dz.dnd.erp.payroll.internal;

import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiSupport;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Payroll mass (gross + employer contributions) of the validated runs — confidential indicator. */
@Component
class PayrollKpis implements KpiProvider {

  private final JdbcTemplate jdbc;

  PayrollKpis(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<Definition> definitions() {
    return List.of(new Definition("PAY_MASS", "HR", Unit.AMOUNT, false, null, null, List.of("COST_CENTER"), true,
        "Masse salariale chargée", "Loaded payroll mass", "كتلة الأجور الإجمالية"));
  }

  private static final String SLIPS = " FROM payroll.payslip s JOIN payroll.payroll_run r ON r.id = s.run_id WHERE "
      + "r.company_id = ? AND r.status IN ('VALIDATED', 'PAID') AND r.period BETWEEN ? AND ?";

  private static String cc(Query q) {
    return q.filteredOn("COST_CENTER") ? " AND coalesce(s.cost_center, '-') = ?" : "";
  }

  private static Object[] a(Query q) {
    Object[] base = {q.companyId(), q.from().withDayOfMonth(1), q.to()};
    return q.filteredOn("COST_CENTER") ? KpiSupport.args(base, q.dimensionValue()) : base;
  }

  @Override
  public BigDecimal value(String code, Query q) {
    return jdbc.queryForObject("SELECT coalesce(sum(s.gross + s.cnas_employer), 0)" + SLIPS + cc(q), BigDecimal.class,
        a(q));
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    return KpiSupport.points(jdbc, "SELECT coalesce(s.cost_center, '-') AS k, sum(s.gross + s.cnas_employer) AS v"
        + SLIPS + " GROUP BY 1 ORDER BY 2 DESC", null, q.companyId(), q.from().withDayOfMonth(1), q.to());
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    return KpiSupport.page(jdbc, "SELECT r.number AS run, r.period, s.matricule, s.full_name, s.cost_center, s.gross, "
        + "s.cnas_employer, s.net, '/payroll/runs/' || r.id AS link", SLIPS + cc(q), "r.period DESC, s.matricule", page,
        size, a(q));
  }
}
