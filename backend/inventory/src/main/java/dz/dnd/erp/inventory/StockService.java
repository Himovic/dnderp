package dz.dnd.erp.inventory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stock API for the warehouse, sales and production modules. Quantities are dual (primary unit + real
 * weight); allocation and issues follow FEFO on available lots only (blocked, quarantined, non-conforming
 * or expired lots are never allocatable). Callers check their own permissions.
 */
public interface StockService {

  record LotView(UUID id, UUID companyId, UUID itemId, String lotNumber, LocalDate expiryDate, String status,
      String originType, String originRef) {
  }

  record StockLine(UUID itemId, UUID lotId, String lotNumber, LocalDate expiryDate, String lotStatus, UUID locationId,
      BigDecimal qtyPrimary, BigDecimal qtySecondary, BigDecimal reservedPrimary) {
    public BigDecimal freePrimary() {
      return qtyPrimary.subtract(reservedPrimary);
    }
  }

  record Allocation(UUID reservationId, UUID lotId, String lotNumber, LocalDate expiryDate, UUID locationId,
      BigDecimal qtyPrimary) {
  }

  record Issued(UUID movementId, UUID lotId, BigDecimal qtyPrimary, BigDecimal qtySecondary, BigDecimal value,
      String stockAccount) {
  }

  /** Receipt of goods into stock (purchase, production output, return): creates or completes the lot. */
  record Receipt(UUID companyId, UUID itemId, String lotNumber, LocalDate expiryDate, LocalDate productionDate,
      UUID locationId, BigDecimal qtyPrimary, BigDecimal qtySecondary, BigDecimal value, String stockAccount,
      String lotStatus, String originType, String originRef, UUID supplierId, String sourceType, String sourceId) {
  }

  /** Allocatable stock of an item in FEFO order (earliest expiry first). */
  List<StockLine> available(UUID companyId, UUID itemId);

  /** Reserves the quantity on the allocatable lots in FEFO order; refuses when the stock is insufficient. */
  List<Allocation> reserve(UUID companyId, UUID itemId, BigDecimal qtyPrimary, String sourceType, String sourceId);

  /** Reserves a quantity of the lots held at one location (cross-docking from the receiving dock). */
  List<Allocation> reserveAt(UUID companyId, UUID itemId, UUID locationId, BigDecimal qtyPrimary, String sourceType,
      String sourceId);

  void cancelReservations(String sourceType, String sourceId);

  /**
   * Issues a quantity of a lot from a location. The lot must be the reserved one for the source or the
   * FEFO one (rule INV_FEFO_OVERRIDE); the real weight is mandatory for catch-weight items.
   */
  Issued issue(UUID companyId, UUID itemId, UUID lotId, UUID locationId, BigDecimal qtyPrimary,
      BigDecimal qtySecondary, String sourceType, String sourceId, String reason);

  UUID receive(Receipt receipt);

  void relocate(UUID companyId, UUID itemId, UUID lotId, UUID fromLocation, UUID toLocation, BigDecimal qtyPrimary,
      BigDecimal qtySecondary, String sourceType, String sourceId);

  Optional<LotView> lot(UUID lotId);

  Optional<LotView> lotByNumber(UUID companyId, UUID itemId, String lotNumber);

  List<StockLine> stockAt(UUID locationId);
}
