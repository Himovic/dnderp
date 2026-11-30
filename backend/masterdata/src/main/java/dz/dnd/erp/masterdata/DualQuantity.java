package dz.dnd.erp.masterdata;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Dual unit of measure carried by every stock line: {@code primary} in the item's stock unit (pieces,
 * parcels) and {@code secondary} as the real weight in kg. Both scale 3, never floating point.
 */
public record DualQuantity(BigDecimal primary, BigDecimal secondary) {

  public DualQuantity {
    primary = primary == null ? BigDecimal.ZERO.setScale(3) : primary.setScale(3, RoundingMode.HALF_UP);
    secondary = secondary == null ? null : secondary.setScale(3, RoundingMode.HALF_UP);
  }

  public static DualQuantity of(String primary, String secondary) {
    return new DualQuantity(new BigDecimal(primary), secondary == null ? null : new BigDecimal(secondary));
  }

  public DualQuantity plus(DualQuantity other) {
    return new DualQuantity(primary.add(other.primary),
        secondary == null || other.secondary == null ? null : secondary.add(other.secondary));
  }

  public DualQuantity negate() {
    return new DualQuantity(primary.negate(), secondary == null ? null : secondary.negate());
  }
}
