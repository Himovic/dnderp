package dz.dnd.erp.warehouse;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Events of the warehouse module. */
public final class WarehouseEvents {

  private WarehouseEvents() {
  }

  public record ShippedLine(UUID itemId, UUID lotId, String lotNumber, BigDecimal qtyPrimary, BigDecimal qtySecondary,
      BigDecimal value, String stockAccount, String sscc) {
  }

  /** A controlled pick list left the warehouse; the stock was issued and its cost posted. */
  public record Shipped(UUID companyId, UUID pickListId, String number, String sourceType, String sourceId,
      List<ShippedLine> lines) {
    public Shipped {
      lines = List.copyOf(lines);
    }
  }
}
