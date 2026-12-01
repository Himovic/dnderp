package dz.dnd.erp.planning.internal.web;

import dz.dnd.erp.planning.internal.PlanningService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/planning")
@Tag(name = "Planning", description = "Forecasts, MRP with capacity check, finite-capacity scheduling")
class PlanningController {

  private final PlanningService planning;

  PlanningController(PlanningService planning) {
    this.planning = planning;
  }

  record Run(LocalDate horizon) {
  }

  record Reason(String reason) {
  }

  @GetMapping("/companies/{companyId}/forecasts")
  List<Map<String, Object>> forecasts(@PathVariable UUID companyId) {
    return planning.forecasts(companyId);
  }

  @PutMapping("/companies/{companyId}/forecasts")
  List<Map<String, Object>> saveForecasts(@PathVariable UUID companyId,
      @RequestBody List<PlanningService.ForecastLine> lines) {
    planning.saveForecasts(companyId, lines);
    return planning.forecasts(companyId);
  }

  @GetMapping("/companies/{companyId}/runs")
  PageResponse<Map<String, Object>> runs(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return planning.runs(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/runs")
  @Operation(summary = "MRP run: net requirements, planned MAKE / BUY orders and load")
  Map<String, Object> run(@PathVariable UUID companyId, @RequestBody(required = false) Run r) {
    return planning.get(planning.run(companyId, r == null ? null : r.horizon()));
  }

  @GetMapping("/runs/{id}")
  Map<String, Object> get(@PathVariable UUID id) {
    return planning.get(id);
  }

  @PostMapping("/runs/{id}/validate")
  @Operation(summary = "Validation by the planner; overload needs a motivated override (PCI 1)")
  Map<String, Object> validate(@PathVariable UUID id, @RequestBody(required = false) Reason r) {
    return planning.validate(id, r == null ? null : r.reason());
  }

  @GetMapping("/companies/{companyId}/schedule")
  List<Map<String, Object>> schedule(@PathVariable UUID companyId) {
    return planning.schedule(companyId, false);
  }

  @PostMapping("/companies/{companyId}/schedule")
  List<Map<String, Object>> applySchedule(@PathVariable UUID companyId) {
    return planning.schedule(companyId, true);
  }
}
