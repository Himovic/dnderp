package dz.dnd.erp.ai.internal.web;

import dz.dnd.erp.ai.internal.AssistantService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.math.BigDecimal;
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
@RequestMapping("/api/v1/ai")
@Tag(name = "AI assistant", description = "Forecasts, anomalies and invoice extraction proposed by the AI service, "
    + "accepted or rejected by the user")
class AiController {

  private final AssistantService assistant;

  AiController(AssistantService assistant) {
    this.assistant = assistant;
  }

  record Decision(String comment, BigDecimal value) {
  }

  @GetMapping("/status")
  @Operation(summary = "Availability of the AI service")
  Map<String, Object> status() {
    return assistant.status();
  }

  @PostMapping("/companies/{companyId}/kpis/{code}/forecast")
  @Operation(summary = "Propose a forecast of a KPI from its monthly history")
  Map<String, Object> forecast(@PathVariable UUID companyId, @PathVariable String code,
      @RequestParam(defaultValue = "3") int horizon) {
    return assistant.forecastKpi(companyId, code, horizon);
  }

  @PostMapping("/companies/{companyId}/kpis/{code}/anomalies")
  @Operation(summary = "Propose the unusual values of a KPI history")
  Map<String, Object> anomalies(@PathVariable UUID companyId, @PathVariable String code) {
    return assistant.anomaliesKpi(companyId, code);
  }

  @PostMapping(value = "/companies/{companyId}/invoice-extraction", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(summary = "Propose the fields of a supplier invoice read from its PDF")
  Map<String, Object> extract(@PathVariable UUID companyId, @RequestPart("file") MultipartFile file)
      throws IOException {
    return assistant.extractInvoice(companyId, file.getOriginalFilename(), file.getBytes());
  }

  @GetMapping("/companies/{companyId}/suggestions")
  @Operation(summary = "Proposals of the assistant")
  PageResponse<Map<String, Object>> list(@PathVariable UUID companyId, @RequestParam(required = false) String kind,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return assistant.list(companyId, kind, status, page, size);
  }

  @GetMapping("/suggestions/{id}")
  @Operation(summary = "A proposal with its result")
  Map<String, Object> get(@PathVariable UUID id) {
    return assistant.get(id);
  }

  @PostMapping("/suggestions/{id}/accept")
  @Operation(summary = "Accept a proposal (forecast: KPI target change request validated by another user)")
  Map<String, Object> accept(@PathVariable UUID id, @RequestBody Decision d) {
    return assistant.accept(id, d.comment(), d.value());
  }

  @PostMapping("/suggestions/{id}/reject")
  @Operation(summary = "Reject a proposal")
  Map<String, Object> reject(@PathVariable UUID id, @RequestBody Decision d) {
    return assistant.reject(id, d.comment());
  }
}
