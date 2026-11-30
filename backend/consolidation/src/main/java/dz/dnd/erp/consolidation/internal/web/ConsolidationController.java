package dz.dnd.erp.consolidation.internal.web;

import dz.dnd.erp.consolidation.internal.ConsolidationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/consolidation")
@Tag(name = "Consolidation", description = "Group perimeter, conversion, eliminations, consolidated runs")
class ConsolidationController {

  private final ConsolidationService consolidation;

  ConsolidationController(ConsolidationService consolidation) {
    this.consolidation = consolidation;
  }

  record PerimeterCommand(String code, String label, String currency) {
  }

  record MemberCommand(String method, BigDecimal ownershipPct, String currency) {
  }

  record IcPartnerCommand(UUID companyId, UUID partnerId, UUID counterpartCompanyId) {
  }

  record RuleCommand(String accountPrefix, String label) {
  }

  @GetMapping("/perimeters")
  List<Map<String, Object>> perimeters() {
    return consolidation.perimeters();
  }

  @PostMapping("/perimeters")
  Map<String, UUID> create(@RequestBody PerimeterCommand c) {
    return Map.of("id", consolidation.createPerimeter(c.code(), c.label(), c.currency()));
  }

  @PutMapping("/perimeters/{id}/members/{companyId}")
  void member(@PathVariable UUID id, @PathVariable UUID companyId, @RequestBody MemberCommand c) {
    consolidation.saveMember(id, companyId, c.method(), c.ownershipPct(), c.currency());
  }

  @PostMapping("/perimeters/{id}/intercompany-partners")
  void icPartner(@PathVariable UUID id, @RequestBody IcPartnerCommand c) {
    consolidation.mapIntercompanyPartner(id, c.companyId(), c.partnerId(), c.counterpartCompanyId());
  }

  @PostMapping("/perimeters/{id}/elimination-rules")
  void rule(@PathVariable UUID id, @RequestBody RuleCommand c) {
    consolidation.addEliminationRule(id, c.accountPrefix(), c.label());
  }

  @Operation(summary = "Run a consolidation for a period (stored, never overwritten)")
  @PostMapping("/perimeters/{id}/runs")
  Map<String, Object> run(@PathVariable UUID id,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return consolidation.run(id, from, to);
  }

  @GetMapping("/perimeters/{id}/runs")
  List<Map<String, Object>> runs(@PathVariable UUID id) {
    return consolidation.runs(id);
  }

  @GetMapping("/runs/{runId}")
  Map<String, Object> summary(@PathVariable UUID runId) {
    return consolidation.summary(runId);
  }

  @GetMapping("/runs/{runId}/export")
  ResponseEntity<byte[]> export(@PathVariable UUID runId) {
    return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=consolidation-"
        + runId + ".csv").contentType(MediaType.parseMediaType("text/csv")).body(consolidation.export(runId));
  }
}
