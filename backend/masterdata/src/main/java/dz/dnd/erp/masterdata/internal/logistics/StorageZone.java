package dz.dnd.erp.masterdata.internal.logistics;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** Zone of a warehouse: storage, quarantine, NC isolation, picking, dock, shop; temperature class. */
@Entity
@Table(schema = "masterdata", name = "storage_zone")
public class StorageZone extends AuditableEntity {

  @Column(name = "warehouse_id", nullable = false)
  private UUID warehouseId;
  @Column(nullable = false)
  private String code;
  @Column(nullable = false)
  private String name;
  @Column(nullable = false)
  private String kind = "STORAGE";
  @Column(name = "temperature_class", nullable = false)
  private String temperatureClass = "DRY";
  @Column(name = "temp_min", precision = 6, scale = 2)
  private BigDecimal tempMin;
  @Column(name = "temp_max", precision = 6, scale = 2)
  private BigDecimal tempMax;
  @Column(name = "cold_room_number")
  private Integer coldRoomNumber;
  @Column(nullable = false)
  private boolean active = true;

  protected StorageZone() {
  }

  public StorageZone(UUID warehouseId, String code, String name, String kind, String temperatureClass,
      BigDecimal tempMin, BigDecimal tempMax, Integer coldRoomNumber) {
    this.warehouseId = warehouseId;
    this.code = code;
    this.name = name;
    this.kind = kind == null ? "STORAGE" : kind;
    this.temperatureClass = temperatureClass == null ? "DRY" : temperatureClass;
    this.tempMin = tempMin;
    this.tempMax = tempMax;
    this.coldRoomNumber = coldRoomNumber;
  }

  public UUID getWarehouseId() {
    return warehouseId;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }

  public String getKind() {
    return kind;
  }

  public String getTemperatureClass() {
    return temperatureClass;
  }

  public BigDecimal getTempMin() {
    return tempMin;
  }

  public BigDecimal getTempMax() {
    return tempMax;
  }

  public Integer getColdRoomNumber() {
    return coldRoomNumber;
  }

  public boolean isActive() {
    return active;
  }
}
