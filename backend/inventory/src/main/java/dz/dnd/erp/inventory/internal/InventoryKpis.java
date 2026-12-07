package dz.dnd.erp.inventory.internal;

import static dz.dnd.erp.platform.api.KpiSupport.args;

import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiSupport;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Stock indicators (Annexe H, SCE-037): value, coverage, near-expiry stock, inventory accuracy and variances. */
@Component
class InventoryKpis implements KpiProvider {

  private final JdbcTemplate jdbc;
  private final ItemCatalog items;
  private final Parameters parameters;

  InventoryKpis(JdbcTemplate jdbc, ItemCatalog items, Parameters parameters) {
    this.jdbc = jdbc;
    this.items = items;
    this.parameters = parameters;
  }

  @Override
  public List<Definition> definitions() {
    return List.of(
        new Definition("INV_STOCK_VALUE", "WMS", Unit.AMOUNT, false, null, null, List.of("ITEM"), false,
            "Valeur du stock", "Stock value", "قيمة المخزون"),
        new Definition("INV_COVERAGE_DAYS", "WMS", Unit.DAYS, false, new BigDecimal("30"), new BigDecimal("45"),
            List.of("ITEM"), false, "Couverture du stock (rotation)", "Stock coverage (turnover)", "تغطية المخزون"),
        new Definition("INV_NEAR_EXPIRY", "WMS", Unit.AMOUNT, false, null, null, List.of("ITEM"), false,
            "Stock proche DLC", "Stock close to expiry", "مخزون قريب من انتهاء الصلاحية"),
        new Definition("INV_COUNT_ACCURACY", "WMS", Unit.PERCENT, true, new BigDecimal("98"), new BigDecimal("95"),
            List.of("SESSION"), false, "Exactitude d'inventaire", "Inventory accuracy", "دقة الجرد"),
        new Definition("INV_COUNT_VARIANCE", "WMS", Unit.AMOUNT, false, null, null, List.of("SESSION"), false,
            "Écarts d'inventaire valorisés", "Valued inventory variances", "فروقات الجرد المقيمة"));
  }

  private static final String UNIT_COST = "(SELECT CASE WHEN c.quantity = 0 THEN 0 ELSE c.value / c.quantity END FROM "
      + "inventory.item_cost c WHERE c.company_id = b.company_id AND c.item_id = b.item_id)";
  private static final String SIGNED = "CASE WHEN m.movement_type = 'REVALUATION' THEN coalesce(m.value, 0) WHEN "
      + "m.to_location IS NOT NULL AND m.from_location IS NULL THEN coalesce(m.value, 0) WHEN m.from_location IS "
      + "NOT NULL "
      + "AND m.to_location IS NULL THEN -coalesce(m.value, 0) ELSE 0 END";

  private static String item(Query q, String alias) {
    return q.filteredOn("ITEM") ? " AND " + alias + ".item_id = CAST(? AS UUID)" : "";
  }

  private static Object[] itemArg(Query q) {
    return q.filteredOn("ITEM") ? new Object[] {q.dimensionValue()} : new Object[0];
  }

  /** Stock value at the end of the period: current value minus the valued movements recorded after. */
  private BigDecimal stockValue(Query q) {
    BigDecimal now = jdbc.queryForObject("SELECT coalesce(sum(c.value), 0) FROM inventory.item_cost c WHERE "
        + "c.company_id = ?" + item(q, "c"), BigDecimal.class, args(q.companyId(), itemArg(q)));
    if (!q.to().isBefore(LocalDate.now())) {
      return now;
    }
    BigDecimal after = jdbc.queryForObject("SELECT coalesce(sum(" + SIGNED + "), 0) FROM inventory.movement m WHERE "
        + "m.company_id = ? AND m.created_at >= ?" + item(q, "m"), BigDecimal.class, args(q.companyId(),
        KpiSupport.end(q), itemArg(q)));
    return now.subtract(after);
  }

  private int expiryDays(UUID company) {
    return Integer.parseInt(parameters.string("inventory.expiry-alert-days", company, "7"));
  }

  private static final String NEAR = " FROM inventory.stock_balance b JOIN inventory.lot l ON l.id = b.lot_id WHERE "
      + "b.company_id = ? AND l.expiry_date IS NOT NULL AND l.expiry_date <= ? AND b.qty_primary > 0";

  private static final String COUNTS = " FROM inventory.count_line cl JOIN inventory.count_session s ON s.id = "
      + "cl.session_id WHERE s.company_id = ? AND s.status = 'VALIDATED' AND s.validated_at >= ? AND s.validated_at "
      + "< ? "
      + "AND cl.counted_primary IS NOT NULL";

  private static String session(Query q) {
    return q.filteredOn("SESSION") ? " AND s.number = ?" : "";
  }

  private Object[] countArgs(Query q) {
    return args(q.companyId(), KpiSupport.start(q), KpiSupport.end(q), q.filteredOn("SESSION")
        ? new Object[] {q.dimensionValue()} : new Object[0]);
  }

  @Override
  public BigDecimal value(String code, Query q) {
    return switch (code) {
      case "INV_STOCK_VALUE" -> stockValue(q);
      case "INV_COVERAGE_DAYS" -> {
        BigDecimal issued = jdbc.queryForObject("SELECT coalesce(sum(m.value), 0) FROM inventory.movement m WHERE "
            + "m.company_id = ? AND m.movement_type = 'ISSUE' AND m.created_at >= ? AND m.created_at < "
            + "?" + item(q, "m"),
            BigDecimal.class, args(q.companyId(), KpiSupport.start(q), KpiSupport.end(q), itemArg(q)));
        long days = ChronoUnit.DAYS.between(q.from(), q.to()) + 1;
        yield issued.signum() == 0 ? null : stockValue(q).multiply(BigDecimal.valueOf(days)).divide(issued, 1,
            RoundingMode.HALF_UP);
      }
      case "INV_NEAR_EXPIRY" -> jdbc.queryForObject("SELECT coalesce(sum(b.qty_primary * " + UNIT_COST + "), 0)" + NEAR
          + item(q, "b"), BigDecimal.class, args(q.companyId(), q.to().plusDays(expiryDays(q.companyId())),
          itemArg(q)));
      case "INV_COUNT_ACCURACY" -> {
        Map<String, Object> r = jdbc.queryForMap("SELECT count(*) AS n, count(*) FILTER (WHERE cl.counted_primary = "
            + "cl.expected_primary) AS ok" + COUNTS + session(q), countArgs(q));
        yield KpiSupport.pct(KpiSupport.decimal(r.get("ok")), KpiSupport.decimal(r.get("n")));
      }
      case "INV_COUNT_VARIANCE" -> jdbc.queryForObject("SELECT coalesce(sum(abs(s.adjustment_value)), 0) FROM "
          + "inventory.count_session s WHERE s.company_id = ? AND s.status = 'VALIDATED' AND s.validated_at >= ? AND "
          + "s.validated_at < ?" + session(q), BigDecimal.class, countArgs(q));
      default -> null;
    };
  }

  private Function<String, String> itemLabel() {
    Map<String, String> cache = new HashMap<>();
    return key -> cache.computeIfAbsent(key, k -> items.find(UUID.fromString(k)).map(i -> i.code() + " — "
        + i.nameFr()).orElse(k));
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    return switch (code) {
      case "INV_STOCK_VALUE", "INV_COVERAGE_DAYS" -> KpiSupport.points(jdbc, "SELECT CAST(c.item_id AS VARCHAR) AS k, "
          + "c.value AS v FROM inventory.item_cost c WHERE c.company_id = ? AND c.value <> 0 ORDER BY c.value DESC",
          itemLabel(), q.companyId());
      case "INV_NEAR_EXPIRY" -> KpiSupport.points(jdbc, "SELECT CAST(b.item_id AS VARCHAR) AS k, sum(b.qty_primary * "
          + UNIT_COST + ") AS v" + NEAR + " GROUP BY b.item_id ORDER BY 2 DESC", itemLabel(), q.companyId(),
          q.to().plusDays(expiryDays(q.companyId())));
      case "INV_COUNT_ACCURACY" -> KpiSupport.points(jdbc, "SELECT s.number AS k, round(count(*) FILTER (WHERE "
          + "cl.counted_primary = cl.expected_primary) * 100.0 / count(*), 2) AS v" + COUNTS + " GROUP BY s.number "
          + "ORDER BY 2", null, q.companyId(), KpiSupport.start(q), KpiSupport.end(q));
      case "INV_COUNT_VARIANCE" -> KpiSupport.points(jdbc, "SELECT s.number AS k, abs(s.adjustment_value) AS v FROM "
          + "inventory.count_session s WHERE s.company_id = ? AND s.status = 'VALIDATED' AND s.validated_at >= ? AND "
          + "s.validated_at < ? ORDER BY 2 DESC NULLS LAST", null, q.companyId(), KpiSupport.start(q),
          KpiSupport.end(q));
      default -> List.of();
    };
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    PageResponse<Map<String, Object>> p = switch (code) {
      case "INV_STOCK_VALUE", "INV_COVERAGE_DAYS" -> KpiSupport.page(jdbc, "SELECT CAST(b.item_id AS VARCHAR) AS item, "
          + "l.lot_number, l.expiry_date, l.status, b.qty_primary, b.qty_secondary, round(b.qty_primary * " + UNIT_COST
          + ", 2) AS value, '/inventory/lots/' || l.id AS link", "FROM inventory.stock_balance b LEFT JOIN "
          + "inventory.lot "
          + "l ON l.id = b.lot_id WHERE b.company_id = ? AND b.qty_primary <> 0" + item(q, "b"), "value DESC NULLS "
          + "LAST",
          page, size, args(q.companyId(), itemArg(q)));
      case "INV_NEAR_EXPIRY" -> KpiSupport.page(jdbc, "SELECT CAST(b.item_id AS VARCHAR) AS item, l.lot_number, "
          + "l.expiry_date, l.status, b.qty_primary, b.qty_secondary, round(b.qty_primary * " + UNIT_COST + ", 2) AS "
          + "value, '/inventory/lots/' || l.id AS link", NEAR + item(q, "b"), "l.expiry_date, l.lot_number", page, size,
          args(q.companyId(), q.to().plusDays(expiryDays(q.companyId())), itemArg(q)));
      case "INV_COUNT_ACCURACY", "INV_COUNT_VARIANCE" -> KpiSupport.page(jdbc, "SELECT s.number AS session, "
          + "CAST(cl.item_id AS VARCHAR) AS item, cl.expected_primary, cl.counted_primary, cl.counted_primary - "
          + "cl.expected_primary AS gap, cl.counted_by, '/inventory/counts/' || s.id AS link", COUNTS + session(q)
          + " AND cl.counted_primary <> cl.expected_primary", "s.number, item", page, size, countArgs(q));
      default -> new PageResponse<>(List.of(), page, size, 0, 0);
    };
    Function<String, String> label = itemLabel();
    p.content().forEach(r -> r.computeIfPresent("item", (k, v) -> label.apply(v.toString())));
    return p;
  }
}
