package dz.dnd.erp.inventory.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.masterdata.DualQuantity;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inter-site transfers (SCE-013): created, shipped (FEFO picking from the origin warehouse, goods in transit),
 * received at the destination; a shortage on receipt is a transit loss posted with its reason.
 */
@Service
@Transactional
public class TransferService {

  public record TransferLine(UUID itemId, BigDecimal qtyPrimary) {
  }

  public record ReceivedLine(UUID lineId, BigDecimal qtyPrimary, BigDecimal qtySecondary) {
  }

  private final JdbcTemplate jdbc;
  private final StockLedger stock;
  private final ItemCatalog items;
  private final LogisticsDirectory logistics;
  private final Ledger ledger;
  private final AccessControl access;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final SegregationOfDuties sod;

  TransferService(JdbcTemplate jdbc, StockLedger stock, ItemCatalog items, LogisticsDirectory logistics, Ledger ledger,
      AccessControl access, NumberingService numbering, AuditTrail audit, SegregationOfDuties sod) {
    this.sod = sod;
    this.jdbc = jdbc;
    this.stock = stock;
    this.items = items;
    this.logistics = logistics;
    this.ledger = ledger;
    this.access = access;
    this.numbering = numbering;
    this.audit = audit;
  }

  private Map<String, Object> transfer(UUID id) {
    return jdbc.queryForList("SELECT * FROM inventory.transfer WHERE id = ? FOR UPDATE", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Transfer", id));
  }

  public UUID create(UUID companyId, UUID fromWarehouse, UUID toLocation, String vehicle, List<TransferLine> lines) {
    access.require("inventory:transfer:create");
    LogisticsDirectory.LocationView dest = logistics.location(toLocation)
        .orElseThrow(() -> new BusinessException("INV_LOCATION_UNKNOWN", String.valueOf(toLocation)));
    if (dest.warehouseId().equals(fromWarehouse)) {
      throw new BusinessException("INV_TRANSFER_SAME_WAREHOUSE");
    }
    if (lines == null || lines.isEmpty()) {
      throw new BusinessException("INV_LINES_REQUIRED");
    }
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "STOCK_TRANSFER", LocalDate.now());
    jdbc.update("INSERT INTO inventory.transfer (id, company_id, number, from_warehouse, to_location, vehicle, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number, fromWarehouse, toLocation,
        vehicle, stock.me(), Timestamp.from(Instant.now()));
    for (TransferLine l : lines) {
      items.requireUsable(l.itemId());
      jdbc.update("INSERT INTO inventory.transfer_line (id, transfer_id, item_id, qty_primary) VALUES (?, ?, ?, ?)",
          UUID.randomUUID(), id, l.itemId(), l.qtyPrimary());
    }
    audit.record("inventory", "Transfer", number, "CREATE", null, Map.of("lines", lines.size()), null, companyId);
    return id;
  }

  /** Ships the transfer: each line is picked FEFO in the origin warehouse; goods are then in transit. */
  public Map<String, Object> ship(UUID transferId) {
    access.require("inventory:transfer:update");
    Map<String, Object> t = transfer(transferId);
    if (!"DRAFT".equals(t.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_TRANSFER_STATUS_INVALID", t.get("number"), t.get("status"));
    }
    UUID company = (UUID) t.get("company_id");
    UUID warehouse = (UUID) t.get("from_warehouse");
    List<Map<String, Object>> lines = jdbc.queryForList("SELECT * FROM inventory.transfer_line WHERE transfer_id = ?",
        transferId);
    for (Map<String, Object> l : lines) {
      UUID itemId = (UUID) l.get("item_id");
      BigDecimal remaining = (BigDecimal) l.get("qty_primary");
      boolean first = true;
      for (dz.dnd.erp.inventory.StockService.StockLine s : stock.available(company, itemId)) {
        if (remaining.signum() <= 0) {
          break;
        }
        boolean inWarehouse = logistics.location(s.locationId()).map(v -> v.warehouseId().equals(warehouse))
            .orElse(false);
        if (!inWarehouse) {
          continue;
        }
        BigDecimal take = s.freePrimary().min(remaining);
        BigDecimal weight = s.qtyPrimary().signum() == 0 ? null : s.qtySecondary().multiply(take)
            .divide(s.qtyPrimary(), 3, java.math.RoundingMode.HALF_UP);
        DualQuantity q = items.checkDualQuantity(itemId, new DualQuantity(take, weight));
        stock.remove(itemId, s.lotId(), s.locationId(), q.primary(), q.secondary(), BigDecimal.ZERO);
        stock.movement(company, "TRANSFER_OUT", itemId, s.lotId(), s.locationId(), null, q.primary(), q.secondary(),
            BigDecimal.ZERO, "Transfer", transferId.toString(), null, null);
        UUID lineId = (UUID) l.get("id");
        if (!first) {
          lineId = UUID.randomUUID();
          jdbc.update("INSERT INTO inventory.transfer_line (id, transfer_id, item_id, qty_primary) VALUES (?, ?, ?, ?)",
              lineId, transferId, itemId, q.primary());
        }
        jdbc.update("UPDATE inventory.transfer_line SET lot_id = ?, from_location = ?, shipped_primary = ?, "
            + "shipped_secondary = ?, qty_primary = CASE WHEN ? THEN qty_primary ELSE ? END WHERE id = ?", s.lotId(),
            s.locationId(), q.primary(), q.secondary() == null ? BigDecimal.ZERO : q.secondary(), first, q.primary(),
            lineId);
        first = false;
        remaining = remaining.subtract(take);
      }
      if (remaining.signum() > 0) {
        throw new BusinessException("INV_STOCK_INSUFFICIENT", ((BigDecimal) l.get("qty_primary")).subtract(remaining)
            .toPlainString(), ((BigDecimal) l.get("qty_primary")).toPlainString());
      }
    }
    jdbc.update("UPDATE inventory.transfer SET status = 'IN_TRANSIT', shipped_by = ?, shipped_at = ? WHERE id = ?",
        stock.me(), Timestamp.from(Instant.now()), transferId);
    audit.record("inventory", "Transfer", (String) t.get("number"), "SHIP", Map.of("status", "DRAFT"),
        Map.of("status", "IN_TRANSIT"), null, company);
    return get(transferId);
  }

  /** Receipt at destination; a shortage is a transit loss (reason mandatory, posted). */
  public Map<String, Object> receive(UUID transferId, List<ReceivedLine> received, String costCenter,
      String reason) {
    access.require("inventory:transfer:update");
    Map<String, Object> t = transfer(transferId);
    if (!"IN_TRANSIT".equals(t.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_TRANSFER_STATUS_INVALID", t.get("number"), t.get("status"));
    }
    sod.assertDistinct("INV_TRANSFER_RECEIPT", (String) t.get("shipped_by"), stock.me());
    UUID company = (UUID) t.get("company_id");
    UUID dest = (UUID) t.get("to_location");
    Map<UUID, ReceivedLine> byLine = new LinkedHashMap<>();
    if (received != null) {
      received.forEach(r -> byLine.put(r.lineId(), r));
    }
    BigDecimal loss = BigDecimal.ZERO;
    String account = null;
    for (Map<String, Object> l : jdbc.queryForList("SELECT * FROM inventory.transfer_line WHERE transfer_id = ? AND "
        + "lot_id IS NOT NULL", transferId)) {
      UUID itemId = (UUID) l.get("item_id");
      BigDecimal shippedP = (BigDecimal) l.get("shipped_primary");
      BigDecimal shippedS = (BigDecimal) l.get("shipped_secondary");
      ReceivedLine r = byLine.get((UUID) l.get("id"));
      BigDecimal recP = r == null ? shippedP : r.qtyPrimary();
      BigDecimal recS = r == null ? shippedS : r.qtySecondary() == null ? shippedS : r.qtySecondary();
      if (recP.compareTo(shippedP) > 0) {
        throw new BusinessException("INV_TRANSFER_OVER_RECEIPT", l.get("id"));
      }
      if (recP.signum() > 0) {
        stock.add(company, itemId, (UUID) l.get("lot_id"), dest, recP, recS);
        stock.movement(company, "TRANSFER_IN", itemId, (UUID) l.get("lot_id"), null, dest, recP, recS, BigDecimal.ZERO,
            "Transfer", transferId.toString(), null, null);
      }
      if (recP.compareTo(shippedP) < 0) {
        if (reason == null || reason.trim().length() < 10) {
          throw new BusinessException("INV_TRANSIT_LOSS_REASON_REQUIRED");
        }
        BigDecimal lostP = shippedP.subtract(recP);
        BigDecimal lostS = shippedS.subtract(recS).max(BigDecimal.ZERO);
        BigDecimal v = stock.valueOut(company, itemId, lostP, lostS);
        stock.movement(company, "ADJUSTMENT", itemId, (UUID) l.get("lot_id"), null, null, lostP.negate(),
            lostS.negate(), v.negate(), "Transfer", transferId.toString(), "Perte en transit : " + reason, null);
        loss = loss.add(v);
        account = stock.stockAccount(company, itemId);
      }
      jdbc.update("UPDATE inventory.transfer_line SET received_primary = ?, received_secondary = ? WHERE id = ?", recP,
          recS, l.get("id"));
    }
    if (loss.signum() > 0) {
      ledger.post(new Ledger.PostingRequest(company, "INVENTORY_ADJUSTMENT", LocalDate.now(), (String) t.get("number"),
          "Perte en transit " + t.get("number"), null, null, Map.of("loss", loss), Map.of("stockAccount", account),
          StockLedger.cc(costCenter), "inventory", "TransferLoss", transferId.toString()));
    }
    jdbc.update("UPDATE inventory.transfer SET status = 'RECEIVED', received_by = ?, received_at = ? WHERE id = ?",
        stock.me(), Timestamp.from(Instant.now()), transferId);
    audit.record("inventory", "Transfer", (String) t.get("number"), "RECEIVE", Map.of("status", "IN_TRANSIT"),
        Map.of("status", "RECEIVED", "loss", loss.toPlainString()), reason, company);
    return get(transferId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID transferId) {
    access.require("inventory:transfer:read");
    Map<String, Object> t = new LinkedHashMap<>(jdbc.queryForMap("SELECT * FROM inventory.transfer WHERE id = ?",
        transferId));
    t.put("lines", stock.describe(jdbc.queryForList("SELECT tl.*, l.lot_number FROM inventory.transfer_line tl LEFT "
        + "JOIN inventory.lot l ON l.id = tl.lot_id WHERE tl.transfer_id = ?", transferId)));
    logistics.location((UUID) t.get("to_location")).ifPresent(v -> t.put("to_location_code", v.code()));
    logistics.warehouse((UUID) t.get("from_warehouse")).ifPresent(w -> t.put("from_warehouse_code", w.code()));
    return t;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, int page, int size) {
    access.require("inventory:transfer:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM inventory.transfer WHERE company_id = ?", Long.class,
        companyId);
    return new PageResponse<>(jdbc.queryForList("SELECT * FROM inventory.transfer WHERE company_id = ? ORDER BY "
        + "created_at DESC LIMIT ? OFFSET ?", companyId, s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }
}
