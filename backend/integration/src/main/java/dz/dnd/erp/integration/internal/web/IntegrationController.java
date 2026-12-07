package dz.dnd.erp.integration.internal.web;

import dz.dnd.erp.integration.internal.ApiClientService;
import dz.dnd.erp.integration.internal.IntegrationMonitor;
import dz.dnd.erp.integration.internal.InterfaceService;
import dz.dnd.erp.integration.internal.MessageService;
import dz.dnd.erp.integration.internal.OutboundService;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/integration")
@Tag(name = "Integration", description = "Interfaces (Annexe B), inbound and outbound messages, replay console, "
    + "API clients, supervision")
class IntegrationController {

  private final InterfaceService interfaces;
  private final MessageService messages;
  private final OutboundService outbound;
  private final IntegrationMonitor monitor;
  private final ApiClientService clients;
  private final AccessControl access;

  IntegrationController(InterfaceService interfaces, MessageService messages, OutboundService outbound,
      IntegrationMonitor monitor, ApiClientService clients, AccessControl access) {
    this.interfaces = interfaces;
    this.messages = messages;
    this.outbound = outbound;
    this.monitor = monitor;
    this.clients = clients;
    this.access = access;
  }

  record Reason(String reason) {
  }

  record Fix(String payload, String reason) {
  }

  record Ids(List<UUID> ids) {
  }

  // ---- interfaces ----

  @GetMapping("/interfaces")
  @Operation(summary = "Interface sheets (Annexe B)")
  PageResponse<Map<String, Object>> interfaces(@RequestParam(required = false) String direction,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return interfaces.list(direction, status, page, size);
  }

  @GetMapping("/interfaces/{id}")
  @Operation(summary = "Sheet of an interface")
  Map<String, Object> sheet(@PathVariable UUID id) {
    return interfaces.sheet(id);
  }

  @GetMapping("/handlers")
  @Operation(summary = "Business handlers available for inbound interfaces (imports, business APIs)")
  List<String> handlers() {
    return interfaces.handlerKeys();
  }

  @PostMapping("/interfaces")
  @Operation(summary = "Create an interface (PENDING until validated by another user)")
  Map<String, Object> create(@RequestBody InterfaceService.Sheet sheet) {
    return interfaces.create(sheet);
  }

  @PutMapping("/interfaces/{id}")
  @Operation(summary = "Change an interface (back to PENDING until validated by another user)")
  Map<String, Object> update(@PathVariable UUID id, @RequestBody InterfaceService.Sheet sheet) {
    return interfaces.update(id, sheet);
  }

  @PostMapping("/interfaces/{id}/validate")
  @Operation(summary = "Validate an interface sheet (SoD INT_INTERFACE_CHANGE)")
  Map<String, Object> validate(@PathVariable UUID id) {
    return interfaces.validate(id);
  }

  @PostMapping("/interfaces/{id}/deactivate")
  @Operation(summary = "Deactivate an interface (traffic refused / no longer produced)")
  Map<String, Object> deactivate(@PathVariable UUID id, @RequestBody Reason r) {
    return interfaces.deactivate(id, r.reason());
  }

  // ---- inbound ----

  @PostMapping(value = "/inbound/{code}", consumes = "application/json")
  @Operation(summary = "Inbound message of an interface (idempotent with the Idempotency-Key header); 422 when the "
      + "business processing fails (the message is kept in the replay console)")
  ResponseEntity<Map<String, Object>> inbound(@PathVariable String code,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
      @RequestParam(required = false) UUID companyId, @RequestBody String payload) {
    Map<String, Object> result = messages.receive(code, companyId, idempotencyKey, payload);
    HttpStatus status = "FAILED".equals(result.get("status")) ? HttpStatus.UNPROCESSABLE_ENTITY : HttpStatus.OK;
    return ResponseEntity.status(status).body(result);
  }

  // ---- messages and replay console ----

  @GetMapping("/messages")
  @Operation(summary = "Message journal")
  PageResponse<Map<String, Object>> messages(@RequestParam(required = false) String interfaceCode,
      @RequestParam(required = false) String status, @RequestParam(required = false) String direction,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return messages.list(interfaceCode, status, direction, page, size);
  }

  @GetMapping("/messages/{id}")
  @Operation(summary = "Message with its content, history and incidents")
  Map<String, Object> message(@PathVariable UUID id) {
    return messages.detail(id);
  }

  @PostMapping("/messages/{id}/replay")
  @Operation(summary = "Replay a FAILED or DEAD message")
  Map<String, Object> replay(@PathVariable UUID id) {
    return messages.replay(id);
  }

  @PostMapping("/messages/replay")
  @Operation(summary = "Replay several messages (each result reported)")
  List<Map<String, Object>> replayAll(@RequestBody Ids ids) {
    return messages.replayAll(ids.ids());
  }

  @PutMapping("/messages/{id}/payload")
  @Operation(summary = "Correct the content of a FAILED or DEAD message (motivated, replayed by another user)")
  Map<String, Object> fix(@PathVariable UUID id, @RequestBody Fix fix) {
    return messages.fix(id, fix.payload(), fix.reason());
  }

  @PostMapping("/messages/{id}/discard")
  @Operation(summary = "Discard a message (motivated)")
  Map<String, Object> discard(@PathVariable UUID id, @RequestBody Reason r) {
    return messages.discard(id, r.reason());
  }

  @GetMapping("/incidents")
  @Operation(summary = "Interface incidents (failures, dead messages, blocked messages, silent interfaces)")
  PageResponse<Map<String, Object>> incidents(@RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return messages.incidents(status, page, size);
  }

  // ---- supervision ----

  @GetMapping("/monitoring")
  @Operation(summary = "Health board of the interfaces and API clients")
  Map<String, Object> board() {
    return monitor.board();
  }

  @PostMapping("/monitoring/run")
  @Operation(summary = "Run the detection and the due deliveries now")
  Map<String, Object> run() {
    access.require("integration:message:validate");
    Map<String, Object> out = new LinkedHashMap<>(monitor.check());
    out.put("delivered", outbound.deliverDue());
    return out;
  }

  @GetMapping("/monitoring/incidents")
  @Operation(summary = "Incident history (open and resolved) with duration")
  PageResponse<Map<String, Object>> incidents(@RequestParam(required = false) String interfaceCode,
      @RequestParam(required = false) String kind, @RequestParam(required = false) String status,
      @RequestParam(required = false) java.time.LocalDate from, @RequestParam(required = false) java.time.LocalDate to,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return monitor.incidents(interfaceCode, kind, status, from, to, page, size);
  }

  @GetMapping("/monitoring/runs")
  @Operation(summary = "Log of the supervision passes")
  PageResponse<Map<String, Object>> monitorRuns(@RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return monitor.runs(page, size);
  }

  @GetMapping("/monitoring/health/{interfaceCode}")
  @Operation(summary = "Hourly health history of an interface")
  PageResponse<Map<String, Object>> healthHistory(@PathVariable String interfaceCode,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return monitor.health(interfaceCode, page, size);
  }

  // ---- API clients ----

  @GetMapping("/api-clients")
  @Operation(summary = "API clients")
  PageResponse<Map<String, Object>> clients(@RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return clients.list(page, size);
  }

  @GetMapping("/api-clients/{id}")
  @Operation(summary = "API client")
  Map<String, Object> client(@PathVariable UUID id) {
    return clients.client(id);
  }

  @PostMapping("/api-clients")
  @Operation(summary = "Create an API client (PENDING; the key is shown once)")
  Map<String, Object> createClient(@RequestBody ApiClientService.ClientCommand c) {
    return clients.create(c);
  }

  @PostMapping("/api-clients/{id}/approve")
  @Operation(summary = "Activate an API client (SoD INT_API_CLIENT)")
  Map<String, Object> approve(@PathVariable UUID id) {
    return clients.approve(id);
  }

  @PostMapping("/api-clients/{id}/rotate")
  @Operation(summary = "New key for an API client (the previous key stops working; shown once)")
  Map<String, Object> rotate(@PathVariable UUID id) {
    return clients.rotate(id);
  }

  @PostMapping("/api-clients/{id}/revoke")
  @Operation(summary = "Revoke an API client")
  Map<String, Object> revoke(@PathVariable UUID id, @RequestBody Reason r) {
    return clients.revoke(id, r.reason());
  }

  @GetMapping("/api-clients/{id}/calls")
  @Operation(summary = "Call log of an API client")
  PageResponse<Map<String, Object>> calls(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return clients.calls(id, page, size);
  }
}
