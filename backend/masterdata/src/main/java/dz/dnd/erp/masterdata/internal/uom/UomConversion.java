package dz.dnd.erp.masterdata.internal.uom;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** 1 {@code fromUom} = {@code factor} {@code toUom} (global, or for one item when {@code itemId} is set). */
@Entity
@Table(schema = "masterdata", name = "uom_conversion")
public class UomConversion extends AuditableEntity {

  @Column(name = "from_uom", nullable = false)
  private String fromUom;
  @Column(name = "to_uom", nullable = false)
  private String toUom;
  @Column(nullable = false, precision = 24, scale = 10)
  private BigDecimal factor;
  @Column(name = "item_id")
  private UUID itemId;

  protected UomConversion() {
  }

  public UomConversion(String fromUom, String toUom, BigDecimal factor, UUID itemId) {
    this.fromUom = fromUom;
    this.toUom = toUom;
    this.factor = factor;
    this.itemId = itemId;
  }

  public void setFactor(BigDecimal factor) {
    this.factor = factor;
  }

  public String getFromUom() {
    return fromUom;
  }

  public String getToUom() {
    return toUom;
  }

  public BigDecimal getFactor() {
    return factor;
  }

  public UUID getItemId() {
    return itemId;
  }
}
