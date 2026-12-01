package dz.dnd.erp.inventory.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Stock positions, movement journal, valuation; manual issues to a cost centre and relocations. */
@Service
@Transactional
public class InventoryQueries {

  private final JdbcTemplate jdbc;
  private final StockLedger stock;
  private final LogisticsDirectory logistics;
  private final Ledger ledger;
  private final AccessControl access;
  private final AuditTrail audit;

  InventoryQueries(JdbcTemplate jdbc, StockLedger stock, LogisticsDirectory logistics, Ledger ledger,
      AccessControl access, AuditTrail audit) {
    this.jdbc = jdbc;
    this.stock = stock;
    this.logistics = logistics;
    this.ledger = ledger;
    this.access = access;
    this.audit = audit;
  }

  private static PageResponse<Map<String, Object>> page(JdbcTemplate jdbc, String select, String from,
      String order, Object[] args, int page, int size) {
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) " + from, Long.class, args);
    Object[] paged = Arrays.copyOf(args, args.length + 2);
    paged[args.length] = s;
    paged[args.length + 1] = (long) p * s;
    return new PageResponse<>(jdbc.queryForList(select + " " + from + " " + order + " LIMIT ? OFFSET ?", paged), p, s,
        total, (int) ((total + s - 1) / s));
  }

  private List<Map<String, Object>> withLocationCodes(List<Map<String, Object>> rows) {
    return stock.describe(rows);
  }


  @Transactional(readOnly = true)
  public void requireRead() {
    access.require("inventory:movement:read");
  }

  /** Location of the company by its scanned/typed code. */
  @Transactional(readOnly = true)
  public LogisticsDirectory.LocationView locationByCode(UUID companyId, String code) {
    access.require("inventory:movement:read");
    return logistics.locationByCode(companyId, code == null ? "" : code.trim())
        .orElseThrow(() -> new BusinessException("INV_LOCATION_UNKNOWN", code));
  }

  /** Stock by item × lot × location; optional filters item, warehouse, location. */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> stock(UUID companyId, UUID itemId, UUID warehouseId, UUID locationId,
      int page, int size) {
    access.require("inventory:movement:read");
    List<UUID> locations = warehouseId == null ? List.of() : logistics.locationsOfWarehouse(warehouseId).stream()
        .map(LogisticsDirectory.LocationView::id).toList();
    if (warehouseId != null && locations.isEmpty()) {
      return new PageResponse<>(List.of(), 0, size, 0, 0);
    }
    String inLocations = locations.isEmpty() ? "" : " AND b.location_id = ANY(?)";
    List<Object> args = new ArrayList<>(List.of(companyId, itemId == null ? "" : itemId.toString(),
        locationId == null ? "" : locationId.toString()));
    if (!locations.isEmpty()) {
      args.add(locations.toArray(new UUID[0]));
    }
    String from = "FROM inventory.stock_balance b JOIN inventory.lot l ON l.id = b.lot_id WHERE b.company_id = ? "
        + "AND b.qty_primary > 0 AND (? = '' OR CAST(b.item_id AS TEXT) = ?) "
        + "AND (? = '' OR CAST(b.location_id AS TEXT) = ?)" + inLocations;
    PageResponse<Map<String, Object>> p = page(jdbc, "SELECT b.*, l.lot_number, l.expiry_date, l.status AS lot_status, "
        + "b.qty_primary - b.reserved_primary AS free_primary", from, "ORDER BY l.expiry_date NULLS LAST, b.item_id",
        duplicate(args), page, size);
    return new PageResponse<>(withLocationCodes(p.content()), p.page(), p.size(), p.totalElements(), p.totalPages());
  }

  /** Each nullable text filter is bound twice (IS EMPTY test, then comparison). */
  private static Object[] duplicate(List<Object> args) {
    List<Object> out = new ArrayList<>();
    out.add(args.get(0));
    out.add(args.get(1));
    out.add(args.get(1));
    out.add(args.get(2));
    out.add(args.get(2));
    out.addAll(args.subList(3, args.size()));
    return out.toArray();
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> movements(UUID companyId, UUID itemId, String type, int page, int size) {
    access.require("inventory:movement:read");
    String item = itemId == null ? "" : itemId.toString();
    String t = type == null ? "" : type;
    PageResponse<Map<String, Object>> p = page(jdbc, "SELECT m.*, l.lot_number", "FROM inventory.movement m LEFT JOIN "
        + "inventory.lot l ON l.id = m.lot_id WHERE m.company_id = ? AND (? = '' OR CAST(m.item_id AS TEXT) = ?) AND "
        + "(? = '' OR m.movement_type = ?)", "ORDER BY m.created_at DESC", new Object[] {companyId, item, item, t, t},
        page, size);
    return new PageResponse<>(withLocationCodes(p.content()), p.page(), p.size(), p.totalElements(), p.totalPages());
  }

  /** Valuation at weighted average cost per item, with the total per stock account. */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> valuation(UUID companyId, int page, int size) {
    access.require("inventory:valuation:read");
    PageResponse<Map<String, Object>> p = page(jdbc, "SELECT c.item_id, c.basis, c.quantity, c.value, "
        + "c.stock_account, CASE WHEN c.quantity > 0 THEN "
        + "round(c.value / c.quantity, 4) ELSE 0 END AS unit_cost, (SELECT coalesce(sum(qty_primary), 0) FROM "
        + "inventory.stock_balance b WHERE b.company_id = c.company_id AND b.item_id = c.item_id) AS qty_primary",
        "FROM inventory.item_cost c WHERE c.company_id = ? AND (c.quantity <> 0 OR c.value <> 0)",
        "ORDER BY c.value DESC", new Object[] {companyId}, page, size);
    return new PageResponse<>(stock.describe(p.content()), p.page(), p.size(), p.totalElements(), p.totalPages());
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> valuationByAccount(UUID companyId) {
    access.require("inventory:valuation:read");
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> r : jdbc.queryForList("SELECT stock_account, sum(value) AS value FROM inventory.item_cost "
        + "WHERE company_id = ? GROUP BY stock_account ORDER BY stock_account", companyId)) {
      Map<String, Object> m = new LinkedHashMap<>(r);
      BigDecimal books = ledger.balance(companyId, (String) r.get("stock_account"), LocalDate.of(1900, 1, 1),
          LocalDate.now());
      m.put("ledger", books);
      m.put("difference", ((BigDecimal) r.get("value")).subtract(books));
      out.add(m);
    }
    return out;
  }

  /** Manual issue of a lot to a cost centre (consumption), posted with the STOCK_CONSUMPTION scheme. */
  public Map<String, Object> issueToCostCenter(UUID companyId, UUID itemId, UUID lotId, UUID locationId,
      BigDecimal qtyPrimary, BigDecimal qtySecondary, String expenseAccount, String costCenter, String reason) {
    access.require("inventory:movement:create");
    if (expenseAccount == null || expenseAccount.isBlank()) {
      throw new BusinessException("INV_EXPENSE_ACCOUNT_REQUIRED");
    }
    ledger.requireAnalyticValue(companyId, "CC", costCenter);
    var issued = stock.issue(companyId, itemId, lotId, locationId, qtyPrimary, qtySecondary, "CostCenter", costCenter,
        reason);
    if (issued.value().signum() > 0) {
      ledger.post(new Ledger.PostingRequest(companyId, "STOCK_CONSUMPTION", LocalDate.now(), costCenter,
          "Consommation " + costCenter, null, null, Map.of("value", issued.value()),
          Map.of("expenseAccount", expenseAccount, "stockAccount", issued.stockAccount()), StockLedger.cc(costCenter),
          "inventory", "Issue", issued.movementId().toString()));
    }
    audit.record("inventory", "Movement", issued.movementId().toString(), "ISSUE", null,
        Map.of("qty", issued.qtyPrimary().toPlainString(), "value", issued.value().toPlainString()), reason, companyId);
    return Map.of("movementId", issued.movementId(), "value", issued.value());
  }

  public void relocate(UUID companyId, UUID itemId, UUID lotId, UUID from, UUID to, BigDecimal qtyPrimary,
      BigDecimal qtySecondary) {
    access.require("inventory:movement:create");
    stock.relocate(companyId, itemId, lotId, from, to, qtyPrimary, qtySecondary, "Manual", null);
  }
}
