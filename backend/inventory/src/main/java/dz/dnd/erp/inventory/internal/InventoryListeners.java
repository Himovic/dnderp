package dz.dnd.erp.inventory.internal;

import dz.dnd.erp.importtransit.ImportEvents;
import dz.dnd.erp.inventory.InventoryEvents;
import dz.dnd.erp.inventory.LotReleaseGuard;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.purchasing.PurchasingEvents;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Physical stock from purchasing and import events, in the same transaction as the source document so that the
 * stock value always equals the posted receipt value (closing control INV_STOCK_EQUALS_LEDGER).
 */
@Component
class InventoryListeners {

  private final List<LotReleaseGuard> guards;

  static final String RECEIPT_LINE = "ReceiptLine";

  private final StockLedger stock;
  private final JdbcTemplate jdbc;
  private final ApplicationEventPublisher events;

  InventoryListeners(StockLedger stock, JdbcTemplate jdbc, ApplicationEventPublisher events,
      List<LotReleaseGuard> guards) {
    this.guards = List.copyOf(guards);
    this.stock = stock;
    this.jdbc = jdbc;
    this.events = events;
  }

  @EventListener
  void on(PurchasingEvents.GoodsReceived e) {
    for (PurchasingEvents.ReceivedLine l : e.lines()) {
      stock.receive(new StockService.Receipt(e.companyId(), l.itemId(), l.lotNumber(), l.expiryDate(), null,
          l.locationId(), l.qtyPrimary(), l.qtySecondary(), l.value(), l.stockAccount(),
          "QUARANTINE".equals(l.qualityStatus()) ? "QUARANTINE" : "AVAILABLE", "PURCHASE", e.receiptNumber(),
          e.supplierId(), RECEIPT_LINE, l.receiptLineId().toString()));
    }
  }

  /** Accepted: the lot becomes available and must be put away; rejected: the goods leave the stock (return). */
  @EventListener
  void on(PurchasingEvents.ReceiptQualityDecided e) {
    List<Map<String, Object>> receipts = jdbc.queryForList("SELECT * FROM inventory.movement WHERE source_type = ? "
        + "AND source_id = ? AND movement_type = 'RECEIPT'", RECEIPT_LINE, e.receiptLineId().toString());
    for (Map<String, Object> m : receipts) {
      UUID lot = (UUID) m.get("lot_id");
      UUID location = (UUID) m.get("to_location");
      BigDecimal p = (BigDecimal) m.get("qty_primary");
      BigDecimal s = (BigDecimal) m.get("qty_secondary");
      if (e.accepted()) {
        Map<String, Object> l = stock.lotRow(lot);
        for (LotReleaseGuard guard : guards) {
          guard.beforeRelease(e.companyId(), lot, (String) l.get("lot_number"));
        }
        if ("QUARANTINE".equals(l.get("status"))) {
          jdbc.update("UPDATE inventory.lot SET status = 'AVAILABLE', status_reason = ?, version = version + 1 WHERE "
              + "id = ?", "Décision qualité réception", lot);
          stock.movement(e.companyId(), "STATUS", e.itemId(), lot, null, null, BigDecimal.ZERO, null, BigDecimal.ZERO,
              RECEIPT_LINE, e.receiptLineId().toString(), "QUARANTINE → AVAILABLE", null);
          events.publishEvent(new InventoryEvents.LotStatusChanged(e.companyId(), lot, e.itemId(), "QUARANTINE",
              "AVAILABLE", "Décision qualité réception"));
        }
        events.publishEvent(new InventoryEvents.PutawayRequired(e.companyId(), e.itemId(), lot, location, p, s,
            RECEIPT_LINE, e.receiptLineId().toString()));
      } else {
        BigDecimal value = (BigDecimal) m.get("value");
        stock.remove(e.itemId(), lot, location, p, s, BigDecimal.ZERO);
        stock.valueRemove(e.companyId(), e.itemId(), p, s, value);
        stock.movement(e.companyId(), "RETURN", e.itemId(), lot, location, null, p, s, value, RECEIPT_LINE,
            e.receiptLineId().toString(), "Rejet qualité — retour fournisseur", null);
      }
    }
  }

  /** Landed costs of an import file are capitalised in the average cost of the received items. */
  @EventListener
  void on(ImportEvents.LandedCostsAllocated e) {
    for (ImportEvents.LandedLine l : e.lines()) {
      if (l.landedCosts() == null || l.landedCosts().signum() == 0) {
        continue;
      }
      stock.revalue(e.companyId(), l.itemId(), l.landedCosts());
      stock.movement(e.companyId(), "REVALUATION", l.itemId(), null, null, null, BigDecimal.ZERO, null, l.landedCosts(),
          "ImportFile", e.importFileId().toString(), "Frais d’approche", null);
    }
  }
}
