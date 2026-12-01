package dz.dnd.erp.warehouse.internal;

import dz.dnd.erp.inventory.InventoryEvents;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Putaway: goods arriving on a receiving location get a putaway task with a suggested location (putaway rules
 * by storage condition / item type, empty locations first); the operator confirms by scanning the location
 * actually used (temperature class checked, rule WMS_TEMPERATURE_CLASS). Confirmations are idempotent on the
 * client reference (offline mobile terminals).
 */
@Service
@Transactional
public class TaskService {

  public record PutawayRule(UUID warehouseId, String zoneCode, String storageCondition, String itemType,
      Integer priority) {
  }

  private final JdbcTemplate jdbc;
  private final WmsSupport support;
  private final StockService stock;
  private final ItemCatalog items;
  private final LogisticsDirectory logistics;
  private final AccessControl access;
  private final ControlRules rules;
  private final NumberingService numbering;
  private final AuditTrail audit;

  TaskService(JdbcTemplate jdbc, WmsSupport support, StockService stock, ItemCatalog items,
      LogisticsDirectory logistics, AccessControl access, ControlRules rules, NumberingService numbering,
      AuditTrail audit) {
    this.jdbc = jdbc;
    this.support = support;
    this.stock = stock;
    this.items = items;
    this.logistics = logistics;
    this.access = access;
    this.rules = rules;
    this.numbering = numbering;
    this.audit = audit;
  }

  // ------------------------------------------------------------------ putaway rules

  public UUID addRule(UUID companyId, PutawayRule r) {
    access.require("warehouse:putaway:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO warehouse.putaway_rule (id, company_id, priority, storage_condition, item_type, "
        + "warehouse_id, zone_code, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId,
        r.priority() == null ? 100 : r.priority(), blank(r.storageCondition()), blank(r.itemType()), r.warehouseId(),
        r.zoneCode(), support.me(), Timestamp.from(Instant.now()));
    audit.record("warehouse", "PutawayRule", id.toString(), "CREATE", null, Map.of("zone", r.zoneCode()), null,
        companyId);
    return id;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> rules(UUID companyId) {
    access.require("warehouse:putaway:read");
    return jdbc.queryForList("SELECT * FROM warehouse.putaway_rule WHERE company_id = ? AND active ORDER BY priority",
        companyId);
  }

  public void deleteRule(UUID id) {
    access.require("warehouse:putaway:delete");
    jdbc.update("UPDATE warehouse.putaway_rule SET active = FALSE WHERE id = ?", id);
  }

  private static String blank(String s) {
    return s == null || s.isBlank() ? null : s;
  }

  /** Suggested storage location for an item arriving at a location of a warehouse. */
  Optional<LogisticsDirectory.LocationView> suggest(UUID companyId, ItemCatalog.ItemView item, UUID warehouseId) {
    List<LogisticsDirectory.LocationView> all = logistics.locationsOfWarehouse(warehouseId).stream()
        .filter(l -> l.active() && !l.blocked()).toList();
    for (Map<String, Object> r : jdbc.queryForList("SELECT * FROM warehouse.putaway_rule WHERE company_id = ? AND "
        + "warehouse_id = ? AND active AND (storage_condition IS NULL OR storage_condition = ?) AND (item_type IS NULL "
        + "OR item_type = ?) ORDER BY priority", companyId, warehouseId, item.storageCondition(), item.type())) {
      Optional<LogisticsDirectory.LocationView> hit = firstFree(all.stream()
          .filter(l -> r.get("zone_code").equals(l.zoneCode())).toList());
      if (hit.isPresent()) {
        return hit;
      }
    }
    return firstFree(all.stream().filter(l -> "STORAGE".equals(l.zoneKind())
        && WmsSupport.compatible(item.storageCondition(), l.temperatureClass())).toList());
  }

  private Optional<LogisticsDirectory.LocationView> firstFree(List<LogisticsDirectory.LocationView> candidates) {
    List<LogisticsDirectory.LocationView> sorted = candidates.stream()
        .sorted(java.util.Comparator.comparing(LogisticsDirectory.LocationView::code)).toList();
    return sorted.stream().filter(l -> stock.stockAt(l.id()).isEmpty() && !hasOpenPutaway(l.id())).findFirst()
        .or(() -> sorted.stream().findFirst());
  }

  private boolean hasOpenPutaway(UUID locationId) {
    return !jdbc.queryForList("SELECT 1 FROM warehouse.task WHERE to_location = ? AND status = 'OPEN' AND kind = "
        + "'PUTAWAY' LIMIT 1", Integer.class, locationId).isEmpty();
  }

  // ------------------------------------------------------------------ tasks

  @EventListener
  void on(InventoryEvents.PutawayRequired e) {
    Optional<StockService.LotView> lot = stock.lot(e.lotId());
    Optional<LogisticsDirectory.LocationView> at = logistics.location(e.locationId());
    if (lot.isEmpty() || !"AVAILABLE".equals(lot.get().status()) || at.isEmpty()
        || "STORAGE".equals(at.get().zoneKind())) {
      return;
    }
    ItemCatalog.ItemView item = items.requireUsable(e.itemId());
    UUID to = suggest(e.companyId(), item, at.get().warehouseId()).map(LogisticsDirectory.LocationView::id)
        .orElse(null);
    createTask(e.companyId(), "PUTAWAY", e.itemId(), e.lotId(), e.locationId(), to, e.qtyPrimary(), e.qtySecondary(),
        null, e.sourceType(), e.sourceId());
  }

  UUID createTask(UUID companyId, String kind, UUID itemId, UUID lotId, UUID from, UUID to, BigDecimal qtyPrimary,
      BigDecimal qtySecondary, UUID pickLineId, String sourceType, String sourceId) {
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO warehouse.task (id, company_id, number, kind, item_id, lot_id, from_location, "
        + "to_location, qty_primary, qty_secondary, pick_line_id, source_type, source_id, created_at) VALUES "
        + "(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, numbering.next(companyId, "WMS_TASK",
            LocalDate.now()), kind, itemId, lotId, from, to, qtyPrimary, qtySecondary, pickLineId, sourceType, sourceId,
        Timestamp.from(Instant.now()));
    return id;
  }

  /** Confirms a putaway (or move) task by scanning the location where the goods were placed. */
  public Map<String, Object> confirm(UUID taskId, String scannedLocation, BigDecimal qtyPrimary,
      BigDecimal qtySecondary, String clientRef) {
    access.require("warehouse:task:update");
    if (clientRef != null) {
      Optional<UUID> done = jdbc.queryForList("SELECT id FROM warehouse.task WHERE client_ref = ?", UUID.class,
          clientRef).stream().findFirst();
      if (done.isPresent()) {
        return get(done.get());
      }
    }
    Map<String, Object> t = support.row("task", taskId, true);
    if (!"OPEN".equals(t.get("status")) || "PICK".equals(t.get("kind"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "WMS_TASK_NOT_OPEN", t.get("number"));
    }
    UUID company = (UUID) t.get("company_id");
    LogisticsDirectory.LocationView to = logistics.locationByCode(company, scannedLocation == null ? ""
        : scannedLocation.trim()).filter(l -> !l.blocked())
        .orElseThrow(() -> new BusinessException("WMS_LOCATION_UNKNOWN", scannedLocation));
    ItemCatalog.ItemView item = items.requireUsable((UUID) t.get("item_id"));
    rules.enforce("WMS_TEMPERATURE_CLASS", company, !WmsSupport.compatible(item.storageCondition(),
        to.temperatureClass()), item.code(), to.code());
    BigDecimal p = qtyPrimary == null ? (BigDecimal) t.get("qty_primary") : qtyPrimary;
    BigDecimal s = qtySecondary == null ? (BigDecimal) t.get("qty_secondary") : qtySecondary;
    if (p.compareTo((BigDecimal) t.get("qty_primary")) > 0) {
      throw new BusinessException("WMS_QTY_EXCEEDED", p.toPlainString(), t.get("qty_primary"));
    }
    stock.relocate(company, item.id(), (UUID) t.get("lot_id"), (UUID) t.get("from_location"), to.id(), p, s, "Task",
        taskId.toString());
    jdbc.update("UPDATE warehouse.task SET status = 'DONE', done_location = ?, done_by = ?, done_at = ?, "
        + "client_ref = ?, version = version + 1 WHERE id = ?", to.id(), support.me(), Timestamp.from(Instant.now()),
        clientRef, taskId);
    audit.record("warehouse", "Task", (String) t.get("number"), "CONFIRM", Map.of("status", "OPEN"),
        Map.of("status", "DONE", "location", to.code()), null, company);
    return get(taskId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID taskId) {
    access.require("warehouse:task:read");
    return describe(support.row("task", taskId, false));
  }

  Map<String, Object> describe(Map<String, Object> t) {
    Map<String, Object> m = new LinkedHashMap<>(t);
    for (String k : List.of("from_location", "to_location", "done_location")) {
      if (t.get(k) instanceof UUID id) {
        logistics.location(id).ifPresent(v -> m.put(k + "_code", v.code()));
      }
    }
    items.find((UUID) t.get("item_id")).ifPresent(i -> {
      m.put("item_code", i.code());
      m.put("item_name", i.nameFr());
    });
    if (t.get("lot_id") instanceof UUID lot) {
      stock.lot(lot).ifPresent(l -> m.put("lot_number", l.lotNumber()));
    }
    return m;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> tasks(UUID companyId, String kind, String status, int page, int size) {
    access.require("warehouse:task:read");
    String k = kind == null ? "" : kind;
    String st = status == null ? "OPEN" : status;
    PageResponse<Map<String, Object>> p = support.page("SELECT *", "FROM warehouse.task WHERE company_id = ? AND "
        + "(? = '' OR kind = ?) AND (? = '' OR status = ?)", "ORDER BY created_at", new Object[] {companyId, k, k, st,
            st}, page, size);
    return new PageResponse<>(p.content().stream().map(this::describe).toList(), p.page(), p.size(),
        p.totalElements(), p.totalPages());
  }
}
