package dz.dnd.erp.budget.internal.web;

import dz.dnd.erp.budget.BudgetControl;
import dz.dnd.erp.budget.internal.BudgetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/budget")
@Tag(name = "Budget", description = "Budget versions, control, commitments, overruns, budget vs actual")
class BudgetController {

  private final BudgetService budgets;

  BudgetController(BudgetService budgets) {
    this.budgets = budgets;
  }

  record VersionCommand(int fiscalYear, String code, String label, UUID basedOn, BigDecimal percentChange) {
  }

  record OverrideCommand(int fiscalYear, String accountPrefix, String costCenter, BigDecimal amount, String reason) {
  }

  record Decision(boolean approved, String comment) {
  }

  @GetMapping("/companies/{companyId}/versions")
  List<Map<String, Object>> versions(@PathVariable UUID companyId, @RequestParam int fiscalYear) {
    return budgets.versions(companyId, fiscalYear);
  }

  @PostMapping("/companies/{companyId}/versions")
  Map<String, UUID> create(@PathVariable UUID companyId, @RequestBody VersionCommand c) {
    return Map.of("id", budgets.createVersion(companyId, c.fiscalYear(), c.code(), c.label(), c.basedOn(),
        c.percentChange()));
  }

  @PutMapping("/versions/{id}/lines")
  void saveLines(@PathVariable UUID id, @RequestBody List<BudgetService.LineCommand> lines) {
    budgets.saveLines(id, lines);
  }

  @PostMapping("/versions/{id}/submit")
  void submit(@PathVariable UUID id) {
    budgets.submit(id);
  }

  @Operation(summary = "Approve a submitted version (another user than the preparer); it becomes the reference")
  @PostMapping("/versions/{id}/approve")
  void approve(@PathVariable UUID id) {
    budgets.approve(id);
  }

  @GetMapping("/companies/{companyId}/availability")
  BudgetControl.Availability availability(@PathVariable UUID companyId, @RequestParam String account,
      @RequestParam(required = false) String costCenter,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return budgets.availability(companyId, account, costCenter, date);
  }

  @PostMapping("/companies/{companyId}/overrides")
  Map<String, UUID> requestOverride(@PathVariable UUID companyId, @RequestBody OverrideCommand c) {
    return Map.of("id", budgets.requestOverride(companyId, c.fiscalYear(), c.accountPrefix(), c.costCenter(),
        c.amount(), c.reason()));
  }

  @PostMapping("/overrides/{id}/decision")
  void decide(@PathVariable UUID id, @RequestBody Decision d) {
    budgets.decideOverride(id, d.approved(), d.comment());
  }

  @GetMapping("/companies/{companyId}/budget-vs-actual")
  List<Map<String, Object>> budgetVsActual(@PathVariable UUID companyId, @RequestParam int fiscalYear,
      @RequestParam(defaultValue = "12") int toMonth) {
    return budgets.budgetVsActual(companyId, fiscalYear, toMonth);
  }
}
