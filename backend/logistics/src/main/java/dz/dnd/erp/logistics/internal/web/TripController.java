package dz.dnd.erp.logistics.internal.web;

import dz.dnd.erp.logistics.internal.TripService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.sales.SalesDeliveries;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/logistics")
@Tag(name = "Logistics", description = "Fleet, delivery trips, proof of delivery, cold chain")
class TripController {

  private final TripService trips;

  TripController(TripService trips) {
    this.trips = trips;
  }

  record Temperature(BigDecimal temperature) {
  }

  record Reason(String reason) {
  }

  record Close(BigDecimal km) {
  }

  @GetMapping("/companies/{companyId}/fleet")
  Map<String, Object> fleet(@PathVariable UUID companyId) {
    return trips.fleet(companyId);
  }

  @PostMapping("/companies/{companyId}/vehicles")
  Map<String, Object> vehicle(@PathVariable UUID companyId, @RequestBody TripService.VehicleCommand c) {
    trips.addVehicle(companyId, c);
    return trips.fleet(companyId);
  }

  @PostMapping("/companies/{companyId}/drivers")
  Map<String, Object> driver(@PathVariable UUID companyId, @RequestBody TripService.DriverCommand c) {
    trips.addDriver(companyId, c);
    return trips.fleet(companyId);
  }

  @GetMapping("/companies/{companyId}/to-route")
  List<SalesDeliveries.DeliveryView> toRoute(@PathVariable UUID companyId) {
    return trips.toRoute(companyId);
  }

  @GetMapping("/companies/{companyId}/trips")
  PageResponse<Map<String, Object>> list(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return trips.list(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/trips")
  Map<String, Object> plan(@PathVariable UUID companyId, @RequestBody TripService.TripCommand c) {
    return trips.get(trips.plan(companyId, c));
  }

  @GetMapping("/trips/{id}")
  Map<String, Object> get(@PathVariable UUID id) {
    return trips.get(id);
  }

  @PostMapping("/trips/{id}/depart")
  Map<String, Object> depart(@PathVariable UUID id) {
    return trips.depart(id);
  }

  @PostMapping("/trips/{id}/temperatures")
  Map<String, Object> temperature(@PathVariable UUID id, @RequestBody Temperature t) {
    return trips.recordTemperature(id, t.temperature());
  }

  @PostMapping("/trips/{id}/acknowledge-excursion")
  Map<String, Object> acknowledge(@PathVariable UUID id, @RequestBody Reason r) {
    return trips.acknowledgeExcursion(id, r.reason());
  }

  @PostMapping("/trips/{id}/close")
  Map<String, Object> close(@PathVariable UUID id, @RequestBody Close c) {
    return trips.close(id, c.km());
  }

  @PostMapping(value = "/stops/{id}/deliver", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  Map<String, Object> deliver(@PathVariable UUID id, @RequestParam String signedBy,
      @RequestParam(required = false) String remarks, @RequestPart(value = "file", required = false) MultipartFile file)
      throws IOException {
    return trips.deliverStop(id, signedBy, remarks, file == null ? null : file.getOriginalFilename(),
        file == null ? null : file.getContentType(), file == null ? null : file.getBytes());
  }

  @PostMapping("/stops/{id}/fail")
  Map<String, Object> fail(@PathVariable UUID id, @RequestBody Reason r) {
    return trips.failStop(id, r.reason());
  }
}
