package dz.dnd.erp.production;

import java.util.UUID;

/** Events of the production module. */
public final class ProductionEvents {

  private ProductionEvents() {
  }

  /** A production order was closed financially (yield and variance known). */
  public record OrderClosed(UUID companyId, UUID orderId, String number) {
  }
}
