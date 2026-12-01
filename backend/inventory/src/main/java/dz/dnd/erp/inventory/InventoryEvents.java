package dz.dnd.erp.inventory;

import java.util.UUID;

/** Events of the inventory module (transactional outbox). */
public final class InventoryEvents {

  private InventoryEvents() {
  }

  /** The quality status of a lot changed (blocked lots must leave every allocation). */
  public record LotStatusChanged(UUID companyId, UUID lotId, UUID itemId, String from, String to, String reason) {
  }

  /** Goods entered a receiving location and must be put away (warehouse tasks). */
  public record PutawayRequired(UUID companyId, UUID itemId, UUID lotId, UUID locationId,
      java.math.BigDecimal qtyPrimary,
      java.math.BigDecimal qtySecondary, String sourceType, String sourceId) {
  }

  /** A new lot was created (receipt, production output, slaughter...): quality may open an inspection. */
  public record LotCreated(UUID companyId, UUID lotId, UUID itemId, String lotNumber, String status,
      String originType, String originRef) {
  }
}
