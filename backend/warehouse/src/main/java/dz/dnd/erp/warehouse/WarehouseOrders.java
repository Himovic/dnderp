package dz.dnd.erp.warehouse;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Warehouse API for sales, logistics and production: a pick list reserves the stock in FEFO order (or, for
 * cross-docking, the goods waiting on the receiving dock), is picked by scan, controlled by another user and
 * shipped ({@link WarehouseEvents.Shipped}). The allocation is a system operation (O2C PCI 2): callers check their
 * own permissions; no user reserves stock by hand.
 */
public interface WarehouseOrders {

  record PickRequestLine(UUID itemId, BigDecimal qtyPrimary) {
  }

  UUID createPickList(UUID companyId, String sourceType, String sourceId, String customerRef, UUID dockLocation,
      List<PickRequestLine> lines);

  UUID crossDock(UUID companyId, UUID receivingLocation, String sourceType, String sourceId, String customerRef,
      List<PickRequestLine> lines);

  void cancel(UUID pickListId);
}
