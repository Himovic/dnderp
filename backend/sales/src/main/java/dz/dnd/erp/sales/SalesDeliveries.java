package dz.dnd.erp.sales;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Delivery notes for the logistics module (trips) and the proof of delivery captured by drivers. */
public interface SalesDeliveries {

  record DeliveryView(UUID id, UUID companyId, String number, String orderNumber, UUID customerId,
      String customerName, String deliveryAddress, String status) {
  }

  /** Shipped delivery notes waiting for their proof of delivery. */
  List<DeliveryView> deliveriesToRoute(UUID companyId);

  Optional<DeliveryView> delivery(UUID deliveryId);

  /** Proof of delivery (O2C PCI 4): signatory and scan of the signed delivery note; the caller is a logistics user. */
  void confirmDelivery(UUID deliveryId, String signedBy, String remarks, String filename, String contentType,
      byte[] scan);
}
