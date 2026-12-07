package dz.dnd.erp.inventory.internal.web;

import dz.dnd.erp.inventory.internal.ExpiryService;
import dz.dnd.erp.inventory.internal.ValuationService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Stock valuation (revaluations, valuations at a date, cost history) and expiry history. */
@RestController("inventoryValuationController")
@RequestMapping("/api/v1/inventory")
@Tag(name = "Inventory - Valuation and expiry")
class ValuationController {

  /** Decision with a comment. */
  record Decision(String comment) {
  }

  /** Expiry date correction. */
  record ExpiryRequest(LocalDate newExpiry, String reason) {
  }

  private final ValuationService valuation;
  private final ExpiryService expiry;

  ValuationController(ValuationService valuation, ExpiryService expiry) {
    this.valuation = valuation;
    this.expiry = expiry;
  }

  // revaluations

  @PostMapping("/companies/{companyId}/revaluations")
  @Operation(summary = "Request a revaluation of the average cost of an item (validated by another user)")
  Map<String, Object> requestRevaluation(@PathVariable UUID companyId,
      @RequestBody ValuationService.RevaluationCommand cmd) {
    return valuation.requestRevaluation(companyId, cmd);
  }

  @GetMapping("/companies/{companyId}/revaluations")
  PageResponse<Map<String, Object>> revaluations(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return valuation.revaluations(companyId, status, page, size);
  }

  @GetMapping("/revaluations/{id}")
  Map<String, Object> revaluation(@PathVariable UUID id) {
    return valuation.revaluation(id);
  }

  @PostMapping("/revaluations/{id}/approve")
  Map<String, Object> approveRevaluation(@PathVariable UUID id, @RequestBody(required = false) Decision d) {
    return valuation.approveRevaluation(id, d == null ? null : d.comment());
  }

  @PostMapping("/revaluations/{id}/reject")
  Map<String, Object> rejectRevaluation(@PathVariable UUID id, @RequestBody Decision d) {
    return valuation.rejectRevaluation(id, d.comment());
  }

  // valuations

  @PostMapping("/companies/{companyId}/valuations")
  @Operation(summary = "Value the stock now and reconcile it with the stock accounts")
  Map<String, Object> runValuation(@PathVariable UUID companyId) {
    return valuation.run(companyId);
  }

  @GetMapping("/companies/{companyId}/valuations")
  PageResponse<Map<String, Object>> valuations(@PathVariable UUID companyId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return valuation.valuations(companyId, page, size);
  }

  @GetMapping("/valuations/{id}")
  Map<String, Object> valuationRun(@PathVariable UUID id) {
    return valuation.valuation(id);
  }

  @GetMapping("/valuations/{id}/lines")
  PageResponse<Map<String, Object>> valuationLines(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return valuation.valuationLines(id, page, size);
  }

  @PostMapping("/valuations/{id}/validate")
  @Operation(summary = "Validate a reconciled valuation (another user than the one who ran it)")
  Map<String, Object> validateValuation(@PathVariable UUID id) {
    return valuation.validate(id);
  }

  @GetMapping("/companies/{companyId}/items/{itemId}/cost-history")
  PageResponse<Map<String, Object>> costHistory(@PathVariable UUID companyId, @PathVariable UUID itemId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return valuation.costHistory(companyId, itemId, page, size);
  }

  // expiry

  @PostMapping("/lots/{lotId}/expiry-changes")
  @Operation(summary = "Request a correction of the expiry date of a lot (validated by another quality user)")
  Map<String, Object> requestExpiryChange(@PathVariable UUID lotId, @RequestBody ExpiryRequest r) {
    return expiry.requestChange(lotId, r.newExpiry(), r.reason());
  }

  @GetMapping("/lots/{lotId}/expiry-history")
  Map<String, Object> lotExpiryHistory(@PathVariable UUID lotId) {
    return expiry.lotHistory(lotId);
  }

  @GetMapping("/lots/{lotId}/expiry-changes")
  List<Map<String, Object>> expiryChanges(@PathVariable UUID lotId) {
    return expiry.changes(lotId);
  }

  @PostMapping("/expiry-changes/{id}/approve")
  Map<String, Object> approveExpiryChange(@PathVariable UUID id, @RequestBody(required = false) Decision d) {
    return expiry.approveChange(id, d == null ? null : d.comment());
  }

  @PostMapping("/expiry-changes/{id}/reject")
  Map<String, Object> rejectExpiryChange(@PathVariable UUID id, @RequestBody Decision d) {
    return expiry.rejectChange(id, d.comment());
  }

  @GetMapping("/companies/{companyId}/expiry-events")
  PageResponse<Map<String, Object>> expiryEvents(@PathVariable UUID companyId,
      @RequestParam(required = false) UUID lotId, @RequestParam(required = false) String type,
      @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return expiry.history(companyId, lotId, type, from, to, page, size);
  }

  @PostMapping("/companies/{companyId}/expiry-events/run")
  @Operation(summary = "Run the expiry job now (alerts, expiries, automatic block)")
  Map<String, Object> runExpiry(@PathVariable UUID companyId) {
    return Map.of("events", expiry.processNow(companyId));
  }
}
