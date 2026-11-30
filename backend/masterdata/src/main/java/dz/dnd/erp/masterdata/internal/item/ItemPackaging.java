package dz.dnd.erp.masterdata.internal.item;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

/** Packaging level: piece → carton → pallet ({@code quantityPerParent} units of the previous level). */
@Embeddable
public class ItemPackaging {

  @Column(name = "level_no", nullable = false)
  private int levelNo;
  @Column(nullable = false)
  private String name;
  @Column(name = "quantity_per_parent", nullable = false, precision = 18, scale = 3)
  private BigDecimal quantityPerParent;
  @Column(nullable = false)
  private String uom;
  private String gtin;

  protected ItemPackaging() {
  }

  public ItemPackaging(int levelNo, String name, BigDecimal quantityPerParent, String uom, String gtin) {
    this.levelNo = levelNo;
    this.name = name;
    this.quantityPerParent = quantityPerParent;
    this.uom = uom;
    this.gtin = gtin;
  }

  public int getLevelNo() {
    return levelNo;
  }

  public String getName() {
    return name;
  }

  public BigDecimal getQuantityPerParent() {
    return quantityPerParent;
  }

  public String getUom() {
    return uom;
  }

  public String getGtin() {
    return gtin;
  }
}
