package dz.dnd.erp.inventory.internal;

import dz.dnd.erp.finance.ClosingCheck;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.inventory.InventoryEvents;
import dz.dnd.erp.inventory.LotReleaseGuard;
import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lots: quality status (Q2R PCI 2/3 — logistics and production cannot release; release needs two distinct
 * QA validations; the person who isolated a lot does not decide its fate), scrap with a value threshold
 * (Q2R PCI 4), expiry alerts, traceability, and the stock = ledger closing control.
 */
@Service
@Transactional
public class LotService implements ClosingCheck {

  private final JdbcTemplate jdbc;
  private final StockLedger ledgerStock;
  private final Ledger ledger;
  private final LogisticsDirectory logistics;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final AuditTrail audit;
  private final DocumentStore documents;
  private final Notifications notifications;
  private final ApplicationEventPublisher events;
  private final List<LotReleaseGuard> guards;

  LotService(JdbcTemplate jdbc, StockLedger ledgerStock, Ledger ledger, LogisticsDirectory logistics,
      AccessControl access, SegregationOfDuties sod, ControlRules rules, Parameters parameters, AuditTrail audit,
      DocumentStore documents, Notifications notifications, ApplicationEventPublisher events,
      List<LotReleaseGuard> guards) {
    this.jdbc = jdbc;
    this.ledgerStock = ledgerStock;
    this.ledger = ledger;
    this.logistics = logistics;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.audit = audit;
    this.documents = documents;
    this.notifications = notifications;
    this.events = events;
    this.guards = List.copyOf(guards);
  }

  private void setStatus(Map<String, Object> lot, String status, String reason, boolean resetRelease) {
    jdbc.update("UPDATE inventory.lot SET status = ?, status_reason = ?, status_by = ?, release_first_by = CASE WHEN ? "
        + "THEN NULL ELSE release_first_by END, version = version + 1 WHERE id = ?", status, reason, ledgerStock.me(),
        resetRelease, lot.get("id"));
    ledgerStock.movement((UUID) lot.get("company_id"), "STATUS", (UUID) lot.get("item_id"), (UUID) lot.get("id"), null,
        null, BigDecimal.ZERO, null, BigDecimal.ZERO, "Lot", lot.get("id").toString(),
        lot.get("status") + " → " + status + (reason == null ? "" : " : " + reason), null);
    audit.record("inventory", "Lot", (String) lot.get("lot_number"), "STATUS", Map.of("status", lot.get("status")),
        Map.of("status", status), reason, (UUID) lot.get("company_id"));
    events.publishEvent(new InventoryEvents.LotStatusChanged((UUID) lot.get("company_id"), (UUID) lot.get("id"),
        (UUID) lot.get("item_id"), (String) lot.get("status"), status, reason));
  }

  /** Blocks a lot (SCE-015): it leaves every allocation and can no longer be reserved or issued. */
  public void block(UUID lotId, String reason) {
    access.require("inventory:lot:update");
    doBlock(lotId, reason);
  }

  /** Block without permission check, for the quality workflows that enforce their own duties. */
  void doBlock(UUID lotId, String reason) {
    requireReason(reason);
    Map<String, Object> lot = ledgerStock.lotRow(lotId);
    if ("BLOCKED".equals(lot.get("status")) || "NC".equals(lot.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_LOT_STATUS_INVALID", lot.get("lot_number"),
          lot.get("status"));
    }
    List<String> sources = jdbc.queryForList("SELECT DISTINCT source_type || '/' || source_id FROM "
        + "inventory.reservation WHERE lot_id = ? AND status = 'ACTIVE'", String.class, lotId);
    for (Map<String, Object> r : jdbc.queryForList("SELECT * FROM inventory.reservation WHERE lot_id = ? AND "
        + "status = 'ACTIVE' FOR UPDATE", lotId)) {
      BigDecimal open = ((BigDecimal) r.get("qty_primary")).subtract((BigDecimal) r.get("consumed_primary"));
      jdbc.update("UPDATE inventory.stock_balance SET reserved_primary = greatest(reserved_primary - ?, 0) WHERE "
          + "item_id = ? AND lot_id = ? AND location_id = ?", open, r.get("item_id"), lotId, r.get("location_id"));
      jdbc.update("UPDATE inventory.reservation SET status = 'CANCELLED' WHERE id = ?", r.get("id"));
    }
    setStatus(lot, "BLOCKED", reason, true);
    if (!sources.isEmpty()) {
      notifications.notifyRole("KEY_USER_WAREHOUSE", "INVENTORY", "Lot bloqué retiré des allocations : "
          + lot.get("lot_number"), String.join(", ", sources), "/inventory/lots/" + lotId);
    }
  }

  /**
   * Release to AVAILABLE: two validations by two distinct quality users, none of whom blocked the lot.
   * Returns the status after the call (still pending after the first validation).
   */
  public String release(UUID lotId, String comment) {
    access.require("inventory:lot:validate");
    Map<String, Object> lot = ledgerStock.lotRow(lotId);
    String status = (String) lot.get("status");
    if (!"QUARANTINE".equals(status) && !"BLOCKED".equals(status)) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_LOT_STATUS_INVALID", lot.get("lot_number"), status);
    }
    String me = ledgerStock.me();
    if ("BLOCKED".equals(status) && lot.get("status_by") != null) {
      sod.assertDistinct("Q2R_ISOLATION_DECISION", (String) lot.get("status_by"), me);
    }
    if (lot.get("release_first_by") == null) {
      jdbc.update("UPDATE inventory.lot SET release_first_by = ?, version = version + 1 WHERE id = ?", me, lotId);
      audit.record("inventory", "Lot", (String) lot.get("lot_number"), "RELEASE_1", null, Map.of("by", me), comment,
          (UUID) lot.get("company_id"));
      return status + "_RELEASE_PENDING";
    }
    sod.assertDistinct("Q2R_RELEASE_DOUBLE_VALIDATION", (String) lot.get("release_first_by"), me);
    for (LotReleaseGuard guard : guards) {
      guard.beforeRelease((UUID) lot.get("company_id"), lotId, (String) lot.get("lot_number"));
    }
    setStatus(lot, "AVAILABLE", comment, true);
    return "AVAILABLE";
  }

  /** Non-conformity: the lot is isolated (stock moved to the NC zone of its warehouse). */
  public void declareNonConforming(UUID lotId, String reason) {
    access.require("inventory:lot:validate");
    Map<String, Object> blocked = ledgerStock.lotRow(lotId);
    if (blocked.get("status_by") != null && "BLOCKED".equals(blocked.get("status"))) {
      sod.assertDistinct("Q2R_ISOLATION_DECISION", (String) blocked.get("status_by"), ledgerStock.me());
    }
    doDeclareNonConforming(lotId, reason);
  }

  /**
   * Isolation without permission check, for the quality non-conformity workflow: the NC is declared (and isolated)
   * by quality, its fate is decided later by another user in that workflow.
   */
  void doDeclareNonConforming(UUID lotId, String reason) {
    requireReason(reason);
    Map<String, Object> lot = ledgerStock.lotRow(lotId);
    for (Map<String, Object> b : jdbc.queryForList("SELECT * FROM inventory.stock_balance WHERE lot_id = ? AND "
        + "qty_primary > 0", lotId)) {
      UUID from = (UUID) b.get("location_id");
      logistics.location(from).flatMap(l -> logistics.locationsOfKind(l.warehouseId(), "NC_ISOLATION").stream()
          .findFirst()).filter(nc -> !nc.id().equals(from)).ifPresent(nc -> ledgerStock.relocate(
              (UUID) lot.get("company_id"), (UUID) lot.get("item_id"), lotId, from, nc.id(),
              (BigDecimal) b.get("qty_primary"), (BigDecimal) b.get("qty_secondary"), "Lot", lotId.toString()));
    }
    setStatus(ledgerStock.lotRow(lotId), "NC", reason, true);
  }

  /** Scrap (destruction): above the threshold of rule INV_SCRAP_THRESHOLD only the Direction can scrap. */
  public BigDecimal scrap(UUID lotId, UUID locationId, BigDecimal qtyPrimary, BigDecimal qtySecondary,
      String costCenter, String reason) {
    access.require("inventory:scrap:create");
    requireReason(reason);
    Map<String, Object> lot = ledgerStock.lotRow(lotId);
    UUID company = (UUID) lot.get("company_id");
    UUID item = (UUID) lot.get("item_id");
    BigDecimal estimate = ledgerStock.unitCost(company, item).multiply(qtySecondary != null
        && "SECONDARY".equals(jdbc.queryForList("SELECT basis FROM inventory.item_cost WHERE company_id = ? AND "
            + "item_id = ?", String.class, company, item).stream().findFirst().orElse("PRIMARY"))
        ? qtySecondary : qtyPrimary);
    if (!access.has("inventory:scrap:admin")) {
      rules.enforceMax("INV_SCRAP_THRESHOLD", company, estimate, lot.get("lot_number"), estimate.toPlainString());
    }
    return doScrap(lotId, locationId, qtyPrimary, qtySecondary, costCenter, reason);
  }

  /**
   * Destruction already approved by the quality non-conformity workflow (management control, then the Direction
   * above its threshold — Q2R PCI 4): no permission nor threshold check here.
   */
  BigDecimal doScrap(UUID lotId, UUID locationId, BigDecimal qtyPrimary, BigDecimal qtySecondary,
      String costCenter, String reason) {
    requireReason(reason);
    Map<String, Object> lot = ledgerStock.lotRow(lotId);
    UUID company = (UUID) lot.get("company_id");
    UUID item = (UUID) lot.get("item_id");
    ledgerStock.remove(item, lotId, locationId, qtyPrimary, qtySecondary, BigDecimal.ZERO);
    BigDecimal value = ledgerStock.valueOut(company, item, qtyPrimary, qtySecondary);
    ledgerStock.movement(company, "SCRAP", item, lotId, locationId, null, qtyPrimary, qtySecondary, value, "Lot",
        lotId.toString(), reason, null);
    if (value.signum() > 0) {
      ledger.post(new Ledger.PostingRequest(company, "INVENTORY_ADJUSTMENT", LocalDate.now(), (String) lot.get(
          "lot_number"), "Rebut " + lot.get("lot_number"), null, null, Map.of("loss", value),
          Map.of("stockAccount", ledgerStock.stockAccount(company, item)), StockLedger.cc(costCenter), "inventory",
          "Scrap", lotId + "/" + java.time.Instant.now().toEpochMilli()));
    }
    audit.record("inventory", "Lot", (String) lot.get("lot_number"), "SCRAP", null,
        Map.of("qty", qtyPrimary.toPlainString(), "value", value.toPlainString()), reason, company);
    return value;
  }

  /** After a quality disposition (use as is, rework, downgrade): NC lot back to quarantine, released normally. */
  void toQuarantine(UUID lotId, String reason) {
    requireReason(reason);
    Map<String, Object> lot = ledgerStock.lotRow(lotId);
    if (!"NC".equals(lot.get("status")) && !"BLOCKED".equals(lot.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_LOT_STATUS_INVALID", lot.get("lot_number"),
          lot.get("status"));
    }
    setStatus(lot, "QUARANTINE", reason, true);
  }

  private static void requireReason(String reason) {
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
  }

  // ------------------------------------------------------------------ queries

  /** Lots with stock whose expiry date falls within N days (SCE-016). */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> expiring(UUID companyId, Integer days) {
    access.require("inventory:lot:read");
    int horizon = days == null ? parameters.integer("inventory.expiry-alert-days", companyId, 7) : days;
    return ledgerStock.describe(expiringLots(companyId, horizon));
  }

  List<Map<String, Object>> expiringLots(UUID companyId, int days) {
    return jdbc.queryForList("""
        SELECT l.id, l.item_id, l.lot_number, l.expiry_date, l.status, sum(b.qty_primary) AS qty_primary,
               sum(b.qty_secondary) AS qty_secondary, l.expiry_date - current_date AS days_left
        FROM inventory.lot l JOIN inventory.stock_balance b ON b.lot_id = l.id
        WHERE l.company_id = ? AND l.expiry_date IS NOT NULL AND l.expiry_date <= current_date + ? AND b.qty_primary > 0
        GROUP BY l.id ORDER BY l.expiry_date
        """, companyId, days);
  }

  @Scheduled(cron = "${erp.inventory.expiry-cron:0 0 6 * * *}")
  @SchedulerLock(name = "inventory-expiry", lockAtMostFor = "PT30M")
  public void notifyExpiring() {
    for (UUID company : jdbc.queryForList("SELECT DISTINCT company_id FROM inventory.lot", UUID.class)) {
      List<Map<String, Object>> lots = expiringLots(company,
          parameters.integer("inventory.expiry-alert-days", company, 7));
      if (!lots.isEmpty()) {
        notifications.notifyRole("KEY_USER_INVENTORY", "INVENTORY", "Lots proches de la péremption : " + lots.size(),
            lots.stream().limit(20).map(l -> l.get("lot_number") + " (" + l.get("expiry_date") + ")").toList()
                .toString(), "/inventory/expiry");
      }
    }
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> lots(UUID companyId, UUID itemId, String status, String q, int page,
      int size) {
    access.require("inventory:lot:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    String st = status == null ? "" : status;
    String like = q == null ? "" : q;
    String where = " FROM inventory.lot l WHERE l.company_id = ? AND (CAST(? AS UUID) IS NULL OR l.item_id = ?) "
        + "AND (? = '' OR l.status = ?) AND (? = '' OR l.lot_number ILIKE '%' || ? || '%')";
    Object[] args = {companyId, itemId, itemId, st, st, like, like};
    long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, args);
    Object[] paged = java.util.Arrays.copyOf(args, args.length + 2);
    paged[args.length] = s;
    paged[args.length + 1] = (long) p * s;
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT l.*, (SELECT coalesce(sum(qty_primary), 0) FROM "
        + "inventory.stock_balance b WHERE b.lot_id = l.id) AS qty_primary, (SELECT coalesce(sum(qty_secondary), 0) "
        + "FROM inventory.stock_balance b WHERE b.lot_id = l.id) AS qty_secondary" + where
        + " ORDER BY l.expiry_date NULLS LAST, l.created_at DESC LIMIT ? OFFSET ?", paged);
    return new PageResponse<>(ledgerStock.describe(rows), p, s, total, (int) ((total + s - 1) / s));
  }

  /** Traceability of a lot (D03): origin, every movement with its source document, stock, documents. */
  @Transactional(readOnly = true)
  public Map<String, Object> trace(UUID lotId) {
    access.require("inventory:lot:read");
    Map<String, Object> out = new LinkedHashMap<>(ledgerStock.describe(List.of(ledgerStock.lotRow(lotId))).get(0));
    out.put("movements", ledgerStock.describe(jdbc.queryForList("SELECT number, movement_type, from_location, "
        + "to_location, qty_primary, "
        + "qty_secondary, value, source_type, source_id, reason, created_by, created_at FROM inventory.movement WHERE "
        + "lot_id = ? ORDER BY created_at", lotId)));
    out.put("stock", ledgerStock.describe(jdbc.queryForList("SELECT location_id, qty_primary, qty_secondary, "
        + "reserved_primary FROM "
        + "inventory.stock_balance WHERE lot_id = ? AND qty_primary > 0", lotId)));
    out.put("downstream", jdbc.queryForList("SELECT source_type, source_id, sum(qty_primary) AS qty_primary, "
        + "sum(qty_secondary) AS qty_secondary FROM inventory.movement WHERE lot_id = ? AND movement_type IN ('ISSUE', "
        + "'SCRAP', 'RETURN') GROUP BY source_type, source_id", lotId));
    out.put("documents", access.has("platform:dms:read") ? documents.list("Lot", lotId.toString()) : List.of());
    return out;
  }

  // ------------------------------------------------------------------ closing control

  /** Stock value per stock account equals the ledger balance of that account (tolerance parameter). */
  @Override
  @Transactional(readOnly = true)
  public Result check(UUID companyId, LocalDate from, LocalDate to) {
    BigDecimal tolerance = parameters.decimal("inventory.closing.tolerance", companyId, BigDecimal.ONE);
    StringBuilder details = new StringBuilder();
    boolean ok = true;
    for (Map<String, Object> r : jdbc.queryForList("SELECT stock_account, sum(value) AS value FROM inventory.item_cost "
        + "WHERE company_id = ? GROUP BY stock_account", companyId)) {
      String account = (String) r.get("stock_account");
      BigDecimal stock = (BigDecimal) r.get("value");
      BigDecimal books = ledger.balance(companyId, account, LocalDate.of(1900, 1, 1), to);
      if (stock.subtract(books).abs().compareTo(tolerance) > 0) {
        ok = false;
        details.append(account).append(" : stock ").append(stock.toPlainString()).append(" / comptabilité ")
            .append(books.toPlainString()).append("; ");
      }
    }
    return new Result("INV_STOCK_EQUALS_LEDGER", ok,
        parameters.bool("inventory.closing.stock-ledger-blocking", companyId, true),
        ok ? "Valeur du stock = comptes de stock" : details.toString());
  }
}
