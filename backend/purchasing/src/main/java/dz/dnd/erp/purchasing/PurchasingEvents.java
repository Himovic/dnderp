package dz.dnd.erp.purchasing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Events published by purchasing (transactional outbox); inventory creates the physical stock. */
public final class PurchasingEvents {

  private PurchasingEvents() {
  }

  /** A received line: quantities in the stock unit and real weight, quality status and value at PO price. */
  public record ReceivedLine(UUID receiptLineId, UUID itemId, BigDecimal qtyPrimary, BigDecimal qtySecondary,
      String lotNumber, LocalDate expiryDate, UUID locationId, String qualityStatus, BigDecimal value,
      String stockAccount) {
  }

  /** A goods receipt was validated. */
  public record GoodsReceived(UUID companyId, UUID receiptId, String receiptNumber, UUID purchaseOrderId,
      UUID supplierId, List<ReceivedLine> lines) {
    public GoodsReceived {
      lines = List.copyOf(lines);
    }
  }

  /** The quality decision on a quarantined receipt line (accepted or rejected). */
  public record ReceiptQualityDecided(UUID companyId, UUID receiptLineId, UUID itemId, boolean accepted) {
  }

  /** A supplier invoice obtained its BAP (bon à payer) and was posted. */
  public record InvoiceApproved(UUID companyId, UUID invoiceId, String number, UUID supplierId, BigDecimal gross,
      String entryNumber) {
  }
}
