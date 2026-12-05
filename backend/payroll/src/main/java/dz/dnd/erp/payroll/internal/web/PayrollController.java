package dz.dnd.erp.payroll.internal.web;

import dz.dnd.erp.payroll.internal.PayrollService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payroll")
@Tag(name = "Payroll", description = "Variable elements, payroll runs, payslips, salary transfer, CNAS declaration")
class PayrollController {

  private final PayrollService payroll;

  PayrollController(PayrollService payroll) {
    this.payroll = payroll;
  }

  record Justification(String justification) {
  }

  @PostMapping("/companies/{companyId}/elements")
  @Operation(summary = "Variable element of a month (overtime capped, PCI 2)")
  Map<String, Object> element(@PathVariable UUID companyId, @RequestParam LocalDate period,
      @RequestBody PayrollService.Element e) {
    return Map.of("id", payroll.addElement(companyId, period, e));
  }

  @GetMapping("/companies/{companyId}/runs")
  PageResponse<Map<String, Object>> runs(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return payroll.runs(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/runs")
  @Operation(summary = "Compute (or recompute until validated) the payroll of a month")
  Map<String, Object> compute(@PathVariable UUID companyId, @RequestParam LocalDate period) {
    return payroll.compute(companyId, period);
  }

  @GetMapping("/runs/{id}")
  Map<String, Object> run(@PathVariable UUID id) {
    return payroll.run(id);
  }

  @PostMapping("/runs/{id}/validation")
  @Operation(summary = "Validation by another user, variation M/M-1 justified, posting (PCI 2)")
  Map<String, Object> validate(@PathVariable UUID id, @RequestBody Justification j) {
    return payroll.validate(id, j.justification());
  }

  @PostMapping("/runs/{id}/payment")
  @Operation(summary = "Salary transfer by treasury, never by the calculator (PCI 2)")
  Map<String, Object> pay(@PathVariable UUID id) {
    return payroll.pay(id);
  }

  @GetMapping(value = "/runs/{id}/transfer-file", produces = "text/csv")
  String transfer(@PathVariable UUID id) {
    return payroll.transferFile(id);
  }

  @GetMapping(value = "/runs/{id}/cnas-declaration", produces = "text/csv")
  String cnas(@PathVariable UUID id) {
    return payroll.cnasDeclaration(id);
  }

  @GetMapping(value = "/payslips/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
  Map<String, Object> payslip(@PathVariable UUID id) {
    return payroll.payslip(id);
  }

  @GetMapping("/companies/{companyId}/my-payslips")
  List<Map<String, Object>> mine(@PathVariable UUID companyId) {
    return payroll.myPayslips(companyId);
  }
}
