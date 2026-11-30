package dz.dnd.erp.purchasing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read API on purchase orders and supplier invoices for other modules (import files, supplier portal).
 * No permission check: callers enforce their own access rules (e.g. the portal restricts to one supplier).
 */
public interface PurchaseOrders {

  record OrderLineView(UUID id, int lineNo, UUID itemId, String description, BigDecimal qtyPrimary,
      BigDecimal qtySecondary, BigDecimal unitPrice, String priceBasis, BigDecimal receivedPrimary,
      BigDecimal receivedSecondary, BigDecimal receivedValue, String receiptAccount) {
  }

  record OrderView(UUID id, UUID companyId, String number, UUID supplierId, String currency, LocalDate orderDate,
      LocalDate expectedDate, String status, BigDecimal totalNet, String costCenter, boolean supplierConfirmed,
      List<OrderLineView> lines) {
    public OrderView {
      lines = List.copyOf(lines);
    }
  }

  record InvoiceView(UUID id, String number, String kind, String supplierNumber, UUID orderId, LocalDate invoiceDate,
      LocalDate dueDate, BigDecimal gross, String status, String matchStatus) {
  }

  Optional<OrderView> find(UUID orderId);

  /** Orders of one supplier, most recent first (server-side pagination). */
  List<OrderView> ordersOfSupplier(UUID companyId, UUID supplierId, int page, int size);

  long countOrdersOfSupplier(UUID companyId, UUID supplierId);

  List<InvoiceView> invoicesOfSupplier(UUID companyId, UUID supplierId, int page, int size);

  /** Records the supplier's confirmation of an order (portal). */
  void confirmBySupplier(UUID orderId, UUID supplierId);
}
