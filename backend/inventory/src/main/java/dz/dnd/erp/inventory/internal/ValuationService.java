package dz.dnd.erp.inventory.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.NumberingService;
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
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stock valuation (EXT-0169..0171). The method is the weighted average cost (CUMP) of each item, on its weight for
 * catch-weight items, with a stock account per item (default: parameter {@code inventory.default-stock-account}).
 * A manual revaluation is justified, validated by another user (SoD {@code INV_REVALUATION}), above the variance
 * threshold of rule {@code INV_REVALUATION_VARIANCE} by the Direction, and posted (INVENTORY_ADJUSTMENT scheme).
 * A valuation at a date is kept with its lines and fingerprint, reconciled with the
 * stock accounts and validated by another user only when reconciled (rule {@code INV_VALUATION_RECONCILED}). Every
 * change of an average cost is kept in {@code cost_history}.
 */
@Service
@Transactional
public class ValuationService {

  /** Revaluation request. */
  public record RevaluationCommand(UUID itemId, BigDecimal newUnitCost, String reason, String costCenter) {
  }

  private static final BigDecimal HUNDRED = new BigDecimal("100");

  private final JdbcTemplate jdbc;
  private final StockLedger stock;
  private final Ledger ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;

  ValuationService(JdbcTemplate jdbc, StockLedger stock, Ledger ledger, AccessControl access, SegregationOfDuties sod,
      ControlRules rules, Parameters parameters, NumberingService numbering, AuditTrail audit) {
    this.jdbc = jdbc;
    this.stock = stock;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
  }

  // ------------------------------------------------------------------ revaluation

  public Map<String, Object> requestRevaluation(UUID companyId, RevaluationCommand cmd) {
    access.require("inventory:valuation:create");
    if (cmd.reason() == null || cmd.reason().trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    if (cmd.newUnitCost() == null || cmd.newUnitCost().signum() < 0) {
      throw new BusinessException("INV_REVALUATION_INVALID", String.valueOf(cmd.newUnitCost()));
    }
    Map<String, Object> cost = jdbc.queryForList("SELECT * FROM inventory.item_cost WHERE company_id = ? AND "
        + "item_id = ?", companyId, cmd.itemId()).stream().findFirst().orElse(null);
    if (cost == null || ((BigDecimal) cost.get("quantity")).signum() <= 0) {
      throw new BusinessException("INV_REVALUATION_NO_STOCK", cmd.itemId());
    }
    if (jdbc.queryForObject("SELECT count(*) FROM inventory.revaluation WHERE company_id = ? AND item_id = ? AND "
        + "status = 'PENDING'", Long.class, companyId, cmd.itemId()) > 0) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_REVALUATION_PENDING", cmd.itemId());
    }
    BigDecimal qty = (BigDecimal) cost.get("quantity");
    BigDecimal value = (BigDecimal) cost.get("value");
    BigDecimal oldUnit = value.divide(qty, 4, RoundingMode.HALF_UP);
    BigDecimal newUnit = cmd.newUnitCost().setScale(4, RoundingMode.HALF_UP);
    BigDecimal delta = newUnit.multiply(qty).setScale(2, RoundingMode.HALF_UP).subtract(value);
    if (delta.signum() == 0) {
      throw new BusinessException("INV_REVALUATION_INVALID", newUnit.toPlainString());
    }
    BigDecimal variance = oldUnit.signum() == 0 ? null
        : newUnit.subtract(oldUnit).multiply(HUNDRED).divide(oldUnit, 2, RoundingMode.HALF_UP);
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "STOCK_REVALUATION", LocalDate.now());
    jdbc.update("""
        INSERT INTO inventory.revaluation (id, company_id, number, item_id, basis, quantity, old_unit_cost,
          new_unit_cost, delta_value, variance_pct, reason, cost_center, status, requested_by, requested_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, now())""", id, companyId, number, cmd.itemId(),
        cost.get("basis"), qty, oldUnit, newUnit, delta, variance, cmd.reason().trim(), cmd.costCenter(), stock.me());
    audit.record("inventory", "Revaluation", number, "REQUEST", Map.of("unitCost", oldUnit.toPlainString()),
        Map.of("unitCost", newUnit.toPlainString(), "delta", delta.toPlainString()), cmd.reason(), companyId);
    return revaluation(id);
  }

  public Map<String, Object> approveRevaluation(UUID id, String comment) {
    boolean direction = access.has("inventory:valuation:admin");
    if (!direction) {
      access.require("inventory:valuation:validate");
    }
    Map<String, Object> r = pendingRevaluation(id);
    UUID company = (UUID) r.get("company_id");
    UUID item = (UUID) r.get("item_id");
    sod.assertDistinct("INV_REVALUATION", (String) r.get("requested_by"), stock.me());
    BigDecimal variance = r.get("variance_pct") == null ? HUNDRED : ((BigDecimal) r.get("variance_pct")).abs();
    if (!direction) {
      rules.enforceMax("INV_REVALUATION_VARIANCE", company, variance, r.get("number"), variance.toPlainString());
    }
    // the stock moved since the request: the delta is recomputed on the current quantity at the approved unit cost
    Map<String, Object> cost = jdbc.queryForMap("SELECT * FROM inventory.item_cost WHERE company_id = ? AND "
        + "item_id = ? FOR UPDATE", company, item);
    BigDecimal qty = (BigDecimal) cost.get("quantity");
    BigDecimal delta = ((BigDecimal) r.get("new_unit_cost")).multiply(qty).setScale(2, RoundingMode.HALF_UP)
        .subtract((BigDecimal) cost.get("value"));
    String number = (String) r.get("number");
    stock.revalue(company, item, delta);
    stock.movement(company, "REVALUATION", item, null, null, null, BigDecimal.ZERO, null, delta, "Revaluation",
        id.toString(), (String) r.get("reason"), null);
    String entry = null;
    if (delta.signum() != 0) {
      Map<String, BigDecimal> amounts = delta.signum() > 0 ? Map.of("gain", delta) : Map.of("loss", delta.negate());
      entry = ledger.post(new Ledger.PostingRequest(company, "INVENTORY_ADJUSTMENT", LocalDate.now(), number,
          "Réévaluation " + number, null, null, amounts, Map.of("stockAccount", (String) cost.get("stock_account")),
          StockLedger.cc((String) r.get("cost_center")), "inventory", "Revaluation", id.toString())).number();
    }
    jdbc.update("""
        UPDATE inventory.revaluation SET status = 'APPROVED', decided_by = ?, decided_at = now(), decision_comment = ?,
          delta_value = ?, quantity = ?, entry_number = ?, version = version + 1 WHERE id = ?""", stock.me(), comment,
        delta, qty, entry, id);
    audit.record("inventory", "Revaluation", number, "APPROVE", Map.of("status", "PENDING"),
        Map.of("status", "APPROVED", "delta", delta.toPlainString(), "entry", String.valueOf(entry)), comment, company);
    return revaluation(id);
  }

  public Map<String, Object> rejectRevaluation(UUID id, String comment) {
    access.require("inventory:valuation:validate");
    if (comment == null || comment.isBlank()) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Map<String, Object> r = pendingRevaluation(id);
    jdbc.update("""
        UPDATE inventory.revaluation SET status = 'REJECTED', decided_by = ?, decided_at = now(), decision_comment = ?,
          version = version + 1 WHERE id = ?""", stock.me(), comment, id);
    audit.record("inventory", "Revaluation", (String) r.get("number"), "REJECT", Map.of("status", "PENDING"),
        Map.of("status", "REJECTED"), comment, (UUID) r.get("company_id"));
    return revaluation(id);
  }

  private Map<String, Object> pendingRevaluation(UUID id) {
    Map<String, Object> r = jdbc.queryForList("SELECT * FROM inventory.revaluation WHERE id = ? FOR UPDATE", id)
        .stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Revaluation", id));
    if (!"PENDING".equals(r.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_REVALUATION_NOT_PENDING", r.get("number"));
    }
    return r;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> revaluation(UUID id) {
    access.require("inventory:valuation:read");
    return stock.describe(List.of(jdbc.queryForList("SELECT * FROM inventory.revaluation WHERE id = ?", id).stream()
        .findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Revaluation", id))))
        .get(0);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> revaluations(UUID companyId, String status, int page, int size) {
    access.require("inventory:valuation:read");
    return page("SELECT *", " FROM inventory.revaluation WHERE company_id = ? AND (CAST(? AS VARCHAR) IS NULL OR "
        + "status = ?)", "ORDER BY requested_at DESC, id", new Object[] {companyId, status, status}, page, size);
  }

  // ------------------------------------------------------------------ valuation at a date

  /** Values the stock now (average cost × quantity of every item) and reconciles it with the stock accounts. */
  public Map<String, Object> run(UUID companyId) {
    access.require("inventory:valuation:create");
    LocalDate asOf = LocalDate.now();
    List<Map<String, Object>> lines = jdbc.queryForList("""
        SELECT c.item_id, c.basis, c.stock_account, c.quantity, c.value,
               CASE WHEN c.quantity > 0 THEN round(c.value / c.quantity, 4) ELSE 0 END AS unit_cost,
               coalesce(b.qp, 0) AS qty_primary, coalesce(b.qs, 0) AS qty_secondary
          FROM inventory.item_cost c
          LEFT JOIN (SELECT item_id, sum(qty_primary) AS qp, sum(qty_secondary) AS qs FROM inventory.stock_balance
                      WHERE company_id = ? GROUP BY item_id) b ON b.item_id = c.item_id
         WHERE c.company_id = ? AND (c.quantity <> 0 OR c.value <> 0)
         ORDER BY c.stock_account, c.item_id""", companyId, companyId);
    Map<String, BigDecimal> byAccount = new TreeMap<>();
    BigDecimal total = BigDecimal.ZERO;
    StringBuilder fingerprint = new StringBuilder();
    for (Map<String, Object> l : lines) {
      byAccount.merge((String) l.get("stock_account"), (BigDecimal) l.get("value"), BigDecimal::add);
      total = total.add((BigDecimal) l.get("value"));
      fingerprint.append(l.get("item_id")).append(';').append(l.get("quantity")).append(';').append(l.get("value"))
          .append('\n');
    }
    BigDecimal tolerance = parameters.decimal("inventory.closing.tolerance", companyId, BigDecimal.ONE);
    BigDecimal books = BigDecimal.ZERO;
    boolean reconciled = true;
    StringBuilder accounts = new StringBuilder();
    for (Map.Entry<String, BigDecimal> e : byAccount.entrySet()) {
      BigDecimal b = ledger.balance(companyId, e.getKey(), LocalDate.of(1900, 1, 1), asOf);
      books = books.add(b);
      boolean ok = e.getValue().subtract(b).abs().compareTo(tolerance) <= 0;
      reconciled &= ok;
      accounts.append(e.getKey()).append(": ").append(e.getValue().toPlainString()).append(" / ")
          .append(b.toPlainString()).append(ok ? "" : " ≠").append("; ");
    }
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "STOCK_VALUATION", asOf);
    jdbc.update("""
        INSERT INTO inventory.valuation_run (id, company_id, number, as_of, stock_value, ledger_value, difference,
          reconciled, accounts, lines_count, sha256, run_by, run_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())
        """, id, companyId, number, Date.valueOf(asOf), total, books, total.subtract(books), reconciled,
        accounts.toString(), lines.size(), sha256(fingerprint.toString()), stock.me());
    for (Map<String, Object> l : lines) {
      jdbc.update("""
          INSERT INTO inventory.valuation_line (run_id, item_id, basis, stock_account, quantity, qty_primary,
            qty_secondary, value, unit_cost) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""", id, l.get("item_id"),
          l.get("basis"), l.get("stock_account"), l.get("quantity"), l.get("qty_primary"), l.get("qty_secondary"),
          l.get("value"), l.get("unit_cost"));
    }
    audit.record("inventory", "Valuation", number, "RUN", null, Map.of("value", total.toPlainString(),
        "ledger", books.toPlainString(), "reconciled", reconciled), null, companyId);
    return valuation(id);
  }

  public Map<String, Object> validate(UUID runId) {
    access.require("inventory:valuation:validate");
    Map<String, Object> run = jdbc.queryForList("SELECT * FROM inventory.valuation_run WHERE id = ? FOR UPDATE",
        runId).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Valuation", runId));
    if (!"DRAFT".equals(run.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_VALUATION_VALIDATED", run.get("number"));
    }
    sod.assertDistinct("INV_VALUATION_VALIDATION", (String) run.get("run_by"), stock.me());
    UUID company = (UUID) run.get("company_id");
    rules.enforce("INV_VALUATION_RECONCILED", company, !Boolean.TRUE.equals(run.get("reconciled")),
        run.get("number"), run.get("accounts"));
    jdbc.update("UPDATE inventory.valuation_run SET status = 'VALIDATED', validated_by = ?, validated_at = now(), "
        + "version = version + 1 WHERE id = ?", stock.me(), runId);
    audit.record("inventory", "Valuation", (String) run.get("number"), "VALIDATE", Map.of("status", "DRAFT"),
        Map.of("status", "VALIDATED", "sha256", run.get("sha256")), null, company);
    return valuation(runId);
  }

  /** A valuation with its integrity check (lines still match the fingerprint) and its audit trail. */
  @Transactional(readOnly = true)
  public Map<String, Object> valuation(UUID runId) {
    access.require("inventory:valuation:read");
    Map<String, Object> run = new LinkedHashMap<>(jdbc.queryForList("SELECT * FROM inventory.valuation_run WHERE "
        + "id = ?", runId).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Valuation", runId)));
    StringBuilder fingerprint = new StringBuilder();
    jdbc.query("SELECT item_id, quantity, value FROM inventory.valuation_line WHERE run_id = ? ORDER BY "
        + "stock_account, item_id", rs -> {
          fingerprint.append(rs.getObject("item_id")).append(';').append(rs.getBigDecimal("quantity")).append(';')
              .append(rs.getBigDecimal("value")).append('\n');
        }, runId);
    run.put("intact", sha256(fingerprint.toString()).equals(run.get("sha256")));
    run.put("history", audit.history("inventory", "Valuation", (String) run.get("number")));
    return run;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> valuations(UUID companyId, int page, int size) {
    access.require("inventory:valuation:read");
    return page("SELECT id, number, as_of, stock_value, ledger_value, difference, reconciled, status, run_by, run_at, "
        + "validated_by, validated_at", " FROM inventory.valuation_run WHERE company_id = ?",
        "ORDER BY run_at DESC, id", new Object[] {companyId}, page, size);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> valuationLines(UUID runId, int page, int size) {
    access.require("inventory:valuation:read");
    return page("SELECT *", " FROM inventory.valuation_line WHERE run_id = ?", "ORDER BY stock_account, item_id",
        new Object[] {runId}, page, size);
  }

  /** History of the average cost of an item (EXT-0171). */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> costHistory(UUID companyId, UUID itemId, int page, int size) {
    access.require("inventory:valuation:read");
    return page("SELECT *", " FROM inventory.cost_history WHERE company_id = ? AND item_id = ?",
        "ORDER BY created_at DESC, id", new Object[] {companyId, itemId}, page, size);
  }

  private PageResponse<Map<String, Object>> page(String select, String from, String order, Object[] args, int page,
      int size) {
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*)" + from, Long.class, args);
    Object[] paged = Arrays.copyOf(args, args.length + 2);
    paged[args.length] = s;
    paged[args.length + 1] = (long) p * s;
    List<Map<String, Object>> rows = jdbc.queryForList(select + from + " " + order + " LIMIT ? OFFSET ?", paged);
    return new PageResponse<>(stock.describe(rows), p, s, total, (int) ((total + s - 1) / s));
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
