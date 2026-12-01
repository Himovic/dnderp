package dz.dnd.erp.masterdata;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Read API on the logistics organisation (warehouses, zones, locations). */
public interface LogisticsDirectory {

  record LocationView(UUID id, String code, UUID zoneId, String zoneCode, String zoneKind, String temperatureClass,
      Integer coldRoomNumber, UUID warehouseId, String warehouseCode, UUID siteId, UUID companyId,
      Integer capacityPallets, BigDecimal capacityKg, boolean active, boolean blocked) {
  }

  record WarehouseView(UUID id, UUID companyId, UUID siteId, String code, String name, String kind,
      boolean active) {
  }

  Optional<LocationView> location(UUID locationId);

  Optional<WarehouseView> warehouse(UUID warehouseId);

  /** Location of a company by its code (scanned label). */
  Optional<LocationView> locationByCode(UUID companyId, String code);

  /** All locations of a warehouse. */
  List<LocationView> locationsOfWarehouse(UUID warehouseId);

  List<WarehouseView> warehousesOfCompany(UUID companyId);

  /** Locations of a warehouse in a zone kind (e.g. QUARANTINE, NC_ISOLATION). */
  List<LocationView> locationsOfKind(UUID warehouseId, String zoneKind);
}
