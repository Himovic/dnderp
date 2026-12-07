package dz.dnd.erp.sales.internal.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.sales.internal.SalesAnalysisService;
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

/** Sales analyses (by customer, item, channel, salesperson, month) reconciled with the ledger, and customer history. */
@RestController("salesAnalysisController")
@RequestMapping("/api/v1/sales")
@Tag(name = "Sales - Analysis")
class SalesAnalysisController {

  /** Analysis request: a saved view or an ad hoc dimension. */
  record RunRequest(UUID viewId, String dimension, LocalDate from, LocalDate to) {
  }

  private final SalesAnalysisService analysis;

  SalesAnalysisController(SalesAnalysisService analysis) {
    this.analysis = analysis;
  }

  @GetMapping("/companies/{companyId}/analysis-views")
  List<Map<String, Object>> views(@PathVariable UUID companyId) {
    return analysis.views(companyId);
  }

  @PostMapping("/companies/{companyId}/analysis-views")
  @Operation(summary = "Create or update a saved analysis (dimension, N-1 comparison, low-margin threshold)")
  Map<String, Object> saveView(@PathVariable UUID companyId, @RequestBody SalesAnalysisService.ViewCommand cmd) {
    return analysis.saveView(companyId, cmd);
  }

  @PostMapping("/companies/{companyId}/analyses")
  @Operation(summary = "Run an analysis, reconcile it with the posted revenue and keep it in the history")
  Map<String, Object> run(@PathVariable UUID companyId, @RequestBody RunRequest r) {
    return analysis.run(companyId, r.viewId(), r.dimension(), r.from(), r.to());
  }

  @GetMapping("/companies/{companyId}/analyses")
  PageResponse<Map<String, Object>> runs(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return analysis.runs(companyId, page, size);
  }

  @GetMapping("/companies/{companyId}/analyses/lines")
  @Operation(summary = "Invoice lines behind one row of an analysis")
  PageResponse<Map<String, Object>> drill(@PathVariable UUID companyId, @RequestParam String dimension,
      @RequestParam String key, @RequestParam LocalDate from, @RequestParam LocalDate to,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return analysis.drill(companyId, dimension, key, from, to, page, size);
  }

  @GetMapping("/analyses/{id}")
  Map<String, Object> get(@PathVariable UUID id) {
    return analysis.get(id);
  }

  @PostMapping("/analyses/{id}/freeze")
  @Operation(summary = "Freeze a reconciled analysis (another user than the one who ran it)")
  Map<String, Object> freeze(@PathVariable UUID id) {
    return analysis.freeze(id);
  }

  @GetMapping("/companies/{companyId}/customers/{customerId}/history")
  @Operation(summary = "Customer history: orders, deliveries, invoices, credit notes, receipts, dunning, changes")
  Map<String, Object> customerHistory(@PathVariable UUID companyId, @PathVariable UUID customerId) {
    return analysis.customerHistory(companyId, customerId);
  }
}
