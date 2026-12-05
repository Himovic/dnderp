package dz.dnd.erp.expenses.internal.web;

import dz.dnd.erp.expenses.internal.ExpenseService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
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
@RequestMapping("/api/v1/expenses")
@Tag(name = "Expenses", description = "Expense reports: lines, receipts, approval, accounting control, reimbursement")
class ExpensesController {

  private final ExpenseService expenses;

  ExpensesController(ExpenseService expenses) {
    this.expenses = expenses;
  }

  record Title(String title) {
  }

  record Decision(boolean approve, String comment) {
  }

  @GetMapping("/companies/{companyId}/reports")
  PageResponse<Map<String, Object>> list(@PathVariable UUID companyId, @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "false") boolean mine, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return expenses.list(companyId, status, mine, page, size);
  }

  @PostMapping("/companies/{companyId}/reports")
  Map<String, Object> create(@PathVariable UUID companyId, @RequestBody Title t) {
    return expenses.get(expenses.create(companyId, t.title()));
  }

  @GetMapping("/reports/{id}")
  Map<String, Object> get(@PathVariable UUID id) {
    return expenses.get(id);
  }

  @PostMapping("/reports/{id}/lines")
  Map<String, Object> line(@PathVariable UUID id, @RequestBody ExpenseService.Line l) {
    return expenses.addLine(id, l);
  }

  @org.springframework.web.bind.annotation.DeleteMapping("/reports/{id}/lines/{lineId}")
  Map<String, Object> removeLine(@PathVariable UUID id, @PathVariable UUID lineId) {
    return expenses.removeLine(id, lineId);
  }

  @PostMapping(value = "/reports/{id}/lines/{lineId}/receipt", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  Map<String, Object> receipt(@PathVariable UUID id, @PathVariable UUID lineId,
      @RequestPart("file") MultipartFile file) throws IOException {
    return expenses.attachReceipt(id, lineId, file.getOriginalFilename(), file.getContentType(), file.getBytes());
  }

  @PostMapping("/reports/{id}/submit")
  @Operation(summary = "Submission: receipts and over-limit justifications mandatory")
  Map<String, Object> submit(@PathVariable UUID id) {
    return expenses.submit(id);
  }

  @PostMapping("/reports/{id}/approval")
  @Operation(summary = "Approval by the manager, never by the requester")
  Map<String, Object> approve(@PathVariable UUID id, @RequestBody Decision d) {
    return expenses.approve(id, d.approve(), d.comment());
  }

  @PostMapping("/reports/{id}/control")
  @Operation(summary = "Accounting control and posting")
  Map<String, Object> check(@PathVariable UUID id) {
    return expenses.check(id);
  }

  @PostMapping("/reports/{id}/payment")
  @Operation(summary = "Reimbursement by treasury, another user than the approver and the controller")
  Map<String, Object> pay(@PathVariable UUID id) {
    return expenses.pay(id);
  }
}
