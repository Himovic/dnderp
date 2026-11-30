package dz.dnd.erp.purchasing.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Price history, supplier evaluation (computed + manual criteria) and purchasing alerts. */
@Service
@Transactional
public class InsightService {

  private final JdbcTemplate jdbc;
  private final PurchasingSupport support;
  private final AccessControl access;
  private final Parameters parameters;
  private final AuditTrail audit;
  private final Notifications notifications;

  InsightService(JdbcTemplate jdbc, PurchasingSupport support, AccessControl access, Parameters parameters,
      AuditTrail audit, Notifications notifications) {
    this.jdbc = jdbc;
    this.support = support;
    this.access = access;
    this.parameters = parameters;
    this.audit = audit;
    this.notifications = notifications;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> priceHistory(UUID companyId, UUID itemId, UUID supplierId) {
    access.require("purchasing:order:read");
    return jdbc.queryForList("SELECT price_date, supplier_id, unit_price, currency, source, reference FROM "
        + "purchasing.price_history WHERE company_id = ? AND item_id = ? AND (CAST(? AS UUID) IS NULL OR "
        + "supplier_id = ?) ORDER BY price_date DESC, source LIMIT 500", companyId, itemId, supplierId, supplierId);
  }

  /**
   * Evaluation over a period: on-time deliveries, complete deliveries, quality acceptance and invoices
   * matched without exception, combined with a manual score using parameterised weights.
   */
  public Map<String, Object> evaluate(UUID companyId, UUID supplierId, LocalDate from, LocalDate to,
      BigDecimal manualScore, String comment) {
    access.require("purchasing:evaluation:create");
    BigDecimal onTime = pct("""
        SELECT count(*) FILTER (WHERE o.expected_date IS NULL OR r.delivered_at::date <= o.expected_date) AS ok,
               count(*) AS total
        FROM purchasing.receipt r JOIN purchasing.purchase_order o ON o.id = r.po_id
        WHERE o.company_id = ? AND o.supplier_id = ? AND r.delivered_at::date BETWEEN ? AND ?
        """, companyId, supplierId, from, to);
    BigDecimal quantity = pct("""
        SELECT count(*) FILTER (WHERE l.received_primary >= l.qty_primary) AS ok, count(*) AS total
        FROM purchasing.po_line l JOIN purchasing.purchase_order o ON o.id = l.po_id
        WHERE o.company_id = ? AND o.supplier_id = ? AND o.order_date BETWEEN ? AND ? AND o.status <> 'CANCELLED'
        """, companyId, supplierId, from, to);
    BigDecimal quality = pct("""
        SELECT count(*) FILTER (WHERE l.quality_status = 'ACCEPTED') AS ok,
               count(*) FILTER (WHERE l.quality_status <> 'QUARANTINE') AS total
        FROM purchasing.receipt_line l JOIN purchasing.receipt r ON r.id = l.receipt_id
        JOIN purchasing.purchase_order o ON o.id = r.po_id
        WHERE o.company_id = ? AND o.supplier_id = ? AND r.delivered_at::date BETWEEN ? AND ?
        """, companyId, supplierId, from, to);
    BigDecimal invoices = pct("""
        SELECT count(*) FILTER (WHERE match_status = 'MATCHED') AS ok, count(*) AS total
        FROM purchasing.supplier_invoice
        WHERE company_id = ? AND supplier_id = ? AND kind = 'INVOICE' AND invoice_date BETWEEN ? AND ?
          AND status <> 'CANCELLED'
        """, companyId, supplierId, from, to);
    String[] weights = parameters.string("purchasing.evaluation.weights", companyId, "30,20,30,10,10").split(",");
    BigDecimal[] values = {onTime, quantity, quality, invoices, manualScore};
    BigDecimal sum = BigDecimal.ZERO;
    BigDecimal weightSum = BigDecimal.ZERO;
    for (int i = 0; i < values.length; i++) {
      if (values[i] != null) {
        BigDecimal w = new BigDecimal(weights[i].trim());
        sum = sum.add(values[i].multiply(w));
        weightSum = weightSum.add(w);
      }
    }
    BigDecimal score = weightSum.signum() == 0 ? BigDecimal.ZERO : sum.divide(weightSum, 2, RoundingMode.HALF_UP);
    String grade = grade(companyId, score);
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO purchasing.supplier_evaluation (id, company_id, supplier_id, period_from, period_to, "
        + "on_time_pct, quantity_pct, quality_pct, invoice_pct, manual_score, score, grade, comment, evaluated_by, "
        + "evaluated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, supplierId, from, to,
        onTime, quantity, quality, invoices, manualScore, score, grade, comment, support.me(), PurchasingSupport.now());
    audit.record("purchasing", "SupplierEvaluation", id.toString(), "EVALUATE", null, Map.of("supplier",
        supplierId.toString(), "score", score.toPlainString(), "grade", grade), comment, companyId);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("id", id);
    result.put("onTimePct", onTime);
    result.put("quantityPct", quantity);
    result.put("qualityPct", quality);
    result.put("invoicePct", invoices);
    result.put("manualScore", manualScore);
    result.put("score", score);
    result.put("grade", grade);
    return result;
  }

  private BigDecimal pct(String sql, Object... args) {
    Map<String, Object> r = jdbc.queryForList(sql, args).get(0);
    long ok = ((Number) r.get("ok")).longValue();
    long all = ((Number) r.get("total")).longValue();
    return all == 0 ? null : BigDecimal.valueOf(ok * 100).divide(BigDecimal.valueOf(all), 2, RoundingMode.HALF_UP);
  }

  private String grade(UUID companyId, BigDecimal score) {
    String[] bands = parameters.string("purchasing.evaluation.grades", companyId, "A:85,B:70,C:50,D:0").split(",");
    for (String band : bands) {
      String[] kv = band.split(":");
      if (score.compareTo(new BigDecimal(kv[1].trim())) >= 0) {
        return kv[0].trim();
      }
    }
    return "D";
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> evaluations(UUID supplierId) {
    access.require("purchasing:evaluation:read");
    return jdbc.queryForList("SELECT * FROM purchasing.supplier_evaluation WHERE supplier_id = ? ORDER BY period_to "
        + "DESC LIMIT 100", supplierId);
  }

  /** Purchasing alerts: expiring contracts, late orders, receipts in quarantine, invoices awaiting BAP. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> alerts(UUID companyId) {
    access.require("purchasing:order:read");
    return computeAlerts(companyId);
  }

  List<Map<String, Object>> computeAlerts(UUID companyId) {
    List<Map<String, Object>> out = new ArrayList<>();
    jdbc.query("SELECT number, title, valid_to FROM purchasing.contract WHERE company_id = ? AND status = 'ACTIVE' "
        + "AND valid_to <= current_date + alert_days ORDER BY valid_to", rs -> {
          out.add(alert("CONTRACT_EXPIRING", rs.getString(1), rs.getString(2), rs.getObject(3, LocalDate.class)));
        }, companyId);
    jdbc.query("SELECT number, expected_date FROM purchasing.purchase_order WHERE company_id = ? AND status IN "
        + "('ISSUED', 'PARTIALLY_RECEIVED') AND expected_date < current_date ORDER BY expected_date", rs -> {
          out.add(alert("ORDER_LATE", rs.getString(1), null, rs.getObject(2, LocalDate.class)));
        }, companyId);
    jdbc.query("SELECT r.number, r.delivered_at::date FROM purchasing.receipt_line l JOIN purchasing.receipt r ON "
        + "r.id = l.receipt_id WHERE r.company_id = ? AND l.quality_status = 'QUARANTINE'", rs -> {
          out.add(alert("RECEIPT_QUARANTINE", rs.getString(1), null, rs.getObject(2, LocalDate.class)));
        }, companyId);
    int days = parameters.integer("purchasing.alerts.invoice-due-days", companyId, 7);
    jdbc.query("SELECT number, due_date FROM purchasing.supplier_invoice WHERE company_id = ? AND status = 'RECORDED' "
        + "AND due_date <= current_date + ? ORDER BY due_date", rs -> {
          out.add(alert("INVOICE_DUE_NOT_APPROVED", rs.getString(1), null, rs.getObject(2, LocalDate.class)));
        }, companyId, days);
    return out;
  }

  private static Map<String, Object> alert(String type, String reference, String label, LocalDate date) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("type", type);
    m.put("reference", reference);
    m.put("label", label);
    m.put("date", date);
    return m;
  }

  /** Daily digest to the purchasing key users. */
  @Scheduled(cron = "${erp.purchasing.alerts-cron:0 30 6 * * *}")
  @SchedulerLock(name = "purchasing-alerts", lockAtMostFor = "PT30M")
  public void notifyAlerts() {
    for (UUID company : jdbc.queryForList("SELECT DISTINCT company_id FROM purchasing.purchase_order", UUID.class)) {
      List<Map<String, Object>> alerts = computeAlerts(company);
      if (!alerts.isEmpty()) {
        notifications.notifyRole("KEY_USER_PURCHASING", "PURCHASING", "Alertes achats : " + alerts.size(),
            alerts.stream().limit(20).map(a -> a.get("type") + " " + a.get("reference")).toList().toString(),
            "/purchasing/alerts");
      }
    }
  }
}
