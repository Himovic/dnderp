package dz.dnd.erp.masterdata.internal.web;

import dz.dnd.erp.masterdata.internal.governance.DataQualityService;
import dz.dnd.erp.masterdata.internal.logistics.Location;
import dz.dnd.erp.masterdata.internal.logistics.LogisticsService;
import dz.dnd.erp.masterdata.internal.logistics.StorageZone;
import dz.dnd.erp.masterdata.internal.logistics.Warehouse;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/masterdata")
@Tag(name = "Master data - Logistics organisation and governance")
class LogisticsController {

  record WarehouseCommand(UUID siteId, String code, String name, String kind) {
  }

  record WarehouseDto(UUID id, UUID companyId, UUID siteId, String code, String name, String kind, boolean active) {
    static WarehouseDto of(Warehouse w) {
      return new WarehouseDto(w.getId(), w.getCompanyId(), w.getSiteId(), w.getCode(), w.getName(), w.getKind(),
          w.isActive());
    }
  }

  record ZoneDto(UUID id, UUID warehouseId, String code, String name, String kind, String temperatureClass,
      BigDecimal tempMin, BigDecimal tempMax, Integer coldRoomNumber) {
    static ZoneDto of(StorageZone z) {
      return new ZoneDto(z.getId(), z.getWarehouseId(), z.getCode(), z.getName(), z.getKind(), z.getTemperatureClass(),
          z.getTempMin(), z.getTempMax(), z.getColdRoomNumber());
    }
  }

  record LocationDto(UUID id, UUID zoneId, String code, String aisle, String bay, String level,
      Integer capacityPallets, BigDecimal capacityKg, BigDecimal capacityM3, boolean active, boolean blocked) {
    static LocationDto of(Location l) {
      return new LocationDto(l.getId(), l.getZoneId(), l.getCode(), l.getAisle(), l.getBay(), l.getLevel(),
          l.getCapacityPallets(), l.getCapacityKg(), l.getCapacityM3(), l.isActive(), l.isBlocked());
    }
  }

  private final LogisticsService logistics;
  private final DataQualityService quality;

  LogisticsController(LogisticsService logistics, DataQualityService quality) {
    this.logistics = logistics;
    this.quality = quality;
  }

  @GetMapping("/warehouses")
  List<WarehouseDto> warehouses(@RequestParam UUID companyId) {
    return logistics.warehouses(companyId).stream().map(WarehouseDto::of).toList();
  }

  @PostMapping("/warehouses")
  @ResponseStatus(HttpStatus.CREATED)
  WarehouseDto createWarehouse(@RequestBody WarehouseCommand cmd) {
    return WarehouseDto.of(logistics.createWarehouse(cmd.siteId(), cmd.code(), cmd.name(), cmd.kind()));
  }

  @GetMapping("/warehouses/{id}/zones")
  List<ZoneDto> zones(@PathVariable UUID id) {
    return logistics.zones(id).stream().map(ZoneDto::of).toList();
  }

  @PostMapping("/warehouses/{id}/zones")
  @ResponseStatus(HttpStatus.CREATED)
  ZoneDto createZone(@PathVariable UUID id, @RequestBody ZoneDto cmd) {
    return ZoneDto.of(logistics.createZone(id, cmd.code(), cmd.name(), cmd.kind(), cmd.temperatureClass(),
        cmd.tempMin(), cmd.tempMax(), cmd.coldRoomNumber()));
  }

  @GetMapping("/warehouses/{id}/locations")
  PageResponse<LocationDto> locations(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "100") int size) {
    return PageResponse.of(logistics.locations(id, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 500))),
        LocationDto::of);
  }

  @PostMapping("/zones/{zoneId}/locations")
  @ResponseStatus(HttpStatus.CREATED)
  LocationDto createLocation(@PathVariable UUID zoneId, @RequestBody LocationDto cmd) {
    return LocationDto.of(logistics.createLocation(zoneId, cmd.code(), cmd.aisle(), cmd.bay(), cmd.level(),
        cmd.capacityPallets(), cmd.capacityKg(), cmd.capacityM3()));
  }

  @GetMapping("/governance/quality")
  Map<String, Object> quality(@RequestParam UUID companyId) {
    return quality.dashboard(companyId);
  }
}
