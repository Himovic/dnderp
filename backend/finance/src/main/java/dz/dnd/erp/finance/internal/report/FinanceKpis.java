package dz.dnd.erp.finance.internal.report;

import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiSupport;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Finance indicators (Annexe H, §4.3): available cash (class 5) and closing lead time. */
@Component
class FinanceKpis implements KpiProvider {

  private final JdbcTemplate jdbc;

  FinanceKpis(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<Definition> definitions() {
    return List.of(
        new Definition("FIN_CASH", "FINANCE", Unit.AMOUNT, true, null, null, List.of("ACCOUNT"), false,
            "Trésorerie disponible", "Available cash", "السيولة المتاحة"),
        new Definition("FIN_CLOSING_DAYS", "FINANCE", Unit.DAYS, false, new BigDecimal("5"), new BigDecimal("8"),
            List.of(), false, "Délai de clôture mensuelle", "Monthly closing lead time", "مدة الإقفال الشهري"));
  }

  private static final String CASH = " FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id JOIN "
      + "finance.account a ON a.id = l.account_id WHERE e.company_id = ? AND e.status = 'VALIDATED' AND "
      + "a.account_class "
      + "= 5 AND e.entry_date <= ?";

  @Override
  public BigDecimal value(String code, Query q) {
    return switch (code) {
      case "FIN_CASH" -> jdbc.queryForObject("SELECT coalesce(sum(l.debit - l.credit), 0)" + CASH
          + (q.filteredOn("ACCOUNT") ? " AND a.number = ?" : ""), BigDecimal.class, q.filteredOn("ACCOUNT")
          ? new Object[] {q.companyId(), q.to(), q.dimensionValue()} : new Object[] {q.companyId(), q.to()});
      case "FIN_CLOSING_DAYS" -> jdbc.queryForObject("SELECT round(avg(duration_days), 2) FROM finance.closing_run "
          + "WHERE company_id = ? AND status = 'CLOSED' AND finished_at >= ? AND finished_at < ?", BigDecimal.class,
          q.companyId(), KpiSupport.start(q), KpiSupport.end(q));
      default -> null;
    };
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    if (!"FIN_CASH".equals(code)) {
      return List.of();
    }
    return KpiSupport.points(jdbc, "SELECT a.number AS k, a.number || ' — ' || a.label_fr AS l, sum(l.debit - "
        + "l.credit) "
        + "AS v" + CASH + " GROUP BY a.number, a.label_fr ORDER BY 3 DESC", null, q.companyId(), q.to());
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    if ("FIN_CLOSING_DAYS".equals(code)) {
      return KpiSupport.page(jdbc, "SELECT c.closing_type, p.number AS period, c.started_at, c.finished_at, "
          + "c.duration_days, c.started_by", "FROM finance.closing_run c JOIN finance.period p ON p.id = c.period_id "
          + "WHERE c.company_id = ? AND c.status = 'CLOSED' AND c.finished_at >= ? AND c.finished_at < ?",
          "c.finished_at DESC", page, size, q.companyId(), KpiSupport.start(q), KpiSupport.end(q));
    }
    boolean f = q.filteredOn("ACCOUNT");
    return KpiSupport.page(jdbc, "SELECT e.number, e.entry_date, a.number AS account, l.description, l.debit, "
        + "l.credit", CASH + " AND e.entry_date >= ?" + (f ? " AND a.number = ?" : ""),
        "e.entry_date DESC, "
            + "e.number", page, size, f ? new Object[] {q.companyId(), q.to(), q.from(), q.dimensionValue()}
        : new Object[] {q.companyId(), q.to(), q.from()});
  }
}
