package dz.dnd.erp.purchasing.internal;

import static dz.dnd.erp.platform.api.KpiSupport.args;

import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiSupport;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Purchasing indicators (Annexe H): requisition → order lead time, supplier on-time delivery, spend. */
@Component
class PurchasingKpis implements KpiProvider {

  private final JdbcTemplate jdbc;
  private final PartnerDirectory partners;

  PurchasingKpis(JdbcTemplate jdbc, PartnerDirectory partners) {
    this.jdbc = jdbc;
    this.partners = partners;
  }

  @Override
  public List<Definition> definitions() {
    return List.of(
        new Definition("PUR_LEAD_TIME", "PURCHASING", Unit.DAYS, false, new BigDecimal("5"), new BigDecimal("10"),
            List.of("SUPPLIER"), false, "Délai demande d'achat → commande", "Requisition to order lead time",
            "مدة طلب الشراء إلى الأمر"),
        new Definition("PUR_SUPPLIER_ON_TIME", "PURCHASING", Unit.PERCENT, true, new BigDecimal("90"),
            new BigDecimal("80"), List.of("SUPPLIER"), false, "Ponctualité des fournisseurs", "Supplier on-time "
                + "delivery",
            "التزام الموردين بالآجال"),
        new Definition("PUR_SPEND", "PURCHASING", Unit.AMOUNT, false, null, null, List.of("SUPPLIER"), false,
            "Achats facturés", "Invoiced spend", "المشتريات المفوترة"));
  }

  private static final String LEAD = " FROM purchasing.purchase_order po JOIN purchasing.requisition r ON r.id = "
      + "po.requisition_id WHERE po.company_id = ? AND po.order_date >= ? AND po.order_date < ? AND r.approved_at "
      + "IS NOT "
      + "NULL AND po.status <> 'CANCELLED'";
  private static final String RECEIPTS = " FROM purchasing.receipt rc JOIN purchasing.purchase_order po ON po.id = "
      + "rc.po_id WHERE rc.company_id = ? AND rc.delivered_at >= ? AND rc.delivered_at < ?";
  private static final String SPEND = " FROM purchasing.supplier_invoice si WHERE si.company_id = ? AND "
      + "si.invoice_date "
      + ">= ? AND si.invoice_date < ? AND si.status <> 'CANCELLED'";
  private static final String ON_TIME = "CAST(rc.delivered_at AS DATE) <= coalesce(po.expected_date, "
      + "CAST(rc.delivered_at AS DATE))";

  private static String supplier(Query q, String alias) {
    return q.filteredOn("SUPPLIER") ? " AND " + alias + ".supplier_id = CAST(? AS UUID)" : "";
  }

  private static Object[] dates(Query q, boolean timestamps) {
    Object[] base = timestamps ? args(q.companyId(), KpiSupport.start(q), KpiSupport.end(q))
        : args(q.companyId(), q.from(), KpiSupport.dayAfter(q));
    return q.filteredOn("SUPPLIER") ? args(base, q.dimensionValue()) : base;
  }

  @Override
  public BigDecimal value(String code, Query q) {
    return switch (code) {
      case "PUR_LEAD_TIME" -> {
        BigDecimal v = jdbc.queryForObject("SELECT avg(po.order_date - CAST(r.approved_at AS DATE))" + LEAD
            + supplier(q, "po"), BigDecimal.class, dates(q, false));
        yield v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
      }
      case "PUR_SUPPLIER_ON_TIME" -> {
        Map<String, Object> r = jdbc.queryForMap("SELECT count(*) AS n, count(*) FILTER (WHERE " + ON_TIME
            + ") AS ok" + RECEIPTS + supplier(q, "po"), dates(q, true));
        yield KpiSupport.pct(KpiSupport.decimal(r.get("ok")), KpiSupport.decimal(r.get("n")));
      }
      case "PUR_SPEND" -> jdbc.queryForObject("SELECT coalesce(sum(CASE WHEN si.kind = 'CREDIT_NOTE' THEN -si.net ELSE "
          + "si.net END), 0)" + SPEND + supplier(q, "si"), BigDecimal.class, dates(q, false));
      default -> null;
    };
  }

  private Function<String, String> partnerLabel() {
    Map<String, String> cache = new HashMap<>();
    return key -> cache.computeIfAbsent(key, k -> partners.find(UUID.fromString(k)).map(p -> p.code() + " — "
        + p.legalName()).orElse(k));
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    return switch (code) {
      case "PUR_LEAD_TIME" -> KpiSupport.points(jdbc, "SELECT CAST(po.supplier_id AS VARCHAR) AS k, round(avg("
          + "po.order_date - CAST(r.approved_at AS DATE)), 2) AS v" + LEAD + supplier(q, "po") + " GROUP BY 1 ORDER "
          + "BY 2 "
          + "DESC", partnerLabel(), dates(q, false));
      case "PUR_SUPPLIER_ON_TIME" -> KpiSupport.points(jdbc, "SELECT CAST(po.supplier_id AS VARCHAR) AS k, "
          + "round(count(*) "
          + "FILTER (WHERE " + ON_TIME + ") * 100.0 / count(*), 2) AS v" + RECEIPTS + supplier(q, "po") + " GROUP BY 1 "
          + "ORDER BY 2", partnerLabel(), dates(q, true));
      case "PUR_SPEND" -> KpiSupport.points(jdbc, "SELECT CAST(si.supplier_id AS VARCHAR) AS k, sum(CASE WHEN "
          + "si.kind = "
          + "'CREDIT_NOTE' THEN -si.net ELSE si.net END) AS v" + SPEND + supplier(q, "si") + " GROUP BY 1 ORDER BY "
          + "2 DESC",
          partnerLabel(), dates(q, false));
      default -> List.of();
    };
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    PageResponse<Map<String, Object>> p = switch (code) {
      case "PUR_LEAD_TIME" -> KpiSupport.page(jdbc, "SELECT po.number, r.number AS requisition, CAST(r.approved_at AS "
          + "DATE) AS approved_on, po.order_date, po.order_date - CAST(r.approved_at AS DATE) AS days, "
          + "CAST(po.supplier_id AS VARCHAR) AS supplier, '/purchasing/orders/' || po.id AS link", LEAD
          + supplier(q, "po"), "po.order_date DESC", page, size, dates(q, false));
      case "PUR_SUPPLIER_ON_TIME" -> KpiSupport.page(jdbc, "SELECT rc.number, po.number AS order_number, "
          + "po.expected_date, rc.delivered_at, " + ON_TIME + " AS on_time, CAST(po.supplier_id AS VARCHAR) AS "
          + "supplier, "
          + "'/purchasing/orders/' || po.id AS link", RECEIPTS + supplier(q, "po"), "rc.delivered_at DESC", page, size,
          dates(q, true));
      case "PUR_SPEND" -> KpiSupport.page(jdbc, "SELECT si.number, si.kind, si.invoice_date, si.net, si.status, "
          + "CAST(si.supplier_id AS VARCHAR) AS supplier, '/purchasing/invoices/' || si.id AS link", SPEND
          + supplier(q, "si"), "si.invoice_date DESC", page, size, dates(q, false));
      default -> new PageResponse<>(List.of(), page, size, 0, 0);
    };
    Function<String, String> label = partnerLabel();
    p.content().forEach(r -> r.computeIfPresent("supplier", (k, v) -> label.apply(v.toString())));
    return p;
  }
}
