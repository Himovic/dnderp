package dz.dnd.erp.importtransit;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Events of the import module (transactional outbox). */
public final class ImportEvents {

  private ImportEvents() {
  }

  /** Landed cost of a received order line: order value plus allocated costs, per stock unit. */
  public record LandedLine(UUID purchaseOrderLineId, UUID itemId, BigDecimal receivedPrimary, BigDecimal orderValue,
      BigDecimal landedCosts, BigDecimal unitLandedCost) {
  }

  /** An import file was closed: landed costs are capitalised (inventory revalues the received lots). */
  public record LandedCostsAllocated(UUID companyId, UUID importFileId, UUID purchaseOrderId, List<LandedLine> lines) {
    public LandedCostsAllocated {
      lines = List.copyOf(lines);
    }
  }
}
