package dz.dnd.erp.inventory.internal;

import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Expiry history (EXT-0174): every alert, expiry and automatic block of a lot is recorded once per expiry date, and an
 * expiry date is only corrected through a justified request validated by another quality user (SoD {@code
 * INV_EXPIRY_CHANGE}), never beyond the shelf life of the item from the production date.
 */
@Service
@Transactional
public class ExpiryService {

  private final JdbcTemplate jdbc;
  private final StockLedger stock;
  private final LotService lots;
  private final ItemCatalog items;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final Parameters parameters;
  private final AuditTrail audit;

  ExpiryService(JdbcTemplate jdbc, StockLedger stock, LotService lots, ItemCatalog items, AccessControl access,
      SegregationOfDuties sod, Parameters parameters, AuditTrail audit) {
    this.jdbc = jdbc;
    this.stock = stock;
    this.lots = lots;
    this.items = items;
    this.access = access;
    this.sod = sod;
    this.parameters = parameters;
    this.audit = audit;
  }

  // ------------------------------------------------------------------ corrections

  public Map<String, Object> requestChange(UUID lotId, LocalDate newExpiry, String reason) {
    access.require("inventory:lot:update");
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Map<String, Object> lot = stock.lotRow(lotId);
    LocalDate old = toDate(lot.get("expiry_date"));
    if (newExpiry == null || newExpiry.equals(old)) {
      throw new BusinessException("INV_EXPIRY_CHANGE_INVALID", lot.get("lot_number"));
    }
    checkShelfLife(lot, newExpiry);
    if (jdbc.queryForObject("SELECT count(*) FROM inventory.expiry_change WHERE lot_id = ? AND status = 'PENDING'",
        Long.class, lotId) > 0) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_EXPIRY_CHANGE_PENDING", lot.get("lot_number"));
    }
    UUID id = UUID.randomUUID();
    jdbc.update("""
        INSERT INTO inventory.expiry_change (id, company_id, lot_id, old_expiry, new_expiry, reason, status,
          requested_by, requested_at) VALUES (?, ?, ?, ?, ?, ?, 'PENDING', ?, now())""", id, lot.get("company_id"),
        lotId, old == null ? null : Date.valueOf(old), Date.valueOf(newExpiry), reason.trim(), stock.me());
    audit.record("inventory", "Lot", (String) lot.get("lot_number"), "EXPIRY_CHANGE_REQUEST",
        Map.of("expiry", String.valueOf(old)), Map.of("expiry", newExpiry.toString()), reason,
        (UUID) lot.get("company_id"));
    return change(id);
  }

  public Map<String, Object> approveChange(UUID changeId, String comment) {
    access.require("inventory:lot:validate");
    Map<String, Object> c = pending(changeId);
    sod.assertDistinct("INV_EXPIRY_CHANGE", (String) c.get("requested_by"), stock.me());
    UUID lotId = (UUID) c.get("lot_id");
    Map<String, Object> lot = stock.lotRow(lotId);
    LocalDate newExpiry = toDate(c.get("new_expiry"));
    checkShelfLife(lot, newExpiry);
    jdbc.update("UPDATE inventory.lot SET expiry_date = ?, version = version + 1 WHERE id = ?",
        Date.valueOf(newExpiry), lotId);
    String detail = c.get("old_expiry") + " → " + newExpiry + " : " + c.get("reason");
    stock.movement((UUID) lot.get("company_id"), "STATUS", (UUID) lot.get("item_id"), lotId, null, null,
        BigDecimal.ZERO, null, BigDecimal.ZERO, "ExpiryChange", changeId.toString(), "DLC " + detail, null);
    jdbc.update("""
        UPDATE inventory.expiry_change SET status = 'APPROVED', decided_by = ?, decided_at = now(),
          decision_comment = ?, version = version + 1 WHERE id = ?""", stock.me(), comment, changeId);
    event((UUID) lot.get("company_id"), lotId, "CHANGED", newExpiry, detail);
    audit.record("inventory", "Lot", (String) lot.get("lot_number"), "EXPIRY_CHANGE",
        Map.of("expiry", String.valueOf(c.get("old_expiry"))), Map.of("expiry", newExpiry.toString()),
        (String) c.get("reason"), (UUID) lot.get("company_id"));
    return change(changeId);
  }

  public Map<String, Object> rejectChange(UUID changeId, String comment) {
    access.require("inventory:lot:validate");
    if (comment == null || comment.isBlank()) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Map<String, Object> c = pending(changeId);
    jdbc.update("""
        UPDATE inventory.expiry_change SET status = 'REJECTED', decided_by = ?, decided_at = now(),
          decision_comment = ?, version = version + 1 WHERE id = ?""", stock.me(), comment, changeId);
    audit.record("inventory", "ExpiryChange", changeId.toString(), "REJECT", Map.of("status", "PENDING"),
        Map.of("status", "REJECTED"), comment, (UUID) c.get("company_id"));
    return change(changeId);
  }

  private void checkShelfLife(Map<String, Object> lot, LocalDate newExpiry) {
    LocalDate production = toDate(lot.get("production_date"));
    Integer life = items.requireUsable((UUID) lot.get("item_id")).shelfLifeDays();
    if (production != null && (newExpiry.isBefore(production)
        || life != null && newExpiry.isAfter(production.plusDays(life)))) {
      throw new BusinessException("INV_EXPIRY_BEYOND_SHELF_LIFE", lot.get("lot_number"), newExpiry, production,
          String.valueOf(life));
    }
  }

  private Map<String, Object> pending(UUID changeId) {
    Map<String, Object> c = jdbc.queryForList("SELECT * FROM inventory.expiry_change WHERE id = ? FOR UPDATE",
        changeId).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "ExpiryChange", changeId));
    if (!"PENDING".equals(c.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_EXPIRY_CHANGE_NOT_PENDING", c.get("status"));
    }
    return c;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> change(UUID changeId) {
    access.require("inventory:lot:read");
    return jdbc.queryForList("SELECT * FROM inventory.expiry_change WHERE id = ?", changeId).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "ExpiryChange", changeId));
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> changes(UUID lotId) {
    access.require("inventory:lot:read");
    return jdbc.queryForList("SELECT * FROM inventory.expiry_change WHERE lot_id = ? ORDER BY requested_at", lotId);
  }

  // ------------------------------------------------------------------ events

  /**
   * Records the alerts (expiry within {@code inventory.expiry-alert-days}) and the expiries of lots with stock; an
   * expired lot is blocked when {@code inventory.expiry.auto-block} is true. Returns the number of new events.
   */
  public int process(UUID companyId) {
    int created = 0;
    int days = parameters.integer("inventory.expiry-alert-days", companyId, 7);
    for (Map<String, Object> l : lots.expiringLots(companyId, days)) {
      LocalDate expiry = toDate(l.get("expiry_date"));
      boolean expired = expiry.isBefore(LocalDate.now());
      created += event(companyId, (UUID) l.get("id"), expired ? "EXPIRED" : "ALERT", expiry,
          (BigDecimal) l.get("qty_primary"), (BigDecimal) l.get("qty_secondary"),
          expired ? "Lot périmé" : "Péremption dans " + l.get("days_left") + " jour(s)");
      String status = (String) l.get("status");
      if (expired && parameters.bool("inventory.expiry.auto-block", companyId, true)
          && ("AVAILABLE".equals(status) || "QUARANTINE".equals(status))) {
        lots.doBlock((UUID) l.get("id"), "Lot périmé le " + expiry + " (blocage automatique)");
        created += event(companyId, (UUID) l.get("id"), "BLOCKED", expiry, (BigDecimal) l.get("qty_primary"),
            (BigDecimal) l.get("qty_secondary"), "Blocage automatique à péremption");
      }
    }
    return created;
  }

  /** Manual run of the expiry job for one company (quality). */
  public int processNow(UUID companyId) {
    access.require("inventory:lot:validate");
    return process(companyId);
  }

  @Scheduled(cron = "${erp.inventory.expiry-events-cron:0 15 6 * * *}")
  @SchedulerLock(name = "inventory-expiry-events", lockAtMostFor = "PT30M")
  public void processAll() {
    for (UUID company : jdbc.queryForList("SELECT DISTINCT company_id FROM inventory.lot", UUID.class)) {
      process(company);
    }
  }

  private int event(UUID companyId, UUID lotId, String type, LocalDate expiry, String detail) {
    return event(companyId, lotId, type, expiry, BigDecimal.ZERO, BigDecimal.ZERO, detail);
  }

  private int event(UUID companyId, UUID lotId, String type, LocalDate expiry, BigDecimal qty, BigDecimal qty2,
      String detail) {
    return jdbc.update("""
        INSERT INTO inventory.expiry_event (id, company_id, lot_id, event_type, expiry_date, qty_primary,
          qty_secondary, detail, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, now())
        ON CONFLICT (lot_id, event_type, expiry_date) WHERE event_type <> 'CHANGED' DO NOTHING""", UUID.randomUUID(),
        companyId, lotId, type, expiry == null ? null : Date.valueOf(expiry), qty == null ? BigDecimal.ZERO : qty,
        qty2 == null ? BigDecimal.ZERO : qty2, detail);
  }

  /** Expiry history of a company or of one lot, newest first. */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> history(UUID companyId, UUID lotId, String type, LocalDate from,
      LocalDate to, int page, int size) {
    access.require("inventory:lot:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    String where = """
         FROM inventory.expiry_event e JOIN inventory.lot l ON l.id = e.lot_id
        WHERE e.company_id = ? AND (CAST(? AS UUID) IS NULL OR e.lot_id = ?)
          AND (CAST(? AS VARCHAR) IS NULL OR e.event_type = ?)
          AND (CAST(? AS DATE) IS NULL OR CAST(e.occurred_at AS DATE) >= ?)
          AND (CAST(? AS DATE) IS NULL OR CAST(e.occurred_at AS DATE) <= ?)""";
    Object[] args = {companyId, lotId, lotId, type, type, from, from, to, to};
    long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, args);
    Object[] paged = Arrays.copyOf(args, args.length + 2);
    paged[args.length] = s;
    paged[args.length + 1] = (long) p * s;
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT e.*, l.lot_number, l.item_id, l.status AS lot_status"
        + where + " ORDER BY e.occurred_at DESC, e.id LIMIT ? OFFSET ?", paged);
    return new PageResponse<>(stock.describe(rows), p, s, total, (int) ((total + s - 1) / s));
  }

  /** Lot view of the expiry history: events and corrections. */
  @Transactional(readOnly = true)
  public Map<String, Object> lotHistory(UUID lotId) {
    access.require("inventory:lot:read");
    Map<String, Object> lot = stock.lotRow(lotId);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("lotNumber", lot.get("lot_number"));
    out.put("expiryDate", lot.get("expiry_date"));
    out.put("events", jdbc.queryForList("SELECT * FROM inventory.expiry_event WHERE lot_id = ? ORDER BY occurred_at",
        lotId));
    out.put("changes", changes(lotId));
    return out;
  }

  private static LocalDate toDate(Object v) {
    return v == null ? null : v instanceof Date d ? d.toLocalDate() : (LocalDate) v;
  }
}
