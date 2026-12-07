package dz.dnd.erp.sales.internal;

import static dz.dnd.erp.platform.api.KpiSupport.args;
import static dz.dnd.erp.platform.api.KpiSupport.pct;

import dz.dnd.erp.masterdata.ItemCatalog;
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

/** Sales indicators (Annexe H — DG, commercial, finance): revenue, margin, service, lead time, DSO, overdue. */
@Component
class SalesKpis implements KpiProvider {

  private static final List<String> SALES_DIMS = List.of("CUSTOMER", "CHANNEL", "ITEM", "SALESPERSON");

  private final JdbcTemplate jdbc;
  private final PartnerDirectory partners;
  private final ItemCatalog items;

  SalesKpis(JdbcTemplate jdbc, PartnerDirectory partners, ItemCatalog items) {
    this.jdbc = jdbc;
    this.partners = partners;
    this.items = items;
  }

  @Override
  public List<Definition> definitions() {
    return List.of(
        new Definition("SAL_REVENUE", "SALES", Unit.AMOUNT, true, null, null, SALES_DIMS, false,
            "Chiffre d'affaires net", "Net revenue", "رقم الأعمال الصافي"),
        new Definition("SAL_MARGIN", "SALES", Unit.AMOUNT, true, null, null, SALES_DIMS, false,
            "Marge brute", "Gross margin", "الهامش الإجمالي"),
        new Definition("SAL_MARGIN_PCT", "SALES", Unit.PERCENT, true, new BigDecimal("15"), new BigDecimal("8"),
            SALES_DIMS, false, "Taux de marge", "Margin rate", "نسبة الهامش"),
        new Definition("SAL_SERVICE_RATE", "SALES", Unit.PERCENT, true, new BigDecimal("95"), new BigDecimal("90"),
            List.of("CUSTOMER"), false, "Taux de service (livré à temps)", "Service rate (on time)",
            "نسبة الخدمة (في الوقت)"),
        new Definition("SAL_LEAD_TIME", "SALES", Unit.DAYS, false, new BigDecimal("3"), new BigDecimal("5"),
            List.of("CUSTOMER"), false, "Délai commande → livraison", "Order to delivery lead time",
            "مدة الطلب إلى التسليم"),
        new Definition("SAL_DSO", "FINANCE", Unit.DAYS, false, new BigDecimal("45"), new BigDecimal("60"), List.of(),
            false, "DSO (délai moyen d'encaissement)", "DSO (days sales outstanding)", "متوسط مدة التحصيل"),
        new Definition("SAL_OVERDUE", "FINANCE", Unit.AMOUNT, false, null, null, List.of("AGING", "CUSTOMER"), false,
            "Encours clients échu", "Overdue receivables", "المستحقات المتأخرة"));
  }

  // ---------------------------------------------------------------- shared SQL

  private static final String LINES = " FROM sales.invoice_line il JOIN sales.invoice i ON i.id = il.invoice_id LEFT "
      + "JOIN sales.sales_order o ON o.id = i.order_id LEFT JOIN sales.delivery_line dl ON dl.id = il.delivery_line_id "
      + "LEFT JOIN sales.delivery d ON d.id = dl.delivery_id LEFT JOIN (SELECT delivery_id, sum(qty_primary) AS qty "
      + "FROM sales.delivery_line GROUP BY delivery_id) dt ON dt.delivery_id = d.id WHERE i.company_id = ? AND "
      + "i.invoice_date >= ? AND i.invoice_date < ?";
  private static final String COST = "coalesce(d.cost_value * dl.qty_primary / NULLIF(dt.qty, 0), 0)";

  private static String filter(Query q) {
    if (!q.filtered()) {
      return "";
    }
    return switch (q.dimension()) {
      case "CUSTOMER" -> " AND i.customer_id = CAST(? AS UUID)";
      case "CHANNEL" -> " AND o.channel = ?";
      case "ITEM" -> " AND il.item_id = CAST(? AS UUID)";
      case "SALESPERSON" -> " AND o.created_by = ?";
      default -> "";
    };
  }

  private static Object[] filterArg(Query q) {
    return q.filtered() && List.of("CUSTOMER", "CHANNEL", "ITEM", "SALESPERSON").contains(q.dimension())
        ? new Object[] {q.dimensionValue()} : new Object[0];
  }

  private Object[] base(Query q) {
    return args(q.companyId(), q.from(), KpiSupport.dayAfter(q), filterArg(q));
  }

  /** Credit notes validated in the period, with the dimensions of the credited invoice line. */
  private static final String CREDITS = " FROM sales.credit_note_line cl JOIN sales.credit_note c ON c.id = "
      + "cl.credit_note_id JOIN sales.invoice_line il ON il.id = cl.invoice_line_id JOIN sales.invoice i ON i.id = "
      + "c.invoice_id LEFT JOIN sales.sales_order o ON o.id = i.order_id WHERE c.company_id = ? AND c.status = "
      + "'VALIDATED' AND c.validated_at >= ? AND c.validated_at < ?";

  /**
   * Net sales movements of the period: invoice lines (net, cost of goods) minus validated credit notes, so that the
   * value, its breakdown and its margin always agree.
   */
  private static String moves(Query q) {
    return " FROM (SELECT i.customer_id, o.channel, il.item_id, o.created_by, il.net, " + COST + " AS cost" + LINES
        + filter(q) + " UNION ALL SELECT i.customer_id, o.channel, il.item_id, o.created_by, -cl.net, 0" + CREDITS
        + filter(q) + ") m";
  }

  private Object[] movesArgs(Query q) {
    return args(base(q), q.companyId(), KpiSupport.start(q), KpiSupport.end(q), filterArg(q));
  }

  private BigDecimal revenue(Query q) {
    return jdbc.queryForObject("SELECT coalesce(sum(m.net), 0)" + moves(q), BigDecimal.class, movesArgs(q));
  }

  private BigDecimal margin(Query q) {
    return jdbc.queryForObject("SELECT coalesce(sum(m.net - m.cost), 0)" + moves(q), BigDecimal.class, movesArgs(q));
  }

  private static final String SHIPPED = " FROM sales.delivery d JOIN sales.sales_order o ON o.id = d.order_id WHERE "
      + "d.company_id = ? AND d.shipped_at >= ? AND d.shipped_at < ?";

  private static String deliveryFilter(Query q) {
    return q.filteredOn("CUSTOMER") ? " AND d.customer_id = CAST(? AS UUID)" : "";
  }

  private Object[] deliveryArgs(Query q) {
    return args(q.companyId(), KpiSupport.start(q), KpiSupport.end(q), q.filteredOn("CUSTOMER")
        ? new Object[] {q.dimensionValue()} : new Object[0]);
  }

  private static final String OPEN = "(i.gross - i.paid - i.credited)";

  @Override
  public BigDecimal value(String code, Query q) {
    return switch (code) {
      case "SAL_REVENUE" -> revenue(q);
      case "SAL_MARGIN" -> margin(q);
      case "SAL_MARGIN_PCT" -> pct(margin(q), revenue(q));
      case "SAL_SERVICE_RATE" -> {
        Map<String, Object> r = jdbc.queryForMap("SELECT count(*) AS n, count(*) FILTER (WHERE CAST(d.shipped_at AS "
            + "DATE) <= coalesce(o.requested_date, o.order_date + 2)) AS on_time" + SHIPPED + deliveryFilter(q),
            deliveryArgs(q));
        yield pct(KpiSupport.decimal(r.get("on_time")), KpiSupport.decimal(r.get("n")));
      }
      case "SAL_LEAD_TIME" -> {
        BigDecimal v = jdbc.queryForObject("SELECT avg(extract(epoch FROM (d.shipped_at - o.created_at)) / 86400)"
            + SHIPPED + deliveryFilter(q), BigDecimal.class, deliveryArgs(q));
        yield v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
      }
      case "SAL_DSO" -> {
        BigDecimal open = jdbc.queryForObject("SELECT coalesce(sum(" + OPEN + "), 0) FROM sales.invoice i WHERE "
            + "i.company_id = ? AND i.invoice_date <= ? AND i.status IN ('POSTED', 'PARTIALLY_PAID')", BigDecimal.class,
            q.companyId(), q.to());
        BigDecimal sales90 = jdbc.queryForObject("SELECT coalesce(sum(i.gross), 0) FROM sales.invoice i WHERE "
            + "i.company_id = ? AND i.invoice_date > ? AND i.invoice_date <= ?", BigDecimal.class, q.companyId(),
            q.to().minusDays(90), q.to());
        yield sales90.signum() == 0 ? null : open.multiply(BigDecimal.valueOf(90)).divide(sales90, 1,
            RoundingMode.HALF_UP);
      }
      case "SAL_OVERDUE" -> jdbc.queryForObject("SELECT coalesce(sum(" + OPEN + "), 0) FROM sales.invoice i WHERE "
          + "i.company_id = ? AND i.due_date < ? AND i.status IN ('POSTED', 'PARTIALLY_PAID')" + overdueFilter(q),
          BigDecimal.class, overdueArgs(q));
      default -> null;
    };
  }

  private static final String AGING = "CASE WHEN ? - i.due_date <= 30 THEN '0-30' WHEN ? - i.due_date <= 60 THEN "
      + "'31-60' WHEN ? - i.due_date <= 90 THEN '61-90' ELSE '>90' END";

  private static String overdueFilter(Query q) {
    if (q.filteredOn("CUSTOMER")) {
      return " AND i.customer_id = CAST(? AS UUID)";
    }
    return q.filteredOn("AGING") ? " AND " + AGING + " = ?" : "";
  }

  private Object[] overdueArgs(Query q) {
    if (q.filteredOn("CUSTOMER")) {
      return args(q.companyId(), q.to(), q.dimensionValue());
    }
    return q.filteredOn("AGING") ? args(q.companyId(), q.to(), q.to(), q.to(), q.to(), q.dimensionValue())
        : args(q.companyId(), q.to());
  }

  private Function<String, String> partnerLabel() {
    Map<String, String> cache = new HashMap<>();
    return key -> cache.computeIfAbsent(key, k -> {
      try {
        return partners.find(UUID.fromString(k)).map(p -> p.code() + " — " + p.legalName()).orElse(k);
      } catch (IllegalArgumentException e) {
        return k;
      }
    });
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
      case "CUSTOMER" -> "CAST(m.customer_id AS VARCHAR)";
      case "CHANNEL" -> "coalesce(m.channel, 'DIRECT')";
      case "ITEM" -> "CAST(m.item_id AS VARCHAR)";
      case "SALESPERSON" -> "coalesce(m.created_by, '-')";
      default -> throw new IllegalArgumentException(dimension);
    };
  }

  private Function<String, String> label(String dimension) {
    return switch (dimension) {
      case "CUSTOMER" -> partnerLabel();
      case "ITEM" -> itemLabel();
      default -> null;
    };
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    switch (code) {
      case "SAL_REVENUE", "SAL_MARGIN", "SAL_MARGIN_PCT" -> {
        String measure = switch (code) {
          case "SAL_REVENUE" -> "sum(m.net)";
          case "SAL_MARGIN" -> "sum(m.net - m.cost)";
          default -> "CASE WHEN sum(m.net) = 0 THEN NULL ELSE round(sum(m.net - m.cost) * 100 / sum(m.net), 2) END";
        };
        return KpiSupport.points(jdbc, "SELECT " + group(dimension) + " AS k, " + measure + " AS v" + moves(q)
            + " GROUP BY 1 ORDER BY 2 DESC NULLS LAST", label(dimension), movesArgs(q));
      }
      case "SAL_SERVICE_RATE", "SAL_LEAD_TIME" -> {
        String measure = "SAL_SERVICE_RATE".equals(code) ? "round(count(*) FILTER (WHERE CAST(d.shipped_at AS DATE) <= "
            + "coalesce(o.requested_date, o.order_date + 2)) * 100.0 / count(*), 2)"
            : "round(avg(extract(epoch FROM (d.shipped_at - o.created_at)) / 86400), 2)";
        return KpiSupport.points(jdbc, "SELECT CAST(d.customer_id AS VARCHAR) AS k, " + measure + " AS v" + SHIPPED
            + deliveryFilter(q) + " GROUP BY 1 ORDER BY 2", partnerLabel(), deliveryArgs(q));
      }
      case "SAL_OVERDUE" -> {
        if ("AGING".equals(dimension)) {
          return KpiSupport.points(jdbc, "SELECT " + AGING + " AS k, sum(" + OPEN + ") AS v FROM sales.invoice i "
              + "WHERE i.company_id = ? AND i.due_date < ? AND i.status IN ('POSTED', 'PARTIALLY_PAID') GROUP BY 1 "
              + "ORDER BY 1", null, q.to(), q.to(), q.to(), q.companyId(), q.to());
        }
        return KpiSupport.points(jdbc, "SELECT CAST(i.customer_id AS VARCHAR) AS k, sum(" + OPEN + ") AS v FROM "
            + "sales.invoice i WHERE i.company_id = ? AND i.due_date < ? AND i.status IN ('POSTED', 'PARTIALLY_PAID') "
            + "GROUP BY 1 ORDER BY 2 DESC", partnerLabel(), q.companyId(), q.to());
      }
      default -> {
        return List.of();
      }
    }
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    Function<String, String> customer = partnerLabel();
    Function<String, String> item = itemLabel();
    PageResponse<Map<String, Object>> p = switch (code) {
      // invoice lines and the credit notes that reduce them (the credit note opens its invoice)
      case "SAL_REVENUE", "SAL_MARGIN", "SAL_MARGIN_PCT" -> KpiSupport.page(jdbc, "SELECT x.*", "FROM (SELECT "
          + "i.number, i.invoice_date AS date, CAST(i.customer_id AS VARCHAR) AS customer, CAST(il.item_id AS VARCHAR) "
          + "AS item, il.qty_primary, il.net, round(il.net - " + COST + ", 2) AS margin, coalesce(o.channel, 'DIRECT') "
          + "AS channel, o.created_by AS salesperson, '/sales/invoices/' || i.id AS link" + LINES + filter(q)
          + " UNION ALL SELECT c.number, CAST(c.validated_at AS DATE), CAST(i.customer_id AS VARCHAR), CAST(il.item_id "
          + "AS VARCHAR), -cl.qty_primary, -cl.net, -cl.net, coalesce(o.channel, 'DIRECT'), o.created_by, "
          + "'/sales/invoices/' || i.id" + CREDITS + filter(q) + ") x", "x.date DESC, x.number", page, size,
          movesArgs(q));
      case "SAL_SERVICE_RATE", "SAL_LEAD_TIME" -> KpiSupport.page(jdbc, "SELECT d.number, o.number AS order_number, "
          + "CAST(d.customer_id AS VARCHAR) AS customer, o.order_date, o.requested_date, d.shipped_at, "
          + "CAST(d.shipped_at "
          + "AS DATE) <= coalesce(o.requested_date, o.order_date + 2) AS on_time, '/sales/orders/' || o.id AS link",
          SHIPPED + deliveryFilter(q), "d.shipped_at DESC", page, size, deliveryArgs(q));
      case "SAL_DSO", "SAL_OVERDUE" -> KpiSupport.page(jdbc, "SELECT i.number, i.invoice_date, i.due_date, "
          + "CAST(i.customer_id AS VARCHAR) AS customer, i.gross, " + OPEN + " AS open_amount, '/sales/invoices/' "
          + "|| i.id "
          + "AS link", "FROM sales.invoice i WHERE i.company_id = ? AND i.due_date < ? AND i.status IN ('POSTED', "
          + "'PARTIALLY_PAID')" + overdueFilter(q), "i.due_date", page, size, overdueArgs(q));
      default -> new PageResponse<>(List.of(), page, size, 0, 0);
    };
    p.content().forEach(r -> {
      if (r.get("customer") != null) {
        r.put("customer", customer.apply((String) r.get("customer")));
      }
      if (r.get("item") != null) {
        r.put("item", item.apply((String) r.get("item")));
      }
    });
    return p;
  }
}
