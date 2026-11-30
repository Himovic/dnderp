package dz.dnd.erp.treasury.internal.web;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.treasury.internal.TreasuryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/treasury")
@Tag(name = "Treasury", description = "Banks, statements, reconciliation, payments, cheques, forecast")
class TreasuryController {

  private final TreasuryService treasury;

  TreasuryController(TreasuryService treasury) {
    this.treasury = treasury;
  }

  record BankAccountCommand(String code, String bankName, String rib, String currency, String glAccount) {
  }

  record MandateCommand(String username, BigDecimal maxAmount, LocalDate validFrom, LocalDate validTo) {
  }

  record ProposalCommand(UUID bankAccountId, LocalDate dueUntil, LocalDate executionDate) {
  }

  record InstrumentCommand(String kind, String direction, String number, String bank, UUID partnerId,
      BigDecimal amount, LocalDate dueDate) {
  }

  record ForecastCommand(LocalDate date, BigDecimal amount, String category, String label) {
  }

  @GetMapping("/companies/{companyId}/bank-accounts")
  List<Map<String, Object>> bankAccounts(@PathVariable UUID companyId) {
    return treasury.bankAccounts(companyId);
  }

  @PostMapping("/companies/{companyId}/bank-accounts")
  Map<String, UUID> createBankAccount(@PathVariable UUID companyId, @RequestBody BankAccountCommand c) {
    return Map.of("id", treasury.createBankAccount(companyId, c.code(), c.bankName(), c.rib(), c.currency(),
        c.glAccount()));
  }

  @PostMapping("/bank-accounts/{id}/mandates")
  Map<String, UUID> grantMandate(@PathVariable UUID id, @RequestBody MandateCommand c) {
    return Map.of("id", treasury.grantMandate(id, c.username(), c.maxAmount(), c.validFrom(), c.validTo()));
  }

  @GetMapping("/statement-formats")
  List<Map<String, Object>> formats() {
    return treasury.statementFormats();
  }

  @Operation(summary = "Import a bank statement file and run the automatic reconciliation")
  @PostMapping(path = "/bank-accounts/{id}/statements", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  Map<String, Object> importStatement(@PathVariable UUID id, @RequestParam String format,
      @RequestParam MultipartFile file) throws IOException {
    return treasury.importStatement(id, format, file.getOriginalFilename(), file.getBytes());
  }

  @PostMapping("/bank-accounts/{id}/auto-reconcile")
  Map<String, Integer> autoReconcile(@PathVariable UUID id) {
    return Map.of("matched", treasury.autoReconcile(id));
  }

  @PostMapping("/statement-lines/{id}/match/{ledgerLineId}")
  void manualMatch(@PathVariable UUID id, @PathVariable UUID ledgerLineId) {
    treasury.manualMatch(id, ledgerLineId);
  }

  @PostMapping("/statement-lines/{id}/book-fees")
  Ledger.PostedEntry bookFees(@PathVariable UUID id, @RequestParam(required = false) String costCenter) {
    return treasury.bookBankFees(id, costCenter);
  }

  @GetMapping("/bank-accounts/{id}/reconciliation")
  Map<String, Object> reconciliation(@PathVariable UUID id,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
    return treasury.reconciliationReport(id, asOf);
  }

  @Operation(summary = "Payment proposal: supplier items due, one line per supplier (verified RIB only)")
  @PostMapping("/companies/{companyId}/payment-orders")
  Map<String, Object> propose(@PathVariable UUID companyId, @RequestBody ProposalCommand c) {
    return treasury.order(treasury.proposePayments(companyId, c.bankAccountId(), c.dueUntil(), c.executionDate()));
  }

  @GetMapping("/companies/{companyId}/payment-orders")
  PageResponse<Map<String, Object>> orders(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return treasury.orders(companyId, page, size);
  }

  @GetMapping("/payment-orders/{id}")
  Map<String, Object> order(@PathVariable UUID id) {
    return treasury.order(id);
  }

  @Operation(summary = "Sign a payment order (two distinct signatories with a sufficient mandate)")
  @PostMapping("/payment-orders/{id}/sign")
  Map<String, Object> sign(@PathVariable UUID id) {
    return treasury.sign(id);
  }

  @Operation(summary = "Execute an approved order: postings, lettering and transfer file")
  @PostMapping("/payment-orders/{id}/execute")
  ResponseEntity<byte[]> execute(@PathVariable UUID id) {
    return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=virements-" + id + ".csv")
        .contentType(MediaType.parseMediaType("text/csv")).body(treasury.execute(id));
  }

  @PostMapping("/companies/{companyId}/instruments")
  Map<String, UUID> registerInstrument(@PathVariable UUID companyId, @RequestBody InstrumentCommand c) {
    return Map.of("id", treasury.registerInstrument(companyId, c.kind(), c.direction(), c.number(), c.bank(),
        c.partnerId(), c.amount(), c.dueDate()));
  }

  @PostMapping("/instruments/{id}/status/{status}")
  void instrumentStatus(@PathVariable UUID id, @PathVariable String status) {
    treasury.changeInstrumentStatus(id, status);
  }

  @PostMapping("/companies/{companyId}/forecast-lines")
  Map<String, UUID> addForecast(@PathVariable UUID companyId, @RequestBody ForecastCommand c) {
    return Map.of("id", treasury.addForecastLine(companyId, c.date(), c.amount(), c.category(), c.label()));
  }

  @GetMapping("/companies/{companyId}/forecast")
  List<Map<String, Object>> forecast(@PathVariable UUID companyId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return treasury.forecast(companyId, from, to);
  }
}
