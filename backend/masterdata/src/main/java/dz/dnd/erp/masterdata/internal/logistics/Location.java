package dz.dnd.erp.masterdata.internal.logistics;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** Storage location addressed aisle / bay / level, with capacities. */
@Entity
@Table(schema = "masterdata", name = "location")
public class Location extends AuditableEntity {

  @Column(name = "zone_id", nullable = false)
  private UUID zoneId;
  @Column(nullable = false)
  private String code;
  private String aisle;
  private String bay;
  @Column(name = "level_code")
  private String level;
  @Column(name = "capacity_pallets")
  private Integer capacityPallets;
  @Column(name = "capacity_kg", precision = 18, scale = 3)
  private BigDecimal capacityKg;
  @Column(name = "capacity_m3", precision = 18, scale = 3)
  private BigDecimal capacityM3;
  @Column(nullable = false)
  private boolean active = true;
  @Column(nullable = false)
  private boolean blocked;

  protected Location() {
  }

  public Location(UUID zoneId, String code, String aisle, String bay, String level, Integer capacityPallets,
      BigDecimal capacityKg, BigDecimal capacityM3) {
    this.zoneId = zoneId;
    this.code = code;
    this.aisle = aisle;
    this.bay = bay;
    this.level = level;
    this.capacityPallets = capacityPallets;
    this.capacityKg = capacityKg;
    this.capacityM3 = capacityM3;
  }

  public void updateCapacity(Integer pallets, BigDecimal kg, BigDecimal m3) {
    this.capacityPallets = pallets;
    this.capacityKg = kg;
    this.capacityM3 = m3;
  }

  public void setBlocked(boolean blocked) {
    this.blocked = blocked;
  }

  public UUID getZoneId() {
    return zoneId;
  }

  public String getCode() {
    return code;
  }

  public String getAisle() {
    return aisle;
  }

  public String getBay() {
    return bay;
  }

  public String getLevel() {
    return level;
  }

  public Integer getCapacityPallets() {
    return capacityPallets;
  }

  public BigDecimal getCapacityKg() {
    return capacityKg;
  }

  public BigDecimal getCapacityM3() {
    return capacityM3;
  }

  public boolean isActive() {
    return active;
  }

  public boolean isBlocked() {
    return blocked;
  }
}
