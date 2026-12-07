package dz.dnd.erp.inventory.internal;

import dz.dnd.erp.inventory.InventoryEvents;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.DualQuantity;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stock ledger: every change is an immutable movement updating the dual-unit balance of an item × lot ×
 * location and the weighted average cost (CUMP) of the item. Implements the published {@link StockService}.
 */
@Service
@Transactional
public class StockLedger implements StockService {

  static final String BAL = "inventory.stock_balance";
  private static final List<String> NOT_ALLOCATABLE_ZONES = List.of("QUARANTINE", "NC_ISOLATION");

  private final JdbcTemplate jdbc;
  private final ItemCatalog items;
  private final LogisticsDirectory logistics;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final CurrentUserProvider users;
  private final ApplicationEventPublisher events;

  StockLedger(JdbcTemplate jdbc, ItemCatalog items, LogisticsDirectory logistics, ControlRules rules,
      Parameters parameters, NumberingService numbering, CurrentUserProvider users, ApplicationEventPublisher events) {
    this.jdbc = jdbc;
    this.items = items;
    this.logistics = logistics;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.users = users;
    this.events = events;
  }

  /** Analytic assignment of a posting (cost centre axis), empty when none is given. */
  static Map<String, String> cc(String costCenter) {
    return costCenter == null || costCenter.isBlank() ? Map.of() : Map.of("CC", costCenter);
  }

  /** Adds item code/name and location codes to rows for display. */
  List<Map<String, Object>> describe(List<Map<String, Object>> rows) {
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> r : rows) {
      Map<String, Object> m = new java.util.LinkedHashMap<>(r);
      if (r.get("item_id") instanceof UUID item) {
        items.find(item).ifPresent(i -> {
          m.put("item_code", i.code());
          m.put("item_name", i.nameFr());
          m.put("stock_uom", i.stockUom());
        });
      }
      for (String k : List.of("location_id", "from_location", "to_location")) {
        if (r.get(k) instanceof UUID id) {
          logistics.location(id).ifPresent(v -> m.put(k.replace("_id", "") + "_code", v.code()));
        }
      }
      out.add(m);
    }
    return out;
  }

  String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  // ------------------------------------------------------------------ lots

  UUID lotFor(UUID companyId, UUID itemId, String lotNumber, LocalDate expiry, LocalDate production, String status,
      String originType, String originRef, UUID supplierId) {
    String number = lotNumber == null || lotNumber.isBlank() ? "-" : lotNumber.trim();
    Optional<UUID> existing = jdbc.queryForList("SELECT id FROM inventory.lot WHERE company_id = ? AND item_id = ? "
        + "AND lot_number = ?", UUID.class, companyId, itemId, number).stream().findFirst();
    if (existing.isPresent()) {
      LocalDate known = jdbc.queryForObject("SELECT expiry_date FROM inventory.lot WHERE id = ?", LocalDate.class,
          existing.get());
      // the same lot number cannot be received again with another expiry date (EXT-0143)
      rules.enforce("INV_LOT_EXPIRY_MISMATCH", companyId, expiry != null && known != null && !expiry.equals(known),
          number, String.valueOf(known), String.valueOf(expiry));
      return existing.get();
    }
    UUID id = UUID.randomUUID();
    ItemCatalog.ItemView item = items.requireUsable(itemId);
    LocalDate exp = expiry;
    if (exp == null && production != null) {
      Integer life = item.shelfLifeDays();
      exp = life == null ? null : production.plusDays(life);
    }
    checkNewLot(companyId, item, number, exp, production);
    jdbc.update("INSERT INTO inventory.lot (id, company_id, item_id, lot_number, expiry_date, production_date, status, "
        + "origin_type, origin_ref, supplier_id, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId,
        itemId, number, exp, production, status == null ? "AVAILABLE" : status, originType, originRef, supplierId,
        Timestamp.from(Instant.now()));
    events.publishEvent(new InventoryEvents.LotCreated(companyId, id, itemId, number, status == null ? "AVAILABLE"
        : status, originType, originRef));
    return id;
  }

  /**
   * Controls of a new lot (EXT-0143): number format (parameter {@code inventory.lot.number-pattern}), consistent
   * dates, expiry date required for a lot-managed item with a shelf life, no expired lot received, minimum remaining
   * shelf life at receipt (threshold of rule {@code INV_LOT_SHELF_LIFE}, in % of the shelf life; 0 = off).
   */
  void checkNewLot(UUID companyId, ItemCatalog.ItemView item, String number, LocalDate expiry, LocalDate production) {
    String pattern = parameters.string("inventory.lot.number-pattern", companyId, "");
    if (!pattern.isBlank() && item.lotManaged() && !number.matches(pattern)) {
      throw new BusinessException("INV_LOT_NUMBER_FORMAT", number, pattern);
    }
    if (expiry != null && production != null && expiry.isBefore(production)) {
      throw new BusinessException("INV_LOT_DATES_INVALID", number, production, expiry);
    }
    LocalDate today = LocalDate.now();
    rules.enforce("INV_LOT_EXPIRY_REQUIRED", companyId, item.lotManaged() && item.shelfLifeDays() != null
        && expiry == null, number, item.code());
    rules.enforce("INV_LOT_EXPIRED_RECEIPT", companyId, expiry != null && expiry.isBefore(today), number, expiry);
    BigDecimal minPct = rules.rule("INV_LOT_SHELF_LIFE", companyId).map(ControlRules.Rule::threshold)
        .orElse(null);
    Integer life = item.shelfLifeDays();
    if (minPct != null && minPct.signum() > 0 && expiry != null && life != null && life > 0) {
      BigDecimal remaining = BigDecimal.valueOf(java.time.temporal.ChronoUnit.DAYS.between(today, expiry))
          .multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(life), 1, RoundingMode.HALF_UP);
      rules.enforce("INV_LOT_SHELF_LIFE", companyId, remaining.compareTo(minPct) < 0, number,
          remaining.toPlainString(), minPct.toPlainString());
    }
  }

  Map<String, Object> lotRow(UUID lotId) {
    return jdbc.queryForList("SELECT * FROM inventory.lot WHERE id = ?", lotId).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Lot", lotId));
  }

  // ------------------------------------------------------------------ movements and balances

  /** Writes an immutable movement and returns its id. */
  UUID movement(UUID companyId, String type, UUID itemId, UUID lotId, UUID from, UUID to, BigDecimal qtyPrimary,
      BigDecimal qtySecondary, BigDecimal value, String sourceType, String sourceId, String reason, UUID reversalOf) {
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO inventory.movement (id, company_id, number, movement_type, item_id, lot_id, "
        + "from_location, "
        + "to_location, qty_primary, qty_secondary, value, source_type, source_id, reason, created_by, created_at, "
        + "reversal_of) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId,
        numbering.next(companyId, "STOCK_MOVEMENT", LocalDate.now()), type, itemId, lotId, from, to, qtyPrimary,
        qtySecondary, value == null ? BigDecimal.ZERO : value, sourceType, sourceId, reason, me(),
        Timestamp.from(Instant.now()), reversalOf);
    return id;
  }

  void add(UUID companyId, UUID itemId, UUID lotId, UUID locationId, BigDecimal primary, BigDecimal secondary) {
    jdbc.update("INSERT INTO " + BAL + " (company_id, item_id, lot_id, location_id, qty_primary, qty_secondary) "
        + "VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (item_id, lot_id, location_id) DO UPDATE SET "
        + "qty_primary = " + BAL + ".qty_primary + EXCLUDED.qty_primary, "
        + "qty_secondary = " + BAL + ".qty_secondary + EXCLUDED.qty_secondary", companyId, itemId, lotId, locationId,
        primary, secondary == null ? BigDecimal.ZERO : secondary);
  }

  /** Removes stock; refuses to go below zero or below the quantity reserved for other documents. */
  void remove(UUID itemId, UUID lotId, UUID locationId, BigDecimal primary, BigDecimal secondary,
      BigDecimal releasedReservation) {
    Map<String, Object> b = jdbc.queryForList("SELECT * FROM " + BAL + " WHERE item_id = ? AND lot_id = ? AND "
        + "location_id = ? FOR UPDATE", itemId, lotId, locationId).stream().findFirst()
        .orElseThrow(() -> new BusinessException("INV_STOCK_INSUFFICIENT", "0", primary.toPlainString()));
    BigDecimal qty = (BigDecimal) b.get("qty_primary");
    BigDecimal reserved = ((BigDecimal) b.get("reserved_primary")).subtract(releasedReservation);
    if (qty.subtract(reserved).compareTo(primary) < 0) {
      throw new BusinessException("INV_STOCK_INSUFFICIENT", qty.subtract(reserved).toPlainString(),
          primary.toPlainString());
    }
    BigDecimal sec = (BigDecimal) b.get("qty_secondary");
    BigDecimal newSec = qty.compareTo(primary) == 0 ? BigDecimal.ZERO
        : sec.subtract(secondary == null ? BigDecimal.ZERO : secondary).max(BigDecimal.ZERO);
    jdbc.update("UPDATE " + BAL + " SET qty_primary = qty_primary - ?, qty_secondary = ?, reserved_primary = ? "
        + "WHERE item_id = ? AND lot_id = ? AND location_id = ?", primary, newSec, reserved, itemId, lotId, locationId);
  }

  // ------------------------------------------------------------------ valuation (CUMP)

  /** Adds a value to the weighted average cost of the item (receipt, revaluation). */
  void valueIn(UUID companyId, UUID itemId, BigDecimal qtyPrimary, BigDecimal qtySecondary, BigDecimal value,
      String stockAccount) {
    boolean bySecondary = items.requireUsable(itemId).catchWeight() && qtySecondary != null;
    BigDecimal qty = bySecondary ? qtySecondary : qtyPrimary;
    String account = stockAccount != null ? stockAccount
        : parameters.string("inventory.default-stock-account", companyId, "30");
    jdbc.update("INSERT INTO inventory.item_cost (company_id, item_id, basis, quantity, value, stock_account) "
        + "VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (company_id, item_id) DO UPDATE SET "
        + "quantity = inventory.item_cost.quantity + EXCLUDED.quantity, value = inventory.item_cost.value + "
        + "EXCLUDED.value", companyId, itemId, bySecondary ? "SECONDARY" : "PRIMARY", qty, value == null
            ? BigDecimal.ZERO : value, account);
    traceCost(companyId, itemId, qty == null || qty.signum() == 0 ? "REVALUATION" : "RECEIPT",
        value == null ? BigDecimal.ZERO : value);
  }

  /** Value of an outgoing quantity at the current average cost; the cost base is reduced accordingly. */
  BigDecimal valueOut(UUID companyId, UUID itemId, BigDecimal qtyPrimary, BigDecimal qtySecondary) {
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM inventory.item_cost WHERE company_id = ? AND "
        + "item_id = ? FOR UPDATE", companyId, itemId);
    if (rows.isEmpty()) {
      return BigDecimal.ZERO;
    }
    Map<String, Object> c = rows.get(0);
    BigDecimal qty = "SECONDARY".equals(c.get("basis")) && qtySecondary != null ? qtySecondary : qtyPrimary;
    BigDecimal base = (BigDecimal) c.get("quantity");
    BigDecimal value = (BigDecimal) c.get("value");
    BigDecimal out = base.signum() <= 0 ? BigDecimal.ZERO : qty.compareTo(base) >= 0 ? value
        : value.multiply(qty).divide(base, 2, RoundingMode.HALF_UP);
    jdbc.update("UPDATE inventory.item_cost SET quantity = quantity - ?, value = value - ? WHERE company_id = ? AND "
        + "item_id = ?", qty.min(base.max(BigDecimal.ZERO)), out, companyId, itemId);
    traceCost(companyId, itemId, "ISSUE", out.negate());
    return out;
  }

  /** Removes a known value from the cost base (return of a receipt at its receipt value). */
  void valueRemove(UUID companyId, UUID itemId, BigDecimal qtyPrimary, BigDecimal qtySecondary, BigDecimal value) {
    jdbc.update("UPDATE inventory.item_cost SET quantity = greatest(quantity - CASE WHEN basis = 'SECONDARY' AND "
        + "CAST(? AS NUMERIC) IS NOT NULL THEN CAST(? AS NUMERIC) ELSE ? END, 0), value = value - ? "
        + "WHERE company_id = ? "
        + "AND item_id = ?", qtySecondary, qtySecondary, qtyPrimary, value, companyId, itemId);
    traceCost(companyId, itemId, "RETURN", value == null ? BigDecimal.ZERO : value.negate());
  }

  /** Adds a value without quantity (landed costs, revaluation). */
  void revalue(UUID companyId, UUID itemId, BigDecimal value) {
    jdbc.update("UPDATE inventory.item_cost SET value = value + ? WHERE company_id = ? AND item_id = ?", value,
        companyId, itemId);
    traceCost(companyId, itemId, "REVALUATION", value);
  }

  /** Records the average cost of the item after a change (EXT-0171). */
  void traceCost(UUID companyId, UUID itemId, String cause, BigDecimal delta) {
    jdbc.update("""
        INSERT INTO inventory.cost_history (id, company_id, item_id, cause, basis, quantity, value, unit_cost,
          delta_value, created_by, created_at)
        SELECT ?, company_id, item_id, ?, basis, quantity, value,
               CASE WHEN quantity > 0 THEN round(value / quantity, 4) ELSE 0 END, ?, ?, now()
          FROM inventory.item_cost WHERE company_id = ? AND item_id = ?""", UUID.randomUUID(), cause, delta, me(),
        companyId, itemId);
  }

  String stockAccount(UUID companyId, UUID itemId) {
    return jdbc.queryForList("SELECT stock_account FROM inventory.item_cost WHERE company_id = ? AND item_id = ?",
        String.class, companyId, itemId).stream().findFirst()
        .orElse(parameters.string("inventory.default-stock-account", companyId, "30"));
  }

  BigDecimal unitCost(UUID companyId, UUID itemId) {
    return jdbc.queryForList("SELECT CASE WHEN quantity > 0 THEN value / quantity ELSE 0 END FROM "
        + "inventory.item_cost WHERE company_id = ? AND item_id = ?", BigDecimal.class, companyId, itemId).stream()
        .findFirst().orElse(BigDecimal.ZERO);
  }

  // ------------------------------------------------------------------ StockService

  @Override
  public UUID receive(Receipt r) {
    ItemCatalog.ItemView item = items.requireUsable(r.itemId());
    DualQuantity q = items.checkDualQuantity(r.itemId(), new DualQuantity(r.qtyPrimary(), r.qtySecondary()));
    if (item.lotManaged() && (r.lotNumber() == null || r.lotNumber().isBlank())) {
      throw new BusinessException("INV_LOT_REQUIRED", item.code());
    }
    UUID lot = lotFor(r.companyId(), r.itemId(), r.lotNumber(), r.expiryDate(), r.productionDate(), r.lotStatus(),
        r.originType(), r.originRef(), r.supplierId());
    UUID location = r.locationId() != null ? r.locationId() : defaultLocation(r.companyId(),
        "QUARANTINE".equals(r.lotStatus()));
    add(r.companyId(), r.itemId(), lot, location, q.primary(), q.secondary());
    valueIn(r.companyId(), r.itemId(), q.primary(), q.secondary(), r.value(), r.stockAccount());
    movement(r.companyId(), "RECEIPT", r.itemId(), lot, null, location, q.primary(), q.secondary(), r.value(),
        r.sourceType(), r.sourceId(), null, null);
    events.publishEvent(new InventoryEvents.PutawayRequired(r.companyId(), r.itemId(), lot, location, q.primary(),
        q.secondary(), r.sourceType(), r.sourceId()));
    return lot;
  }

  /** Receiving dock (parameter) or the quarantine zone of the same warehouse for quality-controlled goods. */
  UUID defaultLocation(UUID companyId, boolean quarantine) {
    String code = parameters.string("inventory.receiving-location", companyId, "QUAI-01");
    LogisticsDirectory.LocationView dock = logistics.locationByCode(companyId, code)
        .orElseThrow(() -> new BusinessException("INV_LOCATION_UNKNOWN", code));
    if (!quarantine) {
      return dock.id();
    }
    return logistics.locationsOfKind(dock.warehouseId(), "QUARANTINE").stream().findFirst()
        .map(LogisticsDirectory.LocationView::id).orElse(dock.id());
  }

  @Override
  @Transactional(readOnly = true)
  public List<StockLine> available(UUID companyId, UUID itemId) {
    int minDays = parameters.integer("inventory.min-remaining-days", companyId, 0);
    List<StockLine> out = new ArrayList<>();
    for (Map<String, Object> r : jdbc.queryForList("""
        SELECT b.*, l.lot_number, l.expiry_date, l.status FROM inventory.stock_balance b
        JOIN inventory.lot l ON l.id = b.lot_id
        WHERE b.company_id = ? AND b.item_id = ? AND l.status = 'AVAILABLE' AND b.qty_primary > b.reserved_primary
          AND (l.expiry_date IS NULL OR l.expiry_date >= current_date + ?)
        ORDER BY l.expiry_date NULLS LAST, l.created_at, b.location_id
        """, companyId, itemId, minDays)) {
      UUID location = (UUID) r.get("location_id");
      boolean allocatable = logistics.location(location)
          .map(v -> !NOT_ALLOCATABLE_ZONES.contains(v.zoneKind()) && !v.blocked()).orElse(false);
      if (allocatable) {
        out.add(line(r));
      }
    }
    return out;
  }

  static StockLine line(Map<String, Object> r) {
    Object exp = r.get("expiry_date");
    return new StockLine((UUID) r.get("item_id"), (UUID) r.get("lot_id"), (String) r.get("lot_number"),
        exp == null ? null : ((java.sql.Date) exp).toLocalDate(), (String) r.get("status"), (UUID) r.get("location_id"),
        (BigDecimal) r.get("qty_primary"), (BigDecimal) r.get("qty_secondary"), (BigDecimal) r.get("reserved_primary"));
  }

  @Override
  public List<Allocation> reserve(UUID companyId, UUID itemId, BigDecimal qtyPrimary, String sourceType,
      String sourceId) {
    return reserveFrom(available(companyId, itemId), companyId, itemId, qtyPrimary, sourceType, sourceId);
  }

  @Override
  public List<Allocation> reserveAt(UUID companyId, UUID itemId, UUID locationId, BigDecimal qtyPrimary,
      String sourceType, String sourceId) {
    List<StockLine> here = jdbc.queryForList("""
        SELECT b.*, l.lot_number, l.expiry_date, l.status FROM inventory.stock_balance b
        JOIN inventory.lot l ON l.id = b.lot_id
        WHERE b.company_id = ? AND b.item_id = ? AND b.location_id = ? AND l.status = 'AVAILABLE'
          AND b.qty_primary > b.reserved_primary ORDER BY l.expiry_date NULLS LAST, l.created_at
        """, companyId, itemId, locationId).stream().map(StockLedger::line).toList();
    return reserveFrom(here, companyId, itemId, qtyPrimary, sourceType, sourceId);
  }

  private List<Allocation> reserveFrom(List<StockLine> lines, UUID companyId, UUID itemId, BigDecimal qtyPrimary,
      String sourceType, String sourceId) {
    BigDecimal remaining = qtyPrimary;
    List<Allocation> out = new ArrayList<>();
    for (StockLine s : lines) {
      if (remaining.signum() <= 0) {
        break;
      }
      BigDecimal take = s.freePrimary().min(remaining);
      UUID id = UUID.randomUUID();
      jdbc.update("INSERT INTO inventory.reservation (id, company_id, item_id, lot_id, location_id, qty_primary, "
          + "source_type, source_id, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId,
          itemId, s.lotId(), s.locationId(), take, sourceType, sourceId, me(), Timestamp.from(Instant.now()));
      jdbc.update("UPDATE " + BAL + " SET reserved_primary = reserved_primary + ? WHERE item_id = ? AND lot_id = ? "
          + "AND location_id = ?", take, itemId, s.lotId(), s.locationId());
      out.add(new Allocation(id, s.lotId(), s.lotNumber(), s.expiryDate(), s.locationId(), take));
      remaining = remaining.subtract(take);
    }
    if (remaining.signum() > 0) {
      throw new BusinessException("INV_STOCK_INSUFFICIENT", qtyPrimary.subtract(remaining).toPlainString(),
          qtyPrimary.toPlainString());
    }
    return out;
  }

  @Override
  public void cancelReservations(String sourceType, String sourceId) {
    for (Map<String, Object> r : jdbc.queryForList("SELECT * FROM inventory.reservation WHERE source_type = ? AND "
        + "source_id = ? AND status = 'ACTIVE' FOR UPDATE", sourceType, sourceId)) {
      BigDecimal open = ((BigDecimal) r.get("qty_primary")).subtract((BigDecimal) r.get("consumed_primary"));
      jdbc.update("UPDATE " + BAL + " SET reserved_primary = greatest(reserved_primary - ?, 0) WHERE item_id = ? "
          + "AND lot_id = ? AND location_id = ?", open, r.get("item_id"), r.get("lot_id"), r.get("location_id"));
      jdbc.update("UPDATE inventory.reservation SET status = 'CANCELLED' WHERE id = ?", r.get("id"));
    }
  }

  @Override
  public Issued issue(UUID companyId, UUID itemId, UUID lotId, UUID locationId, BigDecimal qtyPrimary,
      BigDecimal qtySecondary, String sourceType, String sourceId, String reason) {
    Map<String, Object> lot = lotRow(lotId);
    if (!"AVAILABLE".equals(lot.get("status"))) {
      throw new BusinessException("INV_LOT_NOT_AVAILABLE", lot.get("lot_number"), lot.get("status"));
    }
    DualQuantity q = items.checkDualQuantity(itemId, new DualQuantity(qtyPrimary, qtySecondary));
    BigDecimal reservedHere = BigDecimal.ZERO;
    List<Map<String, Object>> reservations = sourceType == null ? List.of() : jdbc.queryForList(
        "SELECT * FROM inventory.reservation WHERE source_type = ? AND source_id = ? AND lot_id = ? AND "
            + "location_id = ? AND status = 'ACTIVE' FOR UPDATE", sourceType, sourceId, lotId, locationId);
    for (Map<String, Object> r : reservations) {
      reservedHere = reservedHere.add(((BigDecimal) r.get("qty_primary"))
          .subtract((BigDecimal) r.get("consumed_primary")));
    }
    if (reservations.isEmpty()) {
      // P2Pr PCI 3: FEFO — no earlier-expiring available lot may be skipped
      LocalDate expiry = lot.get("expiry_date") == null ? null : ((java.sql.Date) lot.get("expiry_date")).toLocalDate();
      boolean earlier = expiry != null && available(companyId, itemId).stream()
          .anyMatch(s -> !s.lotId().equals(lotId) && s.expiryDate() != null && s.expiryDate().isBefore(expiry));
      rules.enforce("INV_FEFO_OVERRIDE", companyId, earlier, lot.get("lot_number"));
    }
    BigDecimal released = reservedHere.min(q.primary());
    remove(itemId, lotId, locationId, q.primary(), q.secondary(), released);
    BigDecimal toConsume = released;
    for (Map<String, Object> r : reservations) {
      if (toConsume.signum() <= 0) {
        break;
      }
      BigDecimal open = ((BigDecimal) r.get("qty_primary")).subtract((BigDecimal) r.get("consumed_primary"));
      BigDecimal c = open.min(toConsume);
      jdbc.update("UPDATE inventory.reservation SET consumed_primary = consumed_primary + ?, status = CASE WHEN "
          + "consumed_primary + ? >= qty_primary THEN 'CONSUMED' ELSE status END WHERE id = ?", c, c, r.get("id"));
      toConsume = toConsume.subtract(c);
    }
    BigDecimal value = valueOut(companyId, itemId, q.primary(), q.secondary());
    UUID movement = movement(companyId, "ISSUE", itemId, lotId, locationId, null, q.primary(), q.secondary(), value,
        sourceType, sourceId, reason, null);
    return new Issued(movement, lotId, q.primary(), q.secondary(), value, stockAccount(companyId, itemId));
  }

  @Override
  public void relocate(UUID companyId, UUID itemId, UUID lotId, UUID fromLocation, UUID toLocation,
      BigDecimal qtyPrimary, BigDecimal qtySecondary, String sourceType, String sourceId) {
    DualQuantity q = items.checkDualQuantity(itemId, new DualQuantity(qtyPrimary, qtySecondary));
    logistics.location(toLocation).filter(l -> !l.blocked())
        .orElseThrow(() -> new BusinessException("INV_LOCATION_UNKNOWN", String.valueOf(toLocation)));
    remove(itemId, lotId, fromLocation, q.primary(), q.secondary(), BigDecimal.ZERO);
    add(companyId, itemId, lotId, toLocation, q.primary(), q.secondary());
    movement(companyId, "RELOCATION", itemId, lotId, fromLocation, toLocation, q.primary(), q.secondary(),
        BigDecimal.ZERO, sourceType, sourceId, null, null);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<LotView> lot(UUID lotId) {
    return jdbc.queryForList("SELECT * FROM inventory.lot WHERE id = ?", lotId).stream().findFirst()
        .map(StockLedger::view);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<LotView> lotByNumber(UUID companyId, UUID itemId, String lotNumber) {
    return jdbc.queryForList("SELECT * FROM inventory.lot WHERE company_id = ? AND item_id = ? AND lot_number = ?",
        companyId, itemId, lotNumber).stream().findFirst().map(StockLedger::view);
  }

  static LotView view(Map<String, Object> l) {
    Object exp = l.get("expiry_date");
    return new LotView((UUID) l.get("id"), (UUID) l.get("company_id"), (UUID) l.get("item_id"),
        (String) l.get("lot_number"), exp == null ? null : ((java.sql.Date) exp).toLocalDate(),
        (String) l.get("status"), (String) l.get("origin_type"), (String) l.get("origin_ref"));
  }

  @Override
  @Transactional(readOnly = true)
  public List<StockLine> stockAt(UUID locationId) {
    return jdbc.queryForList("SELECT b.*, l.lot_number, l.expiry_date, l.status FROM inventory.stock_balance b JOIN "
        + "inventory.lot l ON l.id = b.lot_id WHERE b.location_id = ? AND b.qty_primary > 0 ORDER BY l.expiry_date",
        locationId).stream().map(StockLedger::line).toList();
  }
}
