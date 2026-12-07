package dz.dnd.erp.platform.internal.helpdesk;

import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiSupport;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** IT indicators (Annexe H — DSI, §4.3 support ERP): P1/P2 incidents and their resolution time (all companies). */
@Component
class HelpdeskKpis implements KpiProvider {

  private final JdbcTemplate jdbc;

  HelpdeskKpis(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<Definition> definitions() {
    return List.of(
        new Definition("DSI_OPEN_INCIDENTS", "DSI", Unit.COUNT, false, new BigDecimal("3"), new BigDecimal("6"),
            List.of("PRIORITY"), false, "Incidents P1/P2 déclarés", "P1/P2 incidents reported", "حوادث P1/P2 المصرح "
                + "بها"),
        new Definition("DSI_RESOLUTION_HOURS", "DSI", Unit.HOURS, false, new BigDecimal("8"), new BigDecimal("24"),
            List.of("PRIORITY"), false, "Délai de résolution P1/P2", "P1/P2 resolution time", "مدة حل الحوادث P1/P2"));
  }

  private static final String CREATED = " FROM platform.helpdesk_ticket t WHERE t.priority IN ('P1', 'P2') AND "
      + "t.created_at >= ? AND t.created_at < ?";
  private static final String RESOLVED = " FROM platform.helpdesk_ticket t WHERE t.priority IN ('P1', 'P2') AND "
      + "t.resolved_at >= ? AND t.resolved_at < ?";
  private static final String HOURS = "extract(epoch FROM (t.resolved_at - t.created_at)) / 3600";

  private static String prio(Query q) {
    return q.filteredOn("PRIORITY") ? " AND t.priority = ?" : "";
  }

  private static Object[] a(Query q) {
    Object[] base = {KpiSupport.start(q), KpiSupport.end(q)};
    return q.filteredOn("PRIORITY") ? KpiSupport.args(base, q.dimensionValue()) : base;
  }

  @Override
  public BigDecimal value(String code, Query q) {
    return "DSI_OPEN_INCIDENTS".equals(code)
        ? jdbc.queryForObject("SELECT count(*)" + CREATED + prio(q), BigDecimal.class, a(q))
        : jdbc.queryForObject("SELECT round(avg(" + HOURS + "), 2)" + RESOLVED + prio(q), BigDecimal.class, a(q));
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    return "DSI_OPEN_INCIDENTS".equals(code)
        ? KpiSupport.points(jdbc, "SELECT t.priority AS k, count(*) AS v" + CREATED + " GROUP BY 1 ORDER BY 1", null,
            KpiSupport.start(q), KpiSupport.end(q))
        : KpiSupport.points(jdbc, "SELECT t.priority AS k, round(avg(" + HOURS + "), 2) AS v" + RESOLVED
            + " GROUP BY 1 ORDER BY 1", null, KpiSupport.start(q), KpiSupport.end(q));
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    boolean created = "DSI_OPEN_INCIDENTS".equals(code);
    return KpiSupport.page(jdbc, "SELECT t.number, t.title, t.priority, t.status, t.created_at, t.resolved_at, "
        + "round(" + HOURS + ", 2) AS hours, '/helpdesk' AS link", (created ? CREATED : RESOLVED) + prio(q),
        "t.created_at DESC", page, size, a(q));
  }
}
