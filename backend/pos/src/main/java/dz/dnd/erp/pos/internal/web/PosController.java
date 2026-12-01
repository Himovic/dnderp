package dz.dnd.erp.pos.internal.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.pos.internal.PosService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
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
@RequestMapping("/api/v1/pos")
@Tag(name = "Points of sale", description = "Shop registers, cash sessions, tickets, Z validation")
class PosController {

  private final PosService pos;

  PosController(PosService pos) {
    this.pos = pos;
  }

  record Amount(BigDecimal amount) {
  }

  record Reason(String reason) {
  }

  @GetMapping("/companies/{companyId}/registers")
  List<Map<String, Object>> registers(@PathVariable UUID companyId) {
    return pos.registers(companyId);
  }

  @PostMapping("/companies/{companyId}/registers")
  List<Map<String, Object>> addRegister(@PathVariable UUID companyId, @RequestBody PosService.RegisterCommand c) {
    pos.addRegister(companyId, c);
    return pos.registers(companyId);
  }

  @PostMapping("/registers/{id}/sessions")
  Map<String, Object> open(@PathVariable UUID id, @RequestBody(required = false) Amount a) {
    return pos.get(pos.open(id, a == null ? null : a.amount()));
  }

  @GetMapping("/companies/{companyId}/sessions")
  PageResponse<Map<String, Object>> sessions(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return pos.sessions(companyId, page, size);
  }

  @GetMapping("/sessions/{id}")
  Map<String, Object> session(@PathVariable UUID id) {
    return pos.get(id);
  }

  @PostMapping("/sessions/{id}/tickets")
  @Operation(summary = "Sell (idempotent on clientRef for offline terminals)")
  Map<String, Object> sell(@PathVariable UUID id, @RequestBody PosService.TicketCommand c) {
    return pos.sell(id, c);
  }

  @PostMapping("/sessions/{id}/close")
  Map<String, Object> close(@PathVariable UUID id, @RequestBody Amount a) {
    return pos.close(id, a.amount());
  }

  @PostMapping("/sessions/{id}/validate")
  @Operation(summary = "Z: validation by another user, posting of sales, cost and cash variance")
  Map<String, Object> validate(@PathVariable UUID id, @RequestBody(required = false) Reason r) {
    return pos.validate(id, r == null ? null : r.reason());
  }
}
