package dz.dnd.erp.masterdata.internal.logistics;

import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.OrganizationDirectory;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Companies → sites (platform) → warehouses → zones → locations (unlimited). */
@Service
@Transactional
public class LogisticsService implements LogisticsDirectory {

  static final Set<String> ZONE_KINDS = Set.of("STORAGE", "QUARANTINE", "NC_ISOLATION", "PICKING", "DOCK", "SHOP",
      "PRODUCTION", "TRANSIT");

  private final WarehouseRepository warehouses;
  private final StorageZoneRepository zones;
  private final LocationRepository locations;
  private final OrganizationDirectory organization;
  private final AccessControl access;
  private final AuditTrail audit;

  LogisticsService(WarehouseRepository warehouses, StorageZoneRepository zones, LocationRepository locations,
      OrganizationDirectory organization, AccessControl access, AuditTrail audit) {
    this.warehouses = warehouses;
    this.zones = zones;
    this.locations = locations;
    this.organization = organization;
    this.access = access;
    this.audit = audit;
  }

  public Warehouse createWarehouse(UUID siteId, String code, String name, String kind) {
    access.require("masterdata:warehouse:create");
    OrganizationDirectory.SiteInfo site = organization.site(siteId)
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Site", siteId));
    if (warehouses.findByCompanyIdAndCode(site.companyId(), code).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", code);
    }
    Warehouse w = warehouses.save(new Warehouse(site.companyId(), siteId, code, name, kind));
    audit.record("masterdata", "Warehouse", w.getId(), "CREATE", null, Map.of("code", code, "site", site.code()));
    return w;
  }

  public StorageZone createZone(UUID warehouseId, String code, String name, String kind, String temperatureClass,
      BigDecimal tempMin, BigDecimal tempMax, Integer coldRoomNumber) {
    access.require("masterdata:location:create");
    warehouse(warehouseId).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Warehouse",
        warehouseId));
    if (kind != null && !ZONE_KINDS.contains(kind)) {
      throw new BusinessException("ZONE_KIND_INVALID", kind);
    }
    if (tempMin != null && tempMax != null && tempMin.compareTo(tempMax) > 0) {
      throw new BusinessException("ZONE_TEMPERATURE_RANGE_INVALID");
    }
    if (zones.findByWarehouseIdAndCode(warehouseId, code).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", code);
    }
    StorageZone zone = zones.save(new StorageZone(warehouseId, code, name, kind, temperatureClass, tempMin, tempMax,
        coldRoomNumber));
    audit.record("masterdata", "StorageZone", zone.getId(), "CREATE", null, Map.of("code", code, "kind",
        zone.getKind()));
    return zone;
  }

  public Location createLocation(UUID zoneId, String code, String aisle, String bay, String level,
      Integer capacityPallets, BigDecimal capacityKg, BigDecimal capacityM3) {
    access.require("masterdata:location:create");
    zones.findById(zoneId).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Zone",
        zoneId));
    if (locations.findByZoneIdAndCode(zoneId, code).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", code);
    }
    Location l = locations.save(new Location(zoneId, code, aisle, bay, level, capacityPallets, capacityKg,
        capacityM3));
    audit.record("masterdata", "Location", l.getId(), "CREATE", null, Map.of("code", code));
    return l;
  }

  public Location setBlocked(UUID locationId, boolean blocked, String reason) {
    access.require("masterdata:location:update");
    Location l = locations.findById(locationId)
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Location", locationId));
    l.setBlocked(blocked);
    audit.record("masterdata", "Location", locationId.toString(), blocked ? "BLOCK" : "UNBLOCK", null,
        Map.of("blocked", blocked), reason, null);
    return l;
  }

  @Transactional(readOnly = true)
  public List<Warehouse> warehouses(UUID companyId) {
    access.require("masterdata:warehouse:read");
    return warehouses.findByCompanyIdOrderByCode(companyId);
  }

  @Transactional(readOnly = true)
  public List<StorageZone> zones(UUID warehouseId) {
    access.require("masterdata:location:read");
    return zones.findByWarehouseIdOrderByCode(warehouseId);
  }

  @Transactional(readOnly = true)
  public Page<Location> locations(UUID warehouseId, Pageable pageable) {
    access.require("masterdata:location:read");
    List<UUID> zoneIds = zones.findByWarehouseIdOrderByCode(warehouseId).stream().map(StorageZone::getId).toList();
    return locations.findByZoneIdInOrderByCode(zoneIds.isEmpty() ? List.of(new UUID(0, 0)) : zoneIds, pageable);
  }

  @Transactional(readOnly = true)
  public Optional<StorageZone> zoneByCode(UUID warehouseId, String code) {
    return zones.findByWarehouseIdAndCode(warehouseId, code);
  }

  @Transactional(readOnly = true)
  public Optional<Warehouse> warehouseByCode(UUID companyId, String code) {
    return warehouses.findByCompanyIdAndCode(companyId, code);
  }

  @Transactional(readOnly = true)
  public Optional<Location> locationByCode(UUID zoneId, String code) {
    return locations.findByZoneIdAndCode(zoneId, code);
  }

  // ---------------------------------------------------------------- LogisticsDirectory

  @Override
  @Transactional(readOnly = true)
  public Optional<LocationView> location(UUID locationId) {
    return locations.findById(locationId).map(this::view);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<WarehouseView> warehouse(UUID warehouseId) {
    return warehouses.findById(warehouseId).map(w -> new WarehouseView(w.getId(), w.getCompanyId(), w.getSiteId(),
        w.getCode(), w.getName(), w.getKind(), w.isActive()));
  }

  @Override
  @Transactional(readOnly = true)
  public List<LocationView> locationsOfKind(UUID warehouseId, String zoneKind) {
    List<UUID> zoneIds = zones.findByWarehouseIdOrderByCode(warehouseId).stream()
        .filter(z -> z.getKind().equals(zoneKind)).map(StorageZone::getId).toList();
    return zoneIds.isEmpty() ? List.of() : locations.findByZoneIdIn(zoneIds).stream().map(this::view).toList();
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<LocationView> locationByCode(UUID companyId, String code) {
    return warehouses.findAll().stream().filter(w -> companyId.equals(w.getCompanyId()))
        .flatMap(w -> zones.findByWarehouseIdOrderByCode(w.getId()).stream())
        .flatMap(z -> locations.findByZoneIdAndCode(z.getId(), code).stream()).findFirst().map(this::view);
  }

  @Override
  @Transactional(readOnly = true)
  public List<LocationView> locationsOfWarehouse(UUID warehouseId) {
    List<UUID> zoneIds = zones.findByWarehouseIdOrderByCode(warehouseId).stream().map(StorageZone::getId).toList();
    return zoneIds.isEmpty() ? List.of() : locations.findByZoneIdIn(zoneIds).stream().map(this::view).toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<WarehouseView> warehousesOfCompany(UUID companyId) {
    return warehouses.findAll().stream().filter(w -> companyId.equals(w.getCompanyId()))
        .map(w -> new WarehouseView(w.getId(), w.getCompanyId(), w.getSiteId(), w.getCode(), w.getName(), w.getKind(),
            w.isActive())).toList();
  }

  private LocationView view(Location l) {
    StorageZone z = zones.findById(l.getZoneId()).orElseThrow();
    Warehouse w = warehouses.findById(z.getWarehouseId()).orElseThrow();
    return new LocationView(l.getId(), l.getCode(), z.getId(), z.getCode(), z.getKind(), z.getTemperatureClass(),
        z.getColdRoomNumber(), w.getId(), w.getCode(), w.getSiteId(), w.getCompanyId(), l.getCapacityPallets(),
        l.getCapacityKg(), l.isActive(), l.isBlocked());
  }
}
