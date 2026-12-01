package dz.dnd.erp.coldchain.internal.web;

import dz.dnd.erp.coldchain.internal.ColdChainService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/coldchain")
@Tag(name = "Cold chain", description = "Temperature sensors, readings, excursions and daily registers")
class ColdChainController {

  private final ColdChainService cold;

  ColdChainController(ColdChainService cold) {
    this.cold = cold;
  }

  record Reading(BigDecimal value, Instant readAt) {
  }

  record Acknowledge(String decision, String comment) {
  }

  @GetMapping("/companies/{companyId}/sensors")
  List<Map<String, Object>> sensors(@PathVariable UUID companyId) {
    return cold.sensors(companyId);
  }

  @PostMapping("/companies/{companyId}/sensors")
  Map<String, Object> addSensor(@PathVariable UUID companyId, @RequestBody ColdChainService.SensorCommand c) {
    return cold.sensor(cold.addSensor(companyId, c));
  }

  @GetMapping("/sensors/{id}")
  Map<String, Object> sensor(@PathVariable UUID id) {
    return cold.sensor(id);
  }

  @PostMapping("/sensors/{id}/readings")
  @Operation(summary = "Reading (IoT gateway or manual round); out of range beyond the tolerance confirms an excursion")
  Map<String, Object> reading(@PathVariable UUID id, @RequestBody Reading r) {
    return cold.record(id, r.value(), r.readAt());
  }

  @GetMapping("/sensors/{id}/daily")
  List<Map<String, Object>> daily(@PathVariable UUID id, @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to) {
    return cold.daily(id, from, to);
  }

  @GetMapping("/companies/{companyId}/excursions")
  PageResponse<Map<String, Object>> excursions(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return cold.excursions(companyId, status, page, size);
  }

  @GetMapping("/excursions/{id}")
  Map<String, Object> excursion(@PathVariable UUID id) {
    return cold.excursion(id);
  }

  @PostMapping("/excursions/{id}/acknowledge")
  @Operation(summary = "Acknowledgement by quality once ended, with a motivated decision on the product")
  Map<String, Object> acknowledge(@PathVariable UUID id, @RequestBody Acknowledge a) {
    return cold.acknowledge(id, a.decision(), a.comment());
  }
}
