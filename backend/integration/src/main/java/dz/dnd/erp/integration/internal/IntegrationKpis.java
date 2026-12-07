package dz.dnd.erp.integration.internal;

import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiSupport;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** IT indicators of the interfaces (DSI-165): error rate and volume of messages, by interface. */
@Component
class IntegrationKpis implements KpiProvider {

  private final JdbcTemplate jdbc;

  IntegrationKpis(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<Definition> definitions() {
    return List.of(
        new Definition("INT_ERROR_RATE", "DSI", Unit.PERCENT, false, new BigDecimal("2"), new BigDecimal("5"),
            List.of("INTERFACE"), false, "Taux d'erreur des interfaces", "Interface error rate",
            "نسبة أخطاء الواجهات"),
        new Definition("INT_MESSAGES", "DSI", Unit.COUNT, true, null, null, List.of("INTERFACE"), false,
            "Messages d'interface échangés", "Interface messages exchanged", "رسائل الواجهات المتبادلة"));
  }

  /** Messages of the company (and of the interfaces common to every company) created in the period. */
  private static final String FROM = " FROM integration.message m WHERE (m.company_id = ? OR m.company_id IS NULL) "
      + "AND m.created_at >= ? AND m.created_at < ?";
  private static final String ERRORS = "count(*) FILTER (WHERE m.status IN ('FAILED', 'DEAD') OR m.attempts > 1)";

  private static String filter(Query q) {
    return q.filteredOn("INTERFACE") ? " AND m.interface_code = ?" : "";
  }

  private static Object[] a(Query q) {
    Object[] base = {q.companyId(), KpiSupport.start(q), KpiSupport.end(q)};
    return q.filteredOn("INTERFACE") ? KpiSupport.args(base, q.dimensionValue()) : base;
  }

  @Override
  public BigDecimal value(String code, Query q) {
    Map<String, Object> r = jdbc.queryForMap("SELECT count(*) AS total, " + ERRORS + " AS errors" + FROM + filter(q),
        a(q));
    BigDecimal total = KpiSupport.decimal(r.get("total"));
    return "INT_MESSAGES".equals(code) ? total : KpiSupport.pct(KpiSupport.decimal(r.get("errors")), total);
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    String v = "INT_MESSAGES".equals(code) ? "count(*)"
        : "round(100.0 * " + ERRORS + " / NULLIF(count(*), 0), 2)";
    return KpiSupport.points(jdbc, "SELECT m.interface_code AS k, " + v + " AS v" + FROM
        + " GROUP BY 1 ORDER BY 2 DESC NULLS LAST", null, q.companyId(), KpiSupport.start(q), KpiSupport.end(q));
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    String errorsOnly = "INT_ERROR_RATE".equals(code) ? " AND (m.status IN ('FAILED', 'DEAD') OR m.attempts > 1)" : "";
    return KpiSupport.page(jdbc, "SELECT m.interface_code AS interface, m.direction, m.event_type, m.status, "
        + "m.attempts, m.last_error, m.created_at, '/integration/messages/' || m.id AS link", FROM + filter(q)
        + errorsOnly, "m.created_at DESC", page, size, a(q));
  }
}
