package dz.dnd.erp.warehouse.internal;

import static dz.dnd.erp.platform.api.KpiSupport.args;

import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiSupport;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Warehouse indicators (Annexe H): lines picked per hour, pick lists shipped on time (within 24 h). */
@Component
class WarehouseKpis implements KpiProvider {

  private final JdbcTemplate jdbc;

  WarehouseKpis(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<Definition> definitions() {
    return List.of(
        new Definition("WMS_LINES_PER_HOUR", "WMS", Unit.RATIO, true, new BigDecimal("20"), new BigDecimal("10"),
            List.of("PICKER"), false, "Lignes préparées par heure", "Lines picked per hour", "الأسطر المحضرة في "
                + "الساعة"),
        new Definition("WMS_ON_TIME_PICK", "WMS", Unit.PERCENT, true, new BigDecimal("95"), new BigDecimal("90"),
            List.of(), false, "Préparations expédiées à l'heure (24 h)", "Pick lists shipped on time (24 h)",
            "التحضيرات المشحونة في الوقت"));
  }

  private static final String PICKS = " FROM warehouse.pick_line pl JOIN warehouse.pick_list p ON p.id = "
      + "pl.pick_list_id "
      + "WHERE p.company_id = ? AND pl.picked_at >= ? AND pl.picked_at < ?";
  private static final String SHIPPED = " FROM warehouse.pick_list p WHERE p.company_id = ? AND p.shipped_at >= ? AND "
      + "p.shipped_at < ?";
  private static final String ON_TIME = "p.shipped_at <= p.created_at + INTERVAL '24 hours'";

  private static String picker(Query q) {
    return q.filteredOn("PICKER") ? " AND pl.picked_by = ?" : "";
  }

  private static Object[] pickArgs(Query q) {
    return args(q.companyId(), KpiSupport.start(q), KpiSupport.end(q), q.filteredOn("PICKER")
        ? new Object[] {q.dimensionValue()} : new Object[0]);
  }

  /** Lines / distinct (picker, hour) slots worked. */
  private static final String RATE = "round(count(*) * 1.0 / NULLIF(count(DISTINCT (pl.picked_by, date_trunc('hour', "
      + "pl.picked_at))), 0), 2)";

  @Override
  public BigDecimal value(String code, Query q) {
    return switch (code) {
      case "WMS_LINES_PER_HOUR" -> jdbc.queryForObject("SELECT " + RATE + PICKS + picker(q), BigDecimal.class,
          pickArgs(q));
      case "WMS_ON_TIME_PICK" -> {
        Map<String, Object> r = jdbc.queryForMap("SELECT count(*) AS n, count(*) FILTER (WHERE " + ON_TIME + ") AS ok"
            + SHIPPED, q.companyId(), KpiSupport.start(q), KpiSupport.end(q));
        BigDecimal v = KpiSupport.pct(KpiSupport.decimal(r.get("ok")), KpiSupport.decimal(r.get("n")));
        yield v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
      }
      default -> null;
    };
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    if (!"WMS_LINES_PER_HOUR".equals(code)) {
      return List.of();
    }
    return KpiSupport.points(jdbc, "SELECT pl.picked_by AS k, " + RATE + " AS v" + PICKS + " GROUP BY pl.picked_by "
        + "ORDER BY 2 DESC", null, q.companyId(), KpiSupport.start(q), KpiSupport.end(q));
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    if ("WMS_ON_TIME_PICK".equals(code)) {
      return KpiSupport.page(jdbc, "SELECT p.number, p.customer_ref, p.created_at, p.shipped_at, " + ON_TIME
          + " AS on_time, '/warehouse/picking/' || p.id AS link", SHIPPED, "p.shipped_at DESC", page, size,
          q.companyId(), KpiSupport.start(q), KpiSupport.end(q));
    }
    return KpiSupport.page(jdbc, "SELECT p.number, pl.lot_number, pl.picked_primary, pl.picked_secondary, "
        + "pl.picked_by, "
        + "pl.picked_at, '/warehouse/picking/' || p.id AS link", PICKS + picker(q), "pl.picked_at DESC", page, size,
        pickArgs(q));
  }
}
