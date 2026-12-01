package dz.dnd.erp.sales;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Sales order API for the customer portal and the CRM: orders created here go through the same price,
 * discount and credit controls as those entered by the sales administration.
 */
public interface SalesOrders {

  record OrderLine(UUID itemId, BigDecimal qtyPrimary, BigDecimal qtySecondary, BigDecimal unitPrice,
      BigDecimal discountPct) {
  }

  record OrderRequest(UUID customerId, String channel, String customerReference, java.time.LocalDate requestedDate,
      String deliveryAddress, String costCenter, List<OrderLine> lines) {
  }

  /** Creates the order (draft) without permission check: the caller checks its own access. */
  UUID createOrder(UUID companyId, OrderRequest request);

  /** Submits the order to the discount and credit controls (and allocation when they pass); returns the status. */
  String submitOrder(UUID orderId);

  /** Price of the list in force and its basis (PRIMARY: per unit, SECONDARY: per kg of real weight). */
  record UnitPrice(BigDecimal unitPrice, String priceBasis) {
  }

  java.util.Optional<UnitPrice> unitPrice(UUID companyId, UUID customerId, UUID itemId, java.time.LocalDate date);

  /** Quantity (primary unit) of confirmed orders still to deliver for an item, requested up to a date. */
  BigDecimal openDemand(UUID companyId, UUID itemId, java.time.LocalDate until);

  /** Unit price applicable to a customer for an item on a date (price list resolution). */
  java.util.Optional<BigDecimal> priceOf(UUID companyId, UUID customerId, UUID itemId, java.time.LocalDate date);
}
