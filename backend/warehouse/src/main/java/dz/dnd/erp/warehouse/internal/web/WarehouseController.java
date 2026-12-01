package dz.dnd.erp.warehouse.internal.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.warehouse.WarehouseOrders;
import dz.dnd.erp.warehouse.internal.LabelService;
import dz.dnd.erp.warehouse.internal.PickingService;
import dz.dnd.erp.warehouse.internal.TaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/warehouse")
@Tag(name = "Warehouse (WMS)", description = "Putaway, tasks, picking, final control, shipping, cross-docking, labels")
class WarehouseController {

  private final TaskService tasks;
  private final PickingService picking;
  private final LabelService labels;

  WarehouseController(TaskService tasks, PickingService picking, LabelService labels) {
    this.tasks = tasks;
    this.picking = picking;
    this.labels = labels;
  }

  record Confirm(String locationCode, BigDecimal qtyPrimary, BigDecimal qtySecondary, String clientRef) {
  }

  record PickListCommand(String sourceType, String sourceId, String customerRef, UUID dockLocation,
      UUID crossDockFrom, List<WarehouseOrders.PickRequestLine> lines) {
  }

  record ControlCommand(List<PickingService.ControlEntry> entries) {
  }

  record ShipCommand(String costCenter) {
  }

  // ---- putaway rules and tasks

  @GetMapping("/companies/{companyId}/putaway-rules")
  List<Map<String, Object>> rules(@PathVariable UUID companyId) {
    return tasks.rules(companyId);
  }

  @PostMapping("/companies/{companyId}/putaway-rules")
  List<Map<String, Object>> addRule(@PathVariable UUID companyId, @RequestBody TaskService.PutawayRule r) {
    tasks.addRule(companyId, r);
    return tasks.rules(companyId);
  }

  @DeleteMapping("/putaway-rules/{id}")
  void deleteRule(@PathVariable UUID id) {
    tasks.deleteRule(id);
  }

  @GetMapping("/companies/{companyId}/tasks")
  PageResponse<Map<String, Object>> tasks(@PathVariable UUID companyId, @RequestParam(required = false) String kind,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return tasks.tasks(companyId, kind, status, page, size);
  }

  @GetMapping("/tasks/{id}")
  Map<String, Object> task(@PathVariable UUID id) {
    return tasks.get(id);
  }

  @PostMapping("/tasks/{id}/confirm")
  @Operation(summary = "Confirm a putaway by scanning the location (idempotent on clientRef)")
  Map<String, Object> confirm(@PathVariable UUID id, @RequestBody Confirm c) {
    return tasks.confirm(id, c.locationCode(), c.qtyPrimary(), c.qtySecondary(), c.clientRef());
  }

  // ---- pick lists

  @GetMapping("/companies/{companyId}/pick-lists")
  PageResponse<Map<String, Object>> pickLists(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return picking.list(companyId, status, page, size);
  }

  @PostMapping("/companies/{companyId}/pick-lists")
  @Operation(summary = "Create a pick list (FEFO reservation) or a cross-docking list from a receiving location")
  Map<String, Object> createPickList(@PathVariable UUID companyId, @RequestBody PickListCommand c) {
    UUID id = picking.createManual(companyId, c.sourceType(), c.sourceId(), c.customerRef(), c.dockLocation(),
        c.crossDockFrom(), c.lines());
    return picking.get(id);
  }

  @GetMapping("/pick-lists/{id}")
  Map<String, Object> pickList(@PathVariable UUID id) {
    return picking.get(id);
  }

  @PostMapping("/pick-lines/{lineId}/pick")
  @Operation(summary = "Pick a line: scan location and lot/SSCC, quantity and real weight")
  Map<String, Object> pick(@PathVariable UUID lineId, @RequestBody PickingService.PickEntry e) {
    return picking.pick(lineId, e);
  }

  @PostMapping("/pick-lists/{id}/control")
  @Operation(summary = "Final control before shipping by another user (SCE-020)")
  Map<String, Object> control(@PathVariable UUID id, @RequestBody ControlCommand c) {
    return picking.control(id, c.entries());
  }

  @PostMapping("/pick-lists/{id}/ship")
  Map<String, Object> ship(@PathVariable UUID id, @RequestBody(required = false) ShipCommand c) {
    return picking.ship(id, c == null ? null : c.costCenter());
  }

  @PostMapping("/pick-lists/{id}/cancel")
  Map<String, Object> cancel(@PathVariable UUID id) {
    picking.cancelManual(id);
    return picking.get(id);
  }

  // ---- GS1-128 labels

  @GetMapping("/companies/{companyId}/labels")
  PageResponse<Map<String, Object>> labels(@PathVariable UUID companyId, @RequestParam(required = false) UUID lotId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return labels.list(companyId, lotId, page, size);
  }

  @PostMapping("/companies/{companyId}/labels")
  Map<String, Object> createLabel(@PathVariable UUID companyId, @RequestBody LabelService.LabelCommand c) {
    return labels.create(companyId, c);
  }

  @GetMapping("/labels/{id}")
  Map<String, Object> label(@PathVariable UUID id) {
    return labels.get(id);
  }

  @GetMapping(value = "/labels/{id}/zpl", produces = "text/plain")
  ResponseEntity<byte[]> zpl(@PathVariable UUID id) {
    Map<String, Object> l = labels.get(id);
    return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"SSCC-" + l.get("sscc")
        + ".zpl\"").contentType(MediaType.TEXT_PLAIN).body(labels.zpl(id).getBytes(StandardCharsets.UTF_8));
  }

  @GetMapping(value = "/labels/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
  ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
    Map<String, Object> l = labels.get(id);
    return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"SSCC-" + l.get("sscc")
        + ".pdf\"").contentType(MediaType.APPLICATION_PDF).body(labels.pdf(id));
  }
}
