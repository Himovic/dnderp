package dz.dnd.erp.production.internal;

import static dz.dnd.erp.platform.api.KpiSupport.args;

import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiSupport;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Production indicators (Annexe H, SCE-038): volumes, yield vs standard, scrap rate and value, downtime. */
@Component
class ProductionKpis implements KpiProvider {

  private final JdbcTemplate jdbc;
  private final ItemCatalog items;

  ProductionKpis(JdbcTemplate jdbc, ItemCatalog items) {
    this.jdbc = jdbc;
    this.items = items;
  }

  @Override
  public List<Definition> definitions() {
    List<String> dims = List.of("ITEM", "ORDER");
    return List.of(
        new Definition("PRD_VOLUME", "PRODUCTION", Unit.KG, true, null, null, dims, false, "Volume produit",
            "Output volume", "حجم الإنتاج"),
        new Definition("PRD_YIELD", "PRODUCTION", Unit.PERCENT, true, new BigDecimal("70"), new BigDecimal("65"), dims,
            false, "Rendement matière réel", "Actual material yield", "المردود الفعلي"),
        new Definition("PRD_YIELD_GAP", "PRODUCTION", Unit.PERCENT, true, new BigDecimal("-1"), new BigDecimal("-3"),
            dims, false, "Écart de rendement au standard (points)", "Yield gap to standard (points)",
            "فارق المردود عن المعيار"),
        new Definition("PRD_SCRAP_RATE", "PRODUCTION", Unit.PERCENT, false, new BigDecimal("3"), new BigDecimal("5"),
            dims, false, "Taux de rebut", "Scrap rate", "نسبة الفاقد"),
        new Definition("PRD_SCRAP_VALUE", "PRODUCTION", Unit.AMOUNT, false, null, null, dims, false,
            "Valeur des rebuts", "Scrap value", "قيمة الفاقد"),
        new Definition("PRD_DOWNTIME", "PRODUCTION", Unit.HOURS, false, new BigDecimal("8"), new BigDecimal("16"),
            List.of("REASON", "ORDER"), false, "Heures d'arrêt de production", "Production downtime hours",
            "ساعات توقف الإنتاج"));
  }

  /** Orders completed in the period (yield, volume, scrap). */
  private static final String DONE = " FROM production.production_order o WHERE o.company_id = ? AND o.status IN "
      + "('COMPLETED', 'CLOSED') AND o.completed_at >= ? AND o.completed_at < ?";
  private static final String DECL = " FROM production.declaration d JOIN production.production_order o ON o.id = "
      + "d.order_id WHERE o.company_id = ? AND d.declared_at >= ? AND d.declared_at < ?";

  private static String filter(Query q) {
    if (q.filteredOn("ITEM")) {
      return " AND o.item_id = CAST(? AS UUID)";
    }
    if (q.filteredOn("ORDER")) {
      return " AND o.number = ?";
    }
    return q.filteredOn("REASON") ? " AND coalesce(d.reason, '-') = ?" : "";
  }

  private static Object[] a(Query q) {
    boolean f = q.filtered() && List.of("ITEM", "ORDER", "REASON").contains(q.dimension());
    return args(q.companyId(), KpiSupport.start(q), KpiSupport.end(q), f ? new Object[] {q.dimensionValue()}
        : new Object[0]);
  }

  private static String measure(String code) {
    return switch (code) {
      case "PRD_VOLUME" -> "coalesce(sum(o.output_weight), 0)";
      case "PRD_YIELD" -> "round(sum(o.output_weight) * 100 / NULLIF(sum(o.input_weight), 0), 2)";
      case "PRD_YIELD_GAP" -> "round(avg(o.yield_pct - o.standard_yield_pct), 2)";
      case "PRD_SCRAP_RATE" -> "round(sum(o.scrap_weight) * 100 / NULLIF(sum(o.input_weight), 0), 2)";
      default -> null;
    };
  }

  @Override
  public BigDecimal value(String code, Query q) {
    return switch (code) {
      case "PRD_VOLUME", "PRD_YIELD", "PRD_YIELD_GAP", "PRD_SCRAP_RATE" -> jdbc.queryForObject("SELECT "
          + measure(code) + DONE + filter(q), BigDecimal.class, a(q));
      case "PRD_SCRAP_VALUE" -> jdbc.queryForObject("SELECT coalesce(sum(d.value), 0)" + DECL + " AND d.kind = 'SCRAP'"
          + filter(q), BigDecimal.class, a(q));
      case "PRD_DOWNTIME" -> jdbc.queryForObject("SELECT round(coalesce(sum(d.minutes), 0) / 60.0, 2)" + DECL
          + " AND d.kind = 'DOWNTIME'" + filter(q), BigDecimal.class, a(q));
      default -> null;
    };
  }

  private Function<String, String> itemLabel() {
    Map<String, String> cache = new HashMap<>();
    return key -> cache.computeIfAbsent(key, k -> {
      try {
        return items.find(UUID.fromString(k)).map(i -> i.code() + " — " + i.nameFr()).orElse(k);
      } catch (IllegalArgumentException e) {
        return k;
      }
    });
  }

  private static String group(String dimension) {
    return switch (dimension) {
      case "ITEM" -> "CAST(o.item_id AS VARCHAR)";
      case "ORDER" -> "o.number";
      default -> "coalesce(d.reason, '-')";
    };
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    Function<String, String> label = "ITEM".equals(dimension) ? itemLabel() : null;
    return switch (code) {
      case "PRD_VOLUME", "PRD_YIELD", "PRD_YIELD_GAP", "PRD_SCRAP_RATE" -> KpiSupport.points(jdbc, "SELECT "
          + group(dimension) + " AS k, " + measure(code) + " AS v" + DONE + filter(q) + " GROUP BY 1 ORDER BY 2 DESC "
          + "NULLS LAST", label, a(q));
      case "PRD_SCRAP_VALUE" -> KpiSupport.points(jdbc, "SELECT " + group(dimension) + " AS k, sum(d.value) AS v" + DECL
          + " AND d.kind = 'SCRAP'" + filter(q) + " GROUP BY 1 ORDER BY 2 DESC", label, a(q));
      case "PRD_DOWNTIME" -> KpiSupport.points(jdbc, "SELECT " + group(dimension) + " AS k, round(sum(d.minutes) / "
          + "60.0, 2) AS v" + DECL + " AND d.kind = 'DOWNTIME'" + filter(q) + " GROUP BY 1 ORDER BY 2 DESC", label,
          a(q));
      default -> List.of();
    };
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    PageResponse<Map<String, Object>> p = switch (code) {
      case "PRD_SCRAP_VALUE", "PRD_DOWNTIME" -> KpiSupport.page(jdbc, "SELECT o.number, d.kind, CAST(d.item_id AS "
          + "VARCHAR) AS item, d.qty_primary, d.value, d.minutes, d.reason, d.declared_by, d.declared_at, "
          + "'/production/orders/' || o.id AS link", DECL + " AND d.kind = '" + ("PRD_DOWNTIME".equals(code)
          ? "DOWNTIME" : "SCRAP") + "'" + filter(q), "d.declared_at DESC", page, size, a(q));
      default -> KpiSupport.page(jdbc, "SELECT o.number, CAST(o.item_id AS VARCHAR) AS item, o.completed_at, "
          + "o.input_weight, o.output_weight, o.scrap_weight, o.yield_pct, o.standard_yield_pct, o.variance, "
          + "'/production/orders/' || o.id AS link", DONE + filter(q), "o.completed_at DESC", page, size, a(q));
    };
    Function<String, String> label = itemLabel();
    p.content().forEach(r -> r.computeIfPresent("item", (k, v) -> label.apply(v.toString())));
    return p;
  }
}
