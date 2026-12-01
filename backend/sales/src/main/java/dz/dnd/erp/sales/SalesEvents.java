package dz.dnd.erp.sales;

import java.math.BigDecimal;
import java.util.UUID;

/** Events of the sales module. */
public final class SalesEvents {

  private SalesEvents() {
  }

  /** A delivery note was created from a shipment: logistics plans it on a trip. */
  public record DeliveryCreated(UUID companyId, UUID deliveryId, String number, UUID orderId, UUID customerId) {
  }

  /** A customer invoice was posted. */
  public record InvoicePosted(UUID companyId, UUID invoiceId, String number, UUID customerId, BigDecimal gross) {
  }
}
