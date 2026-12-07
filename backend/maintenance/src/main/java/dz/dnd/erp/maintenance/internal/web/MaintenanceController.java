package dz.dnd.erp.maintenance.internal.web;

import dz.dnd.erp.maintenance.internal.ContractService;
import dz.dnd.erp.maintenance.internal.EquipmentService;
import dz.dnd.erp.maintenance.internal.MaintenanceQueries;
import dz.dnd.erp.maintenance.internal.StopService;
import dz.dnd.erp.maintenance.internal.WorkOrderService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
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
@RequestMapping("/api/v1/maintenance")
@Tag(name = "Maintenance", description = "Equipment, counters, preventive plans, requests, work orders, spare "
    + "parts, KPIs")
class MaintenanceController {

  private final EquipmentService equipment;
  private final WorkOrderService workorders;
  private final MaintenanceQueries queries;
  private final ContractService contracts;
  private final StopService stops;

  MaintenanceController(EquipmentService equipment, WorkOrderService workorders, MaintenanceQueries queries,
      ContractService contracts, StopService stops) {
    this.equipment = equipment;
    this.workorders = workorders;
    this.queries = queries;
    this.contracts = contracts;
    this.stops = stops;
  }

  record Criticality(String criticality, String reason) {
  }

  record CounterCommand(String code, String unit) {
  }

  record Reading(BigDecimal value) {
  }

  record RequestCommand(UUID equipmentId, String description, String criticality, boolean equipmentDown) {
  }

  record Text(String text) {
  }

  record Part(UUID itemId, BigDecimal qty) {
  }

  record Permit(String permitNumber, boolean lockout) {
  }

  record Labour(String technician, LocalDate date, BigDecimal hours) {
  }

  record External(UUID supplierId, String description, BigDecimal amount, UUID requisitionId, UUID contractId) {
  }

  record Submit(String report, List<UUID> unusedParts) {
  }

  record Acceptance(boolean noLoadOk, boolean loadOk, String comment) {
  }

  record ReorderPoint(UUID itemId, BigDecimal reorderPoint, BigDecimal reorderQty, String costCenter) {
  }

  // ---- equipment, counters, plans

  @GetMapping("/companies/{companyId}/equipment")
  List<Map<String, Object>> tree(@PathVariable UUID companyId) {
    return equipment.tree(companyId);
  }

  @PostMapping("/companies/{companyId}/equipment")
  Map<String, Object> createEquipment(@PathVariable UUID companyId, @RequestBody EquipmentService.EquipmentCommand c) {
    return equipment.equipment(equipment.createEquipment(companyId, c));
  }

  @GetMapping("/equipment/{id}")
  @Operation(summary = "Equipment sheet with counters, plans and intervention history")
  Map<String, Object> equipmentSheet(@PathVariable UUID id) {
    return equipment.equipment(id);
  }

  @PostMapping("/equipment/{id}/criticality")
  Map<String, Object> criticality(@PathVariable UUID id, @RequestBody Criticality c) {
    return equipment.setCriticality(id, c.criticality(), c.reason());
  }

  @PostMapping("/equipment/{id}/counters")
  Map<String, Object> addCounter(@PathVariable UUID id, @RequestBody CounterCommand c) {
    equipment.addCounter(id, c.code(), c.unit());
    return equipment.equipment(id);
  }

  @PostMapping("/counters/{id}/readings")
  @Operation(summary = "Counter reading (never decreasing); counter plans at their threshold generate their OT")
  Map<String, Object> read(@PathVariable UUID id, @RequestBody Reading r) {
    return equipment.read(id, r.value());
  }

  @GetMapping("/companies/{companyId}/plans")
  List<Map<String, Object>> plans(@PathVariable UUID companyId) {
    return equipment.plans(companyId);
  }

  @PostMapping("/companies/{companyId}/plans")
  Map<String, Object> createPlan(@PathVariable UUID companyId, @RequestBody EquipmentService.PlanCommand c) {
    return Map.of("id", equipment.createPlan(companyId, c));
  }

  @PostMapping("/companies/{companyId}/plans/generate")
  @Operation(summary = "Generate the calendar preventive work orders due within the horizon (idempotent)")
  Map<String, Object> generate(@PathVariable UUID companyId) {
    return Map.of("created", equipment.generateDue(companyId));
  }

  @PostMapping("/companies/{companyId}/spare-parts")
  void reorderPoint(@PathVariable UUID companyId, @RequestBody ReorderPoint r) {
    workorders.setReorderPoint(companyId, r.itemId(), r.reorderPoint(), r.reorderQty(), r.costCenter());
  }

  // ---- requests and work orders

  @GetMapping("/companies/{companyId}/requests")
  PageResponse<Map<String, Object>> requests(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return workorders.requests(companyId, status, page, size);
  }

  @PostMapping("/companies/{companyId}/requests")
  @Operation(summary = "Intervention request with criticality (PCI 0)")
  Map<String, Object> request(@PathVariable UUID companyId, @RequestBody RequestCommand c) {
    return Map.of("id", workorders.request(companyId, c.equipmentId(), c.description(), c.criticality(),
        c.equipmentDown()));
  }

  @PostMapping("/requests/{id}/convert")
  @Operation(summary = "Turn a request into a work order: another user than the requester (PCI 0)")
  Map<String, Object> convert(@PathVariable UUID id, @RequestParam(required = false) LocalDate plannedDate) {
    return workorders.get(workorders.convert(id, plannedDate));
  }

  @PostMapping("/requests/{id}/reject")
  void reject(@PathVariable UUID id, @RequestBody Text t) {
    workorders.rejectRequest(id, t.text());
  }

  @GetMapping("/companies/{companyId}/workorders")
  PageResponse<Map<String, Object>> list(@PathVariable UUID companyId, @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return workorders.list(companyId, status, page, size);
  }

  @GetMapping("/workorders/{id}")
  Map<String, Object> get(@PathVariable UUID id) {
    return workorders.get(id);
  }

  @PostMapping("/workorders/{id}/diagnosis")
  Map<String, Object> diagnose(@PathVariable UUID id, @RequestBody Text t) {
    return workorders.diagnose(id, t.text());
  }

  @PostMapping("/workorders/{id}/parts")
  Map<String, Object> addPart(@PathVariable UUID id, @RequestBody Part p) {
    return workorders.addPart(id, p.itemId(), p.qty());
  }

  @PostMapping("/workorders/{id}/release")
  @Operation(summary = "Planning: technicians assigned and spare parts reserved")
  Map<String, Object> release(@PathVariable UUID id, @RequestBody List<WorkOrderService.Assignment> assignments) {
    return workorders.release(id, assignments);
  }

  @PostMapping("/workorders/{id}/permit")
  @Operation(summary = "HSE work permit and lockout (PCI 2)")
  Map<String, Object> permit(@PathVariable UUID id, @RequestBody Permit p) {
    return workorders.validatePermit(id, p.permitNumber(), p.lockout());
  }

  @PostMapping("/workorders/{id}/start")
  Map<String, Object> start(@PathVariable UUID id) {
    return workorders.start(id);
  }

  @PostMapping("/wo-parts/{id}/issue")
  @Operation(summary = "Spare part issue by the store against a valid work order only (PCI 3), posted")
  Map<String, Object> issue(@PathVariable UUID id, @RequestBody Part p) {
    return workorders.issuePart(id, p.qty());
  }

  @PostMapping("/workorders/{id}/labour")
  Map<String, Object> labour(@PathVariable UUID id, @RequestBody Labour l) {
    return workorders.recordLabour(id, l.technician(), l.date(), l.hours());
  }

  @PostMapping("/workorders/{id}/externals")
  @Operation(summary = "External service; above the commitment threshold an approved purchase requisition (PCI 1), "
      + "or under a validated contractor contract within its ceiling")
  Map<String, Object> external(@PathVariable UUID id, @RequestBody External x) {
    return workorders.addExternal(id, x.supplierId(), x.description(), x.amount(), x.requisitionId(),
        x.contractId());
  }

  @PostMapping("/externals/{id}/report")
  Map<String, Object> externalReport(@PathVariable UUID id, @RequestBody Text t) {
    return workorders.reportExternal(id, t.text());
  }

  @PostMapping("/externals/{id}/validate")
  @Operation(summary = "Contractor report validated by maintenance management (PCI 4)")
  Map<String, Object> validateExternal(@PathVariable UUID id) {
    return workorders.validateExternal(id);
  }

  @PostMapping("/workorders/{id}/submit")
  @Operation(summary = "Hours, report and parts complete; valuation frozen (PCI 4, 6)")
  Map<String, Object> submit(@PathVariable UUID id, @RequestBody Submit s) {
    return workorders.submit(id, s.report(), s.unusedParts());
  }

  @PostMapping("/workorders/{id}/acceptance")
  @Operation(summary = "Acceptance by production, not by an executor; joint lockout lifting (PCI 5)")
  Map<String, Object> accept(@PathVariable UUID id, @RequestBody Acceptance a) {
    return workorders.accept(id, a.noLoadOk(), a.loadOk(), a.comment());
  }

  @PostMapping("/workorders/{id}/close")
  @Operation(summary = "Closing with a complete valuation, by another user than the executors (PCI 6)")
  Map<String, Object> close(@PathVariable UUID id) {
    return workorders.close(id);
  }

  // ---- analysis

  @GetMapping("/companies/{companyId}/kpis")
  Map<String, Object> kpis(@PathVariable UUID companyId, @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to) {
    return queries.kpis(companyId, from, to);
  }

  @GetMapping("/companies/{companyId}/reliability")
  @Operation(summary = "MTBF, MTTR and availability per equipment (PCI 7)")
  List<Map<String, Object>> reliability(@PathVariable UUID companyId, @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to) {
    return queries.reliability(companyId, from, to);
  }

  @GetMapping("/companies/{companyId}/costs")
  List<Map<String, Object>> costs(@PathVariable UUID companyId, @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to) {
    return queries.costs(companyId, from, to);
  }

  @GetMapping("/companies/{companyId}/planning")
  List<Map<String, Object>> planning(@PathVariable UUID companyId, @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to) {
    return queries.planning(companyId, from, to);
  }

  // ---- contractor contracts (MAI-122)

  @GetMapping("/companies/{companyId}/contracts")
  PageResponse<Map<String, Object>> contracts(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(required = false) UUID supplierId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return contracts.list(companyId, status, supplierId, page, size);
  }

  @PostMapping("/companies/{companyId}/contracts")
  @Operation(summary = "New contractor contract (DRAFT), validated by another user")
  Map<String, Object> createContract(@PathVariable UUID companyId, @RequestBody ContractService.ContractCommand c) {
    return contracts.get(contracts.create(companyId, c));
  }

  @GetMapping("/contracts/{id}")
  @Operation(summary = "Contract with covered equipment, consumption, remaining ceiling and services against the SLA")
  Map<String, Object> contract(@PathVariable UUID id) {
    return contracts.get(id);
  }

  @PostMapping("/contracts/{id}/validate")
  Map<String, Object> validateContract(@PathVariable UUID id) {
    return contracts.validate(id);
  }

  @PostMapping("/contracts/{id}/terminate")
  Map<String, Object> terminateContract(@PathVariable UUID id, @RequestBody Text t) {
    return contracts.terminate(id, t.text());
  }

  // ---- equipment stops (MAI-123)

  @GetMapping("/companies/{companyId}/stops")
  PageResponse<Map<String, Object>> stops(@PathVariable UUID companyId, @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return stops.list(companyId, status, page, size);
  }

  @PostMapping("/companies/{companyId}/stops")
  @Operation(summary = "Planned stop of an equipment, approved by production")
  Map<String, Object> planStop(@PathVariable UUID companyId, @RequestBody StopService.StopCommand c) {
    return stops.get(stops.plan(companyId, c));
  }

  @GetMapping("/companies/{companyId}/stop-register")
  @Operation(summary = "Planned and unplanned stops over a period with durations per equipment and cause")
  Map<String, Object> stopRegister(@PathVariable UUID companyId, @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to) {
    return stops.register(companyId, from, to);
  }

  @GetMapping("/stops/{id}")
  Map<String, Object> stop(@PathVariable UUID id) {
    return stops.get(id);
  }

  @PostMapping("/stops/{id}/approve")
  Map<String, Object> approveStop(@PathVariable UUID id) {
    return stops.approve(id);
  }

  @PostMapping("/stops/{id}/start")
  Map<String, Object> startStop(@PathVariable UUID id) {
    return stops.start(id);
  }

  @PostMapping("/stops/{id}/end")
  Map<String, Object> endStop(@PathVariable UUID id, @RequestBody(required = false) Text t) {
    return stops.end(id, t == null ? null : t.text());
  }

  @PostMapping("/stops/{id}/cancel")
  Map<String, Object> cancelStop(@PathVariable UUID id, @RequestBody Text t) {
    return stops.cancel(id, t.text());
  }
}
