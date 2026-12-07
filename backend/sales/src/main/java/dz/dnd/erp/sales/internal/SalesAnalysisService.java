package dz.dnd.erp.sales.internal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sales analysis (EXT-0133..0135) and customer history (VEN-038).
 *
 * <p>An analysis aggregates the invoiced lines of a period (net of validated credit notes) by customer, item, channel,
 * salesperson or month: revenue, cost of goods (delivery cost), margin and margin rate, dual quantities, invoice count,
 * the same period of the previous year and a low-margin flag (threshold of the saved view or parameter
 * {@code sales.analysis.low-margin-pct}). Every run is reconciled with the ledger: the revenue posted (class 70) for
 * the analysed invoices and credit notes must equal the analysed revenue within {@code
 * sales.analysis.reconciliation-tolerance}; documents never posted are listed. A run is kept with its rows and
 * fingerprint (history) and frozen by another user only when reconciled (rule {@code SAL_ANALYSIS_RECONCILED}, SoD
 * {@code SAL_ANALYSIS_FREEZE}).
 */
@Service
@Transactional
public class SalesAnalysisService {

  /** A saved analysis definition. */
  public record ViewCommand(String code, String name, String dimension, Boolean comparePrevious,
      BigDecimal lowMarginPct) {
  }

  static final Set<String> DIMENSIONS = Set.of("CUSTOMER", "ITEM", "CHANNEL", "SALESPERSON", "MONTH");
  private static final BigDecimal HUNDRED = new BigDecimal("100");

  private final JdbcTemplate jdbc;
  private final SalesSupport support;
  private final Ledger ledger;
  private final AccessControl access;
  private final AuditTrail audit;
  private final ControlRules rules;
  private final Parameters parameters;
  private final SegregationOfDuties sod;
  private final dz.dnd.erp.masterdata.PartnerDirectory partners;
  private final dz.dnd.erp.masterdata.ItemCatalog items;
  private final dz.dnd.erp.platform.api.NumberingService numbering;
  private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();

  SalesAnalysisService(JdbcTemplate jdbc, SalesSupport support, Ledger ledger, AccessControl access, AuditTrail audit,
      ControlRules rules, Parameters parameters, SegregationOfDuties sod,
      dz.dnd.erp.masterdata.PartnerDirectory partners, dz.dnd.erp.masterdata.ItemCatalog items,
      dz.dnd.erp.platform.api.NumberingService numbering) {
    this.numbering = numbering;
    this.jdbc = jdbc;
    this.support = support;
    this.ledger = ledger;
    this.access = access;
    this.audit = audit;
    this.rules = rules;
    this.parameters = parameters;
    this.sod = sod;
    this.partners = partners;
    this.items = items;
  }

  // ---------------------------------------------------------------- saved views (creation and parameters)

  public Map<String, Object> saveView(UUID companyId, ViewCommand cmd) {
    access.require("sales:analysis:create");
    if (cmd.code() == null || cmd.code().isBlank() || cmd.name() == null || cmd.name().isBlank()
        || cmd.dimension() == null || !DIMENSIONS.contains(cmd.dimension())) {
      throw new BusinessException("SAL_ANALYSIS_INVALID", cmd.dimension());
    }
    if (cmd.lowMarginPct() != null && (cmd.lowMarginPct().signum() < 0 || cmd.lowMarginPct().compareTo(HUNDRED) > 0)) {
      throw new BusinessException("SAL_ANALYSIS_INVALID", cmd.lowMarginPct());
    }
    String me = support.me();
    List<Map<String, Object>> existing = jdbc.queryForList(
        "SELECT * FROM sales.analysis_view WHERE company_id = ? AND code = ?", companyId, cmd.code().trim());
    boolean compare = !Boolean.FALSE.equals(cmd.comparePrevious());
    UUID id;
    if (existing.isEmpty()) {
      id = UUID.randomUUID();
      jdbc.update("""
          INSERT INTO sales.analysis_view (id, company_id, code, name, dimension, compare_previous, low_margin_pct,
            created_by, created_at, updated_by, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, now(), ?, now())""", id,
          companyId, cmd.code().trim(), cmd.name().trim(), cmd.dimension(), compare, cmd.lowMarginPct(), me, me);
      audit.record("sales", "AnalysisView", id.toString(), "CREATE", null, viewState(id), null, companyId);
    } else {
      id = (UUID) existing.get(0).get("id");
      Map<String, Object> before = viewState(id);
      jdbc.update("""
          UPDATE sales.analysis_view SET name = ?, dimension = ?, compare_previous = ?, low_margin_pct = ?,
            updated_by = ?, updated_at = now(), version = version + 1 WHERE id = ?""", cmd.name().trim(),
          cmd.dimension(), compare, cmd.lowMarginPct(), me, id);
      audit.record("sales", "AnalysisView", id.toString(), "UPDATE", before, viewState(id), null, companyId);
    }
    return support.row("analysis_view", id, false);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> views(UUID companyId) {
    access.require("sales:analysis:read");
    return jdbc.queryForList("SELECT * FROM sales.analysis_view WHERE company_id = ? ORDER BY code", companyId);
  }

  // ---------------------------------------------------------------- run

  /** Runs an analysis (saved view or ad hoc dimension) on a period and keeps it in the history. */
  public Map<String, Object> run(UUID companyId, UUID viewId, String dimension, LocalDate from, LocalDate to) {
    access.require("sales:analysis:read");
    Map<String, Object> view = viewId == null ? null : support.row("analysis_view", viewId, false);
    String dim = view != null ? (String) view.get("dimension") : dimension;
    if (dim == null || !DIMENSIONS.contains(dim) || from == null || to == null || to.isBefore(from)) {
      throw new BusinessException("SAL_ANALYSIS_INVALID", dim);
    }
    boolean compare = view == null || Boolean.TRUE.equals(view.get("compare_previous"));
    BigDecimal threshold = view != null && view.get("low_margin_pct") != null ? (BigDecimal) view.get("low_margin_pct")
        : parameters.decimal("sales.analysis.low-margin-pct", companyId, new BigDecimal("8"));

    Map<String, String> labels = new HashMap<>();
    Map<String, Map<String, Object>> rows = aggregate(companyId, dim, from, to, labels);
    Map<String, Map<String, Object>> previous = compare
        ? aggregate(companyId, dim, from.minusYears(1), to.minusYears(1), labels) : Map.of();
    BigDecimal revenue = BigDecimal.ZERO;
    BigDecimal cost = BigDecimal.ZERO;
    List<Map<String, Object>> list = new ArrayList<>();
    for (Map<String, Object> r : rows.values()) {
      BigDecimal rev = (BigDecimal) r.get("revenue");
      BigDecimal c = (BigDecimal) r.get("cost");
      BigDecimal margin = rev.subtract(c);
      r.put("margin", margin);
      BigDecimal pct = rev.signum() == 0 ? BigDecimal.ZERO
          : margin.multiply(HUNDRED).divide(rev, 2, RoundingMode.HALF_UP);
      r.put("marginPct", pct);
      r.put("lowMargin", rev.signum() > 0 && pct.compareTo(threshold) < 0);
      if (compare) {
        Map<String, Object> p = previous.get((String) r.get("key"));
        BigDecimal prev = p == null ? BigDecimal.ZERO : (BigDecimal) p.get("revenue");
        r.put("previousRevenue", prev);
        r.put("growthPct", prev.signum() == 0 ? null
            : rev.subtract(prev).multiply(HUNDRED).divide(prev, 2, RoundingMode.HALF_UP));
      }
      revenue = revenue.add(rev);
      cost = cost.add(c);
      list.add(r);
    }
    list.sort(Comparator.comparing((Map<String, Object> r) -> (BigDecimal) r.get("revenue")).reversed());

    // reconciliation with the ledger (class 70) on the analysed documents
    Set<String> documents = new HashSet<>(jdbc.queryForList("""
        SELECT number FROM sales.invoice WHERE company_id = ? AND invoice_date BETWEEN ? AND ?""", String.class,
        companyId, from, to));
    documents.addAll(jdbc.queryForList("""
        SELECT number FROM sales.credit_note WHERE company_id = ? AND status = 'VALIDATED'
           AND CAST(validated_at AS DATE) BETWEEN ? AND ?""", String.class, companyId, from, to));
    BigDecimal posted = BigDecimal.ZERO;
    BigDecimal other = BigDecimal.ZERO;
    Set<String> seen = new HashSet<>();
    for (Ledger.AccountLine line : ledger.accountLines(companyId, "70", from, to)) {
      BigDecimal amount = line.credit().subtract(line.debit());
      if (line.reference() != null && documents.contains(line.reference())) {
        posted = posted.add(amount);
        seen.add(line.reference());
      } else {
        other = other.add(amount);
      }
    }
    Set<String> unposted = new TreeSet<>(documents);
    unposted.removeAll(seen);
    BigDecimal difference = revenue.subtract(posted);
    BigDecimal tolerance = parameters.decimal("sales.analysis.reconciliation-tolerance", companyId, BigDecimal.ONE);
    boolean reconciled = difference.abs().compareTo(tolerance) <= 0 && unposted.isEmpty();

    String rowsJson;
    try {
      rowsJson = json.writeValueAsString(list);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "SALES_ANALYSIS", LocalDate.now());
    jdbc.update("""
        INSERT INTO sales.analysis_run (id, company_id, number, view_id, dimension, date_from, date_to, revenue, cost,
          margin, posted_revenue, other_revenue, difference, reconciled, unposted, rows_count, rows_json, sha256,
          run_by, run_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())""", id, companyId,
        number, viewId, dim, Date.valueOf(from), Date.valueOf(to), revenue, cost, revenue.subtract(cost), posted, other,
        difference, reconciled, unposted.isEmpty() ? null : String.join(",", unposted), list.size(), rowsJson,
        sha256(rowsJson), support.me());
    audit.record("sales", "AnalysisRun", id.toString(), "RUN", null,
        Map.of("number", number, "dimension", dim, "from", from.toString(), "to", to.toString(),
            "revenue", revenue.toPlainString(), "reconciled", reconciled), null, companyId);
    Map<String, Object> result = summary(id);
    result.put("rows", list);
    return result;
  }

  /** Freezes a reconciled run (another user than the one who ran it). */
  public Map<String, Object> freeze(UUID runId) {
    access.require("sales:analysis:validate");
    Map<String, Object> run = support.row("analysis_run", runId, true);
    if (!"DRAFT".equals(run.get("status"))) {
      throw new BusinessException(org.springframework.http.HttpStatus.CONFLICT, "SAL_ANALYSIS_FROZEN",
          run.get("number"));
    }
    sod.assertDistinct("SAL_ANALYSIS_FREEZE", (String) run.get("run_by"), support.me());
    UUID company = (UUID) run.get("company_id");
    rules.enforce("SAL_ANALYSIS_RECONCILED", company, !Boolean.TRUE.equals(run.get("reconciled")),
        run.get("number"), run.get("difference"), run.get("unposted") == null ? "-" : run.get("unposted"));
    jdbc.update("""
        UPDATE sales.analysis_run SET status = 'FROZEN', frozen_by = ?, frozen_at = now(), version = version + 1
         WHERE id = ?""", support.me(), runId);
    audit.record("sales", "AnalysisRun", runId.toString(), "FREEZE", Map.of("status", "DRAFT"),
        Map.of("status", "FROZEN", "sha256", run.get("sha256")), null, company);
    return summary(runId);
  }

  /** Stored run with its rows; the fingerprint proves the rows were not changed since the run. */
  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID runId) {
    access.require("sales:analysis:read");
    Map<String, Object> result = summary(runId);
    String rowsJson = jdbc.queryForObject("SELECT rows_json FROM sales.analysis_run WHERE id = ?", String.class,
        runId);
    try {
      result.put("rows", json.readValue(rowsJson, List.class));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
    result.put("intact", sha256(rowsJson).equals(result.get("sha256")));
    result.put("history", audit.history("sales", "AnalysisRun", runId.toString()));
    return result;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> runs(UUID companyId, int page, int size) {
    access.require("sales:analysis:read");
    return support.page("""
        SELECT id, number, dimension, date_from AS "dateFrom", date_to AS "dateTo", revenue, cost, margin,
               posted_revenue AS "postedRevenue", difference, reconciled, status, run_by AS "runBy", run_at AS "runAt",
               frozen_by AS "frozenBy"
        """, "FROM sales.analysis_run WHERE company_id = ?", "ORDER BY run_at DESC, id",
        new Object[] {companyId}, page, size);
  }

  /** Invoice lines behind one row of an analysis. */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> drill(UUID companyId, String dimension, String key, LocalDate from,
      LocalDate to, int page, int size) {
    access.require("sales:analysis:read");
    if (dimension == null || !DIMENSIONS.contains(dimension) || key == null) {
      throw new BusinessException("SAL_ANALYSIS_INVALID", dimension);
    }
    return support.page("""
        SELECT i.number AS invoice, i.invoice_date AS "invoiceDate", i.customer_id AS "customerId", il.item_id AS
               "itemId", il.qty_primary AS "qtyPrimary", il.qty_secondary AS "qtySecondary", il.unit_price AS
               "unitPrice", il.discount_pct AS "discountPct", il.net""",
        LINES + " AND " + keyExpression(dimension) + " = ?", "ORDER BY i.invoice_date, i.number, il.id",
        new Object[] {companyId, from, to, key}, page, size);
  }

  // ---------------------------------------------------------------- customer history (VEN-038)

  @Transactional(readOnly = true)
  public Map<String, Object> customerHistory(UUID companyId, UUID customerId) {
    access.require("sales:order:read");
    List<Map<String, Object>> events = new ArrayList<>();
    events.addAll(jdbc.queryForList("""
        SELECT 'ORDER' AS kind, id, number, order_date AS date, status, total_gross AS amount, created_by AS actor
          FROM sales.sales_order WHERE company_id = ? AND customer_id = ?""", companyId, customerId));
    events.addAll(jdbc.queryForList("""
        SELECT 'DELIVERY' AS kind, id, number, CAST(shipped_at AS DATE) AS date, status, NULL AS amount,
               pod_recorded_by AS actor FROM sales.delivery WHERE company_id = ? AND customer_id = ?""", companyId,
        customerId));
    events.addAll(jdbc.queryForList("""
        SELECT 'INVOICE' AS kind, id, number, invoice_date AS date, status, gross AS amount, created_by AS actor
          FROM sales.invoice WHERE company_id = ? AND customer_id = ?""", companyId, customerId));
    events.addAll(jdbc.queryForList("""
        SELECT 'CREDIT_NOTE' AS kind, id, number, CAST(created_at AS DATE) AS date, status, gross AS amount,
               created_by AS actor FROM sales.credit_note WHERE company_id = ? AND customer_id = ?""", companyId,
        customerId));
    events.addAll(jdbc.queryForList("""
        SELECT 'RECEIPT' AS kind, id, number, receipt_date AS date, method AS status, amount, created_by AS actor
          FROM sales.customer_receipt WHERE company_id = ? AND customer_id = ?""", companyId, customerId));
    events.addAll(jdbc.queryForList("""
        SELECT 'DUNNING' AS kind, d.id, i.number, CAST(d.sent_at AS DATE) AS date, d.kind || ' ' || d.level AS status,
               i.gross - i.paid - i.credited AS amount, 'system' AS actor
          FROM sales.dunning d JOIN sales.invoice i ON i.id = d.invoice_id
         WHERE d.company_id = ? AND i.customer_id = ?""", companyId, customerId));
    events.sort(Comparator.comparing((Map<String, Object> e) -> String.valueOf(e.get("date"))).reversed()
        .thenComparing(e -> String.valueOf(e.get("number"))));
    Map<String, Object> totals = jdbc.queryForMap("""
        SELECT coalesce(sum(net), 0) AS invoiced, coalesce(sum(credited), 0) AS credited,
               coalesce(sum(paid), 0) AS paid,
               coalesce(sum(gross - paid - credited), 0) AS outstanding,
               coalesce(sum(CASE WHEN due_date < current_date THEN gross - paid - credited ELSE 0 END), 0) AS overdue,
               count(*) AS invoices, min(invoice_date) AS "firstInvoice", max(invoice_date) AS "lastInvoice"
          FROM sales.invoice WHERE company_id = ? AND customer_id = ?""", companyId, customerId);
    Map<String, Object> orders = jdbc.queryForMap("""
        SELECT count(*) AS orders, min(order_date) AS "firstOrder", max(order_date) AS "lastOrder",
               count(*) FILTER (WHERE status = 'CREDIT_BLOCKED') AS "creditBlocked"
          FROM sales.sales_order WHERE company_id = ? AND customer_id = ?""", companyId, customerId);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("customerId", customerId);
    result.put("customer", partners.find(customerId).map(p -> p.legalName()).orElse(null));
    Map<String, Object> all = new LinkedHashMap<>(totals);
    all.putAll(orders);
    result.put("totals", all);
    result.put("events", events);
    result.put("masterDataChanges", audit.history("masterdata", "Partner", customerId.toString()));
    return result;
  }

  // ---------------------------------------------------------------- aggregation

  private static final String LINES = """
       FROM sales.invoice_line il JOIN sales.invoice i ON i.id = il.invoice_id
       LEFT JOIN sales.sales_order o ON o.id = i.order_id
       LEFT JOIN sales.delivery_line dl ON dl.id = il.delivery_line_id
       LEFT JOIN sales.delivery d ON d.id = dl.delivery_id
       LEFT JOIN (SELECT delivery_id, sum(qty_primary) AS qty FROM sales.delivery_line GROUP BY delivery_id) dt
              ON dt.delivery_id = d.id
      WHERE i.company_id = ? AND i.invoice_date >= ? AND i.invoice_date <= ?""";

  private static String keyExpression(String dimension) {
    return switch (dimension) {
      case "CUSTOMER" -> "CAST(i.customer_id AS VARCHAR)";
      case "ITEM" -> "CAST(il.item_id AS VARCHAR)";
      case "CHANNEL" -> "o.channel";
      case "SALESPERSON" -> "o.created_by";
      default -> "to_char(i.invoice_date, 'YYYY-MM')";
    };
  }

  private Map<String, Map<String, Object>> aggregate(UUID companyId, String dimension, LocalDate from, LocalDate to,
      Map<String, String> labels) {
    String key = keyExpression(dimension);
    Map<String, Map<String, Object>> rows = new LinkedHashMap<>();
    for (Map<String, Object> r : jdbc.queryForList("SELECT " + key + " AS key," + """
         coalesce(sum(il.net), 0) AS revenue,
               coalesce(sum(coalesce(d.cost_value * dl.qty_primary / NULLIF(dt.qty, 0), 0)), 0) AS cost,
               coalesce(sum(il.qty_primary), 0) AS "qtyPrimary", coalesce(sum(il.qty_secondary), 0) AS "qtySecondary",
               count(DISTINCT i.id) AS invoices""" + LINES + " GROUP BY 1", companyId, from, to)) {
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("key", String.valueOf(r.get("key")));
      row.put("label", label(dimension, String.valueOf(r.get("key")), labels));
      row.put("revenue", ((BigDecimal) r.get("revenue")).setScale(2, RoundingMode.HALF_UP));
      row.put("cost", ((BigDecimal) r.get("cost")).setScale(2, RoundingMode.HALF_UP));
      row.put("qtyPrimary", r.get("qtyPrimary"));
      row.put("qtySecondary", r.get("qtySecondary"));
      row.put("invoices", ((Number) r.get("invoices")).longValue());
      row.put("creditNotes", BigDecimal.ZERO);
      rows.put(row.get("key").toString(), row);
    }
    // validated credit notes reduce the revenue of the row of their invoice line, in the period of their validation
    for (Map<String, Object> c : jdbc.queryForList("SELECT " + key + " AS key," + """
         coalesce(sum(cl.net), 0) AS net
          FROM sales.credit_note_line cl JOIN sales.credit_note cn ON cn.id = cl.credit_note_id
          JOIN sales.invoice_line il ON il.id = cl.invoice_line_id JOIN sales.invoice i ON i.id = il.invoice_id
          LEFT JOIN sales.sales_order o ON o.id = i.order_id
         WHERE cn.company_id = ? AND cn.status = 'VALIDATED' AND CAST(cn.validated_at AS DATE) BETWEEN ? AND ?
         GROUP BY 1""", companyId, from, to)) {
      String k = String.valueOf(c.get("key"));
      Map<String, Object> row = rows.computeIfAbsent(k, x -> {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("key", x);
        r.put("label", label(dimension, x, labels));
        r.put("revenue", BigDecimal.ZERO.setScale(2));
        r.put("cost", BigDecimal.ZERO.setScale(2));
        r.put("qtyPrimary", BigDecimal.ZERO);
        r.put("qtySecondary", BigDecimal.ZERO);
        r.put("invoices", 0L);
        r.put("creditNotes", BigDecimal.ZERO);
        return r;
      });
      BigDecimal net = (BigDecimal) c.get("net");
      row.put("creditNotes", net);
      row.put("revenue", ((BigDecimal) row.get("revenue")).subtract(net));
    }
    return rows;
  }

  private String label(String dimension, String key, Map<String, String> labels) {
    return switch (dimension) {
      case "CUSTOMER" -> labels.computeIfAbsent(key, k -> partners.find(UUID.fromString(k))
          .map(p -> p.legalName()).orElse(k));
      case "ITEM" -> labels.computeIfAbsent(key, k -> items.find(UUID.fromString(k))
          .map(i -> i.code() + " " + i.nameFr()).orElse(k));
      default -> key;
    };
  }

  private Map<String, Object> summary(UUID runId) {
    return new LinkedHashMap<>(jdbc.queryForMap("""
        SELECT id, number, view_id AS "viewId", dimension, date_from AS "dateFrom", date_to AS "dateTo", revenue, cost,
               margin, posted_revenue AS "postedRevenue", other_revenue AS "otherRevenue", difference, reconciled,
               unposted, rows_count AS "rowsCount", sha256, status, run_by AS "runBy", run_at AS "runAt",
               frozen_by AS "frozenBy", frozen_at AS "frozenAt"
          FROM sales.analysis_run WHERE id = ?""", runId));
  }

  private Map<String, Object> viewState(UUID id) {
    Map<String, Object> v = jdbc.queryForMap("SELECT code, name, dimension, compare_previous, low_margin_pct "
        + "FROM sales.analysis_view WHERE id = ?", id);
    Map<String, Object> s = new LinkedHashMap<>();
    v.forEach((k, val) -> s.put(k, String.valueOf(val)));
    return s;
  }

  private static String sha256(String text) {
    try {
      return HexFormat.of().formatHex(
          MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
