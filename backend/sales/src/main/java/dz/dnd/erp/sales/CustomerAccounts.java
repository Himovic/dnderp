package dz.dnd.erp.sales;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Read API on a customer's orders, deliveries and invoices (customer portal); callers filter by customer. */
public interface CustomerAccounts {

  record OrderSummary(UUID id, String number, LocalDate orderDate, String status, String customerReference,
      BigDecimal gross) {
  }

  record InvoiceSummary(UUID id, String number, LocalDate invoiceDate, LocalDate dueDate, BigDecimal gross,
      BigDecimal open, String status) {
  }

  record CatalogueItem(UUID itemId, String code, String name, String unit, BigDecimal unitPrice, String priceBasis) {
  }

  /** Items the customer can order, at the price applicable to the customer today. */
  List<CatalogueItem> catalogue(UUID companyId, UUID customerId);

  List<OrderSummary> ordersOf(UUID companyId, UUID customerId, int page, int size);

  long countOrdersOf(UUID companyId, UUID customerId);

  Optional<UUID> customerOfOrder(UUID orderId);

  List<InvoiceSummary> invoicesOf(UUID companyId, UUID customerId);
}
