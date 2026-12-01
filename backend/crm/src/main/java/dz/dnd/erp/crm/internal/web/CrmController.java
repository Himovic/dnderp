package dz.dnd.erp.crm.internal.web;

import dz.dnd.erp.crm.internal.CrmService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@RequestMapping("/api/v1/crm")
@Tag(name = "CRM", description = "Opportunities, pipeline, activities, conversion into customers")
class CrmController {

  private final CrmService crm;

  CrmController(CrmService crm) {
    this.crm = crm;
  }

  record Stage(String stage, String comment) {
  }

  record Outcome(String outcome) {
  }

  @GetMapping("/companies/{companyId}/opportunities")
  PageResponse<Map<String, Object>> list(@PathVariable UUID companyId, @RequestParam(required = false) String stage,
      @RequestParam(defaultValue = "false") boolean mine, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return crm.list(companyId, stage, mine, page, size);
  }

  @PostMapping("/companies/{companyId}/opportunities")
  Map<String, Object> create(@PathVariable UUID companyId, @RequestBody CrmService.OpportunityCommand c) {
    return crm.get(crm.create(companyId, c));
  }

  @GetMapping("/companies/{companyId}/pipeline")
  List<Map<String, Object>> pipeline(@PathVariable UUID companyId) {
    return crm.pipeline(companyId);
  }

  @GetMapping("/activities/mine")
  List<Map<String, Object>> myActivities() {
    return crm.myActivities();
  }

  @GetMapping("/opportunities/{id}")
  Map<String, Object> get(@PathVariable UUID id) {
    return crm.get(id);
  }

  @PostMapping("/opportunities/{id}/stage")
  Map<String, Object> stage(@PathVariable UUID id, @RequestBody Stage s) {
    return crm.moveTo(id, s.stage(), s.comment());
  }

  @PostMapping("/opportunities/{id}/activities")
  Map<String, Object> activity(@PathVariable UUID id, @RequestBody CrmService.ActivityCommand c) {
    return crm.planActivity(id, c);
  }

  @PostMapping("/activities/{id}/done")
  Map<String, Object> done(@PathVariable UUID id, @RequestBody(required = false) Outcome o) {
    return crm.completeActivity(id, o == null ? null : o.outcome());
  }

  @PostMapping("/opportunities/{id}/convert")
  @Operation(summary = "Convert into a customer (draft partner validated by the data owner); the opportunity is won")
  Map<String, Object> convert(@PathVariable UUID id, @RequestBody CrmService.Conversion c) {
    return crm.convert(id, c);
  }
}
