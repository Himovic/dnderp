package dz.dnd.erp.warehouse.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.DualQuantity;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.warehouse.WarehouseEvents;
import dz.dnd.erp.warehouse.WarehouseOrders;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Order preparation: FEFO reservation, picking confirmed by scanning location and lot (rule WMS_WRONG_LOT),
 * final control by another user (SoD O2C_PICKING_CONTROL, rule WMS_CONTROL_MISMATCH, SCE-020), shipment (stock
 * issue posted with the GOODS_ISSUE scheme); cross-docking from the receiving dock (SCE-021).
 */
@Service
@Transactional
public class PickingService implements WarehouseOrders {

  public static final String SOURCE = "PickList";

  public record PickEntry(String locationCode, String lotOrSscc, BigDecimal qtyPrimary, BigDecimal qtySecondary,
      String clientRef) {
  }

  public record ControlEntry(UUID lineId, String lotOrSscc, BigDecimal qtyPrimary, BigDecimal qtySecondary) {
  }

  private final JdbcTemplate jdbc;
  private final WmsSupport support;
  private final TaskService tasks;
  private final StockService stock;
  private final ItemCatalog items;
  private final LogisticsDirectory logistics;
  private final Ledger ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final ApplicationEventPublisher events;

  PickingService(JdbcTemplate jdbc, WmsSupport support, TaskService tasks, StockService stock, ItemCatalog items,
      LogisticsDirectory logistics, Ledger ledger, AccessControl access, SegregationOfDuties sod, ControlRules rules,
      Parameters parameters, NumberingService numbering, AuditTrail audit, ApplicationEventPublisher events) {
    this.jdbc = jdbc;
    this.support = support;
    this.tasks = tasks;
    this.stock = stock;
    this.items = items;
    this.logistics = logistics;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.events = events;
  }

  /** Manual pick list (warehouse users); other modules use the {@link WarehouseOrders} API. */
  public UUID createManual(UUID companyId, String sourceType, String sourceId, String customerRef, UUID dockLocation,
      UUID crossDockFrom, List<PickRequestLine> lines) {
    access.require("warehouse:picking:create");
    return crossDockFrom == null ? createPickList(companyId, sourceType, sourceId, customerRef, dockLocation, lines)
        : crossDock(companyId, crossDockFrom, sourceType, sourceId, customerRef, lines);
  }

  public void cancelManual(UUID pickListId) {
    access.require("warehouse:picking:update");
    cancel(pickListId);
  }

  @Override
  public UUID createPickList(UUID companyId, String sourceType, String sourceId, String customerRef,
      UUID dockLocation, List<PickRequestLine> lines) {
    return create(companyId, sourceType, sourceId, customerRef, dockLocation, null, lines);
  }

  @Override
  public UUID crossDock(UUID companyId, UUID receivingLocation, String sourceType, String sourceId,
      String customerRef, List<PickRequestLine> lines) {
    if (receivingLocation == null) {
      throw new BusinessException("WMS_LOCATION_UNKNOWN", "-");
    }
    return create(companyId, sourceType, sourceId, customerRef, receivingLocation, receivingLocation, lines);
  }

  private UUID create(UUID companyId, String sourceType, String sourceId, String customerRef, UUID dock,
      UUID crossDockFrom, List<PickRequestLine> lines) {
    if (lines == null || lines.isEmpty()) {
      throw new BusinessException("INV_LINES_REQUIRED");
    }
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "PICK_LIST", LocalDate.now());
    jdbc.update("INSERT INTO warehouse.pick_list (id, company_id, number, source_type, source_id, customer_ref, "
        + "dock_location, cross_dock, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId,
        number, sourceType == null ? "Manual" : sourceType, sourceId == null ? number : sourceId, customerRef, dock,
        crossDockFrom != null, support.me(), Timestamp.from(Instant.now()));
    for (PickRequestLine l : lines) {
      items.requireUsable(l.itemId());
      List<StockService.Allocation> allocations = crossDockFrom == null
          ? stock.reserve(companyId, l.itemId(), l.qtyPrimary(), SOURCE, id.toString())
          : stock.reserveAt(companyId, l.itemId(), crossDockFrom, l.qtyPrimary(), SOURCE, id.toString());
      for (StockService.Allocation a : allocations) {
        UUID lineId = UUID.randomUUID();
        jdbc.update("INSERT INTO warehouse.pick_line (id, pick_list_id, item_id, lot_id, lot_number, from_location, "
            + "reserved_primary) VALUES (?, ?, ?, ?, ?, ?, ?)", lineId, id, l.itemId(), a.lotId(), a.lotNumber(),
            a.locationId(), a.qtyPrimary());
        tasks.createTask(companyId, "PICK", l.itemId(), a.lotId(), a.locationId(), dock, a.qtyPrimary(), null, lineId,
            SOURCE, id.toString());
        if (crossDockFrom != null) {
          // the goods leave from the dock: their putaway is no longer needed
          jdbc.update("UPDATE warehouse.task SET status = 'CANCELLED' WHERE kind = 'PUTAWAY' AND status = 'OPEN' AND "
              + "lot_id = ? AND from_location = ?", a.lotId(), crossDockFrom);
        }
      }
    }
    audit.record("warehouse", "PickList", number, "CREATE", null, Map.of("source", sourceType + "/" + sourceId,
        "crossDock", crossDockFrom != null), null, companyId);
    return id;
  }

  @Override
  public void cancel(UUID pickListId) {
    Map<String, Object> pl = support.row("pick_list", pickListId, true);
    if ("SHIPPED".equals(pl.get("status")) || "CANCELLED".equals(pl.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "WMS_PICK_LIST_STATUS_INVALID", pl.get("number"),
          pl.get("status"));
    }
    stock.cancelReservations(SOURCE, pickListId.toString());
    jdbc.update("UPDATE warehouse.task SET status = 'CANCELLED' WHERE source_type = ? AND source_id = ? AND status = "
        + "'OPEN'", SOURCE, pickListId.toString());
    jdbc.update("UPDATE warehouse.pick_list SET status = 'CANCELLED', version = version + 1 WHERE id = ?", pickListId);
    audit.record("warehouse", "PickList", (String) pl.get("number"), "CANCEL", Map.of("status", pl.get("status")),
        Map.of("status", "CANCELLED"), null, (UUID) pl.get("company_id"));
  }

  /** Resolves a scanned lot number or SSCC label to a lot number. */
  private String scannedLot(String scan) {
    if (scan == null) {
      return "";
    }
    String s = scan.trim();
    String digits = s.startsWith("(00)") ? s.substring(4, Math.min(s.length(), 22)) : s.startsWith("00")
        && s.length() >= 20 ? s.substring(2, 20) : s;
    return jdbc.queryForList("SELECT lot_number FROM warehouse.logistic_label WHERE sscc = ?", String.class, digits)
        .stream().findFirst().orElse(s);
  }

  /** Picking of one line, confirmed by scanning the location and the lot (or its SSCC label). */
  public Map<String, Object> pick(UUID lineId, PickEntry e) {
    access.require("warehouse:picking:update");
    if (e.clientRef() != null && !jdbc.queryForList("SELECT 1 FROM warehouse.task WHERE client_ref = ?", Integer.class,
        e.clientRef()).isEmpty()) {
      return get((UUID) support.row("pick_line", lineId, false).get("pick_list_id"));
    }
    Map<String, Object> line = support.row("pick_line", lineId, true);
    UUID listId = (UUID) line.get("pick_list_id");
    Map<String, Object> pl = support.row("pick_list", listId, true);
    if (!"OPEN".equals(pl.get("status")) && !"PICKED".equals(pl.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "WMS_PICK_LIST_STATUS_INVALID", pl.get("number"),
          pl.get("status"));
    }
    UUID company = (UUID) pl.get("company_id");
    String expectedLocation = logistics.location((UUID) line.get("from_location"))
        .map(LogisticsDirectory.LocationView::code).orElse("");
    if (e.locationCode() == null || !expectedLocation.equalsIgnoreCase(e.locationCode().trim())) {
      throw new BusinessException("WMS_WRONG_LOCATION", e.locationCode(), expectedLocation);
    }
    String lot = scannedLot(e.lotOrSscc());
    rules.enforce("WMS_WRONG_LOT", company, !lot.equals(line.get("lot_number")), lot, line.get("lot_number"));
    BigDecimal reserved = (BigDecimal) line.get("reserved_primary");
    if (e.qtyPrimary() == null || e.qtyPrimary().signum() <= 0 || e.qtyPrimary().compareTo(reserved) > 0) {
      throw new BusinessException("WMS_QTY_EXCEEDED", String.valueOf(e.qtyPrimary()), reserved.toPlainString());
    }
    DualQuantity q = items.checkDualQuantity((UUID) line.get("item_id"), new DualQuantity(e.qtyPrimary(),
        e.qtySecondary()));
    jdbc.update("UPDATE warehouse.pick_line SET picked_primary = ?, picked_secondary = ?, picked_by = ?, picked_at = ? "
        + "WHERE id = ?", q.primary(), q.secondary(), support.me(), Timestamp.from(Instant.now()), lineId);
    jdbc.update("UPDATE warehouse.task SET status = 'DONE', done_location = from_location, done_by = ?, done_at = ?, "
        + "client_ref = ?, qty_secondary = ? WHERE pick_line_id = ? AND status = 'OPEN'", support.me(),
        Timestamp.from(Instant.now()), e.clientRef(), q.secondary(), lineId);
    Long open = jdbc.queryForObject("SELECT count(*) FROM warehouse.pick_line WHERE pick_list_id = ? AND "
        + "picked_primary IS NULL", Long.class, listId);
    if (open == 0) {
      jdbc.update("UPDATE warehouse.pick_list SET status = 'PICKED', version = version + 1 WHERE id = ?", listId);
    }
    return get(listId);
  }

  /** Final control before shipping (SCE-020): by another user than the pickers; every line must match. */
  public Map<String, Object> control(UUID pickListId, List<ControlEntry> entries) {
    access.require("warehouse:picking:validate");
    Map<String, Object> pl = support.row("pick_list", pickListId, true);
    if (!"PICKED".equals(pl.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "WMS_PICK_LIST_STATUS_INVALID", pl.get("number"),
          pl.get("status"));
    }
    UUID company = (UUID) pl.get("company_id");
    List<Map<String, Object>> lines = jdbc.queryForList("SELECT * FROM warehouse.pick_line WHERE pick_list_id = ?",
        pickListId);
    Set<String> pickers = new LinkedHashSet<>();
    lines.forEach(l -> pickers.add((String) l.get("picked_by")));
    for (String picker : pickers) {
      sod.assertDistinct("O2C_PICKING_CONTROL", picker, support.me());
    }
    Map<UUID, ControlEntry> byLine = new HashMap<>();
    entries.forEach(c -> byLine.put(c.lineId(), c));
    BigDecimal tolerance = parameters.decimal("warehouse.weight-tolerance-pct", company, new BigDecimal("0.5"));
    for (Map<String, Object> l : lines) {
      ControlEntry c = byLine.get((UUID) l.get("id"));
      BigDecimal picked = (BigDecimal) l.get("picked_primary");
      BigDecimal pickedWeight = (BigDecimal) l.get("picked_secondary");
      boolean mismatch = c == null || c.qtyPrimary() == null || c.qtyPrimary().compareTo(picked) != 0
          || (c.lotOrSscc() != null && !c.lotOrSscc().isBlank() && !scannedLot(c.lotOrSscc()).equals(l.get(
              "lot_number")));
      if (!mismatch && pickedWeight != null && pickedWeight.signum() > 0 && c.qtySecondary() != null) {
        BigDecimal gap = c.qtySecondary().subtract(pickedWeight).abs().multiply(BigDecimal.valueOf(100))
            .divide(pickedWeight, 4, RoundingMode.HALF_UP);
        mismatch = gap.compareTo(tolerance) > 0;
      }
      rules.enforce("WMS_CONTROL_MISMATCH", company, mismatch, l.get("lot_number"));
      jdbc.update("UPDATE warehouse.pick_line SET controlled_primary = ?, controlled_secondary = ? WHERE id = ?",
          c == null ? null : c.qtyPrimary(), c == null ? null : c.qtySecondary(), l.get("id"));
    }
    jdbc.update("UPDATE warehouse.pick_list SET status = 'CONTROLLED', controlled_by = ?, controlled_at = ?, "
        + "version = version + 1 WHERE id = ?", support.me(), Timestamp.from(Instant.now()), pickListId);
    audit.record("warehouse", "PickList", (String) pl.get("number"), "CONTROL", Map.of("status", "PICKED"),
        Map.of("status", "CONTROLLED"), null, company);
    return get(pickListId);
  }

  /** Shipment: the picked quantities leave the stock (reservations consumed) and the cost is posted. */
  public Map<String, Object> ship(UUID pickListId, String costCenter) {
    access.require("warehouse:shipping:update");
    Map<String, Object> pl = support.row("pick_list", pickListId, true);
    if (!"CONTROLLED".equals(pl.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "WMS_PICK_LIST_STATUS_INVALID", pl.get("number"),
          pl.get("status"));
    }
    UUID company = (UUID) pl.get("company_id");
    List<WarehouseEvents.ShippedLine> shipped = new ArrayList<>();
    Map<String, BigDecimal> byAccount = new LinkedHashMap<>();
    for (Map<String, Object> l : jdbc.queryForList("SELECT * FROM warehouse.pick_line WHERE pick_list_id = ? AND "
        + "picked_primary > 0", pickListId)) {
      StockService.Issued issued = stock.issue(company, (UUID) l.get("item_id"), (UUID) l.get("lot_id"),
          (UUID) l.get("from_location"), (BigDecimal) l.get("picked_primary"), (BigDecimal) l.get("picked_secondary"),
          SOURCE, pickListId.toString(), "Expédition " + pl.get("number"));
      byAccount.merge(issued.stockAccount(), issued.value(), BigDecimal::add);
      shipped.add(new WarehouseEvents.ShippedLine((UUID) l.get("item_id"), (UUID) l.get("lot_id"),
          (String) l.get("lot_number"), issued.qtyPrimary(), issued.qtySecondary(), issued.value(),
          issued.stockAccount(), (String) l.get("sscc")));
    }
    stock.cancelReservations(SOURCE, pickListId.toString());
    String expense = parameters.string("warehouse.goods-issue-account", company, "600");
    BigDecimal total = BigDecimal.ZERO;
    for (Map.Entry<String, BigDecimal> e : byAccount.entrySet()) {
      total = total.add(e.getValue());
      if (e.getValue().signum() > 0) {
        ledger.post(new Ledger.PostingRequest(company, "GOODS_ISSUE", LocalDate.now(), (String) pl.get("number"),
            "Expédition " + pl.get("number"), null, null, Map.of("value", e.getValue()),
            Map.of("expenseAccount", expense, "stockAccount", e.getKey()),
            costCenter == null || costCenter.isBlank() ? Map.of() : Map.of("CC", costCenter), "warehouse", SOURCE,
            pickListId + "/" + e.getKey()));
      }
    }
    jdbc.update("UPDATE warehouse.pick_list SET status = 'SHIPPED', shipped_by = ?, shipped_at = ?, shipped_value = ?, "
        + "version = version + 1 WHERE id = ?", support.me(), Timestamp.from(Instant.now()), total, pickListId);
    audit.record("warehouse", "PickList", (String) pl.get("number"), "SHIP", Map.of("status", "CONTROLLED"),
        Map.of("status", "SHIPPED", "value", total.toPlainString()), null, company);
    events.publishEvent(new WarehouseEvents.Shipped(company, pickListId, (String) pl.get("number"),
        (String) pl.get("source_type"), (String) pl.get("source_id"), shipped));
    return get(pickListId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID pickListId) {
    access.require("warehouse:picking:read");
    Map<String, Object> pl = new LinkedHashMap<>(support.row("pick_list", pickListId, false));
    Optional.ofNullable((UUID) pl.get("dock_location")).flatMap(logistics::location)
        .ifPresent(v -> pl.put("dock_code", v.code()));
    // blind final control: only the pickers see the picked quantities until the control is done
    boolean hide = "PICKED".equals(pl.get("status")) && jdbc.queryForList("SELECT 1 FROM warehouse.pick_line WHERE "
        + "pick_list_id = ? AND picked_by = ?", Integer.class, pickListId, support.me()).isEmpty();
    List<Map<String, Object>> lines = new ArrayList<>();
    for (Map<String, Object> l : jdbc.queryForList("SELECT * FROM warehouse.pick_line WHERE pick_list_id = ? ORDER BY "
        + "from_location, lot_number", pickListId)) {
      Map<String, Object> m = new LinkedHashMap<>(l);
      logistics.location((UUID) l.get("from_location")).ifPresent(v -> m.put("location_code", v.code()));
      items.find((UUID) l.get("item_id")).ifPresent(i -> {
        m.put("item_code", i.code());
        m.put("item_name", i.nameFr());
      });
      if (hide) {
        m.remove("picked_primary");
        m.remove("picked_secondary");
      }
      lines.add(m);
    }
    pl.put("lines", lines);
    return pl;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, int page, int size) {
    access.require("warehouse:picking:read");
    String st = status == null ? "" : status;
    return support.page("SELECT pl.*, (SELECT count(*) FROM warehouse.pick_line l WHERE l.pick_list_id = pl.id) AS "
        + "lines", "FROM warehouse.pick_list pl WHERE pl.company_id = ? AND (? = '' OR pl.status = ?)",
        "ORDER BY pl.created_at DESC", new Object[] {companyId, st, st}, page, size);
  }
}
