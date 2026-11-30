package dz.dnd.erp.purchasing.internal.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.purchasing.internal.InsightService;
import dz.dnd.erp.purchasing.internal.InvoiceService;
import dz.dnd.erp.purchasing.internal.OrderService;
import dz.dnd.erp.purchasing.internal.ReceiptService;
import dz.dnd.erp.purchasing.internal.RequisitionService;
import dz.dnd.erp.purchasing.internal.SourcingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/purchasing")
@Tag(name = "Purchasing (P2P)", description = "Requisitions, sourcing, contracts, orders, receipts, invoices")
class PurchasingController {

  private final RequisitionService requisitions;
  private final SourcingService sourcing;
  private final OrderService orders;
  private final ReceiptService receipts;
  private final InvoiceService invoices;
  private final InsightService insight;

  PurchasingController(RequisitionService requisitions, SourcingService sourcing, OrderService orders,
      ReceiptService receipts, InvoiceService invoices, InsightService insight) {
    this.requisitions = requisitions;
    this.sourcing = sourcing;
    this.orders = orders;
    this.receipts = receipts;
    this.invoices = invoices;
    this.insight = insight;
  }

  record Reason(String reason) {
  }

  record RfqCommand(UUID requisitionId, LocalDate deadline) {
  }

  record AwardCommand(UUID quoteId, String reason) {
  }

  record QualityCommand(boolean accepted, String note) {
  }

  record EvaluationCommand(UUID supplierId, LocalDate from, LocalDate to, BigDecimal manualScore, String comment) {
  }

  // ---- requisitions (PCI 0, PCI 1)

  @GetMapping("/companies/{companyId}/requisitions")
  PageResponse<Map<String, Object>> requisitions(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "false") boolean mine,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return requisitions.list(companyId, status, mine, page, size);
  }

  @PostMapping("/companies/{companyId}/requisitions")
  Map<String, Object> createRequisition(@PathVariable UUID companyId,
      @RequestBody RequisitionService.RequisitionCommand c) {
    return requisitions.get(requisitions.create(companyId, c));
  }

  @GetMapping("/requisitions/{id}")
  Map<String, Object> requisition(@PathVariable UUID id) {
    return requisitions.get(id);
  }

  @PutMapping("/requisitions/{id}")
  Map<String, Object> updateRequisition(@PathVariable UUID id, @RequestBody RequisitionService.RequisitionCommand c) {
    requisitions.update(id, c);
    return requisitions.get(id);
  }

  @Operation(summary = "Submit a requisition to its approval circuit (thresholds are parameters)")
  @PostMapping("/requisitions/{id}/submit")
  Map<String, Object> submit(@PathVariable UUID id) {
    return requisitions.submit(id);
  }

  @PostMapping("/requisitions/{id}/cancel")
  void cancelRequisition(@PathVariable UUID id, @RequestBody Reason r) {
    requisitions.cancel(id, r.reason());
  }

  // ---- sourcing (PCI 2) and contracts

  @GetMapping("/companies/{companyId}/rfqs")
  PageResponse<Map<String, Object>> rfqs(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return sourcing.rfqs(companyId, page, size);
  }

  @PostMapping("/rfqs")
  Map<String, Object> createRfq(@RequestBody RfqCommand c) {
    return sourcing.comparison(sourcing.createRfq(c.requisitionId(), c.deadline()));
  }

  @GetMapping("/rfqs/{id}")
  Map<String, Object> comparison(@PathVariable UUID id) {
    return sourcing.comparison(id);
  }

  @PostMapping("/rfqs/{id}/quotes")
  Map<String, Object> addQuote(@PathVariable UUID id, @RequestBody SourcingService.QuoteCommand q) {
    sourcing.addQuote(id, q);
    return sourcing.comparison(id);
  }

  @Operation(summary = "Award a consultation (minimum number of quotes, motivated decision)")
  @PostMapping("/rfqs/{id}/award")
  Map<String, Object> award(@PathVariable UUID id, @RequestBody AwardCommand c) {
    return sourcing.award(id, c.quoteId(), c.reason());
  }

  @GetMapping("/companies/{companyId}/contracts")
  PageResponse<Map<String, Object>> contracts(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return sourcing.contracts(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/contracts")
  Map<String, UUID> createContract(@PathVariable UUID companyId, @RequestBody SourcingService.ContractCommand c) {
    return Map.of("id", sourcing.createContract(companyId, c));
  }

  @PostMapping("/contracts/{id}/validate")
  void validateContract(@PathVariable UUID id) {
    sourcing.validateContract(id);
  }

  // ---- purchase orders (PCI 3)

  @GetMapping("/companies/{companyId}/orders")
  PageResponse<Map<String, Object>> orders(@PathVariable UUID companyId, @RequestParam(required = false) String status,
      @RequestParam(required = false) UUID supplierId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return orders.list(companyId, status, supplierId, page, size);
  }

  @Operation(summary = "Issue a purchase order from an approved requisition")
  @PostMapping("/companies/{companyId}/orders")
  Map<String, Object> createOrder(@PathVariable UUID companyId, @RequestBody OrderService.OrderCommand c) {
    return orders.get(orders.create(companyId, c));
  }

  @GetMapping("/orders/{id}")
  Map<String, Object> order(@PathVariable UUID id) {
    return orders.get(id);
  }

  @PostMapping("/orders/{id}/cancel")
  void cancelOrder(@PathVariable UUID id, @RequestBody Reason r) {
    orders.cancel(id, r.reason());
  }

  @PostMapping("/orders/{id}/close")
  void closeOrder(@PathVariable UUID id, @RequestBody Reason r) {
    orders.close(id, r.reason());
  }

  @GetMapping("/companies/{companyId}/backorders")
  PageResponse<Map<String, Object>> backorders(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return orders.backorders(companyId, page, size);
  }

  // ---- receipts (PCI 4)

  @Operation(summary = "Record a goods receipt (partial receipts allowed, quality quarantine)")
  @PostMapping("/orders/{id}/receipts")
  Map<String, Object> receive(@PathVariable UUID id, @RequestBody ReceiptService.ReceiptCommand c) {
    return receipts.get(receipts.receive(id, c));
  }

  @GetMapping("/receipts/{id}")
  Map<String, Object> receipt(@PathVariable UUID id) {
    return receipts.get(id);
  }

  @PostMapping("/receipt-lines/{id}/quality")
  void quality(@PathVariable UUID id, @RequestBody QualityCommand c) {
    receipts.qualityDecision(id, c.accepted(), c.note());
  }

  @GetMapping("/companies/{companyId}/quarantine")
  PageResponse<Map<String, Object>> quarantine(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return receipts.quarantine(companyId, page, size);
  }

  // ---- invoices (PCI 5)

  @GetMapping("/companies/{companyId}/invoices")
  PageResponse<Map<String, Object>> invoices(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return invoices.list(companyId, status, page, size);
  }

  @Operation(summary = "Record a supplier invoice and run the three-way match")
  @PostMapping("/orders/{id}/invoices")
  Map<String, Object> recordInvoice(@PathVariable UUID id, @RequestBody InvoiceService.InvoiceCommand c) {
    return invoices.get(invoices.record(id, c));
  }

  @GetMapping("/invoices/{id}")
  Map<String, Object> invoice(@PathVariable UUID id) {
    return invoices.get(id);
  }

  @PostMapping("/invoices/{id}/accept-exception")
  Map<String, Object> acceptException(@PathVariable UUID id, @RequestBody Reason r) {
    invoices.acceptException(id, r.reason());
    return invoices.get(id);
  }

  @Operation(summary = "BAP (bon à payer) by another user; posts the invoice")
  @PostMapping("/invoices/{id}/approve")
  Map<String, Object> approve(@PathVariable UUID id) {
    return invoices.approve(id);
  }

  @PostMapping("/invoices/{id}/credit-notes")
  Map<String, Object> creditNote(@PathVariable UUID id, @RequestBody InvoiceService.CreditNoteCommand c) {
    return invoices.get(invoices.creditNote(id, c));
  }

  @PostMapping("/invoices/{id}/cancel")
  void cancelInvoice(@PathVariable UUID id, @RequestBody Reason r) {
    invoices.cancel(id, r.reason());
  }

  // ---- insight

  @GetMapping("/companies/{companyId}/price-history")
  List<Map<String, Object>> priceHistory(@PathVariable UUID companyId, @RequestParam UUID itemId,
      @RequestParam(required = false) UUID supplierId) {
    return insight.priceHistory(companyId, itemId, supplierId);
  }

  @PostMapping("/companies/{companyId}/evaluations")
  Map<String, Object> evaluate(@PathVariable UUID companyId, @RequestBody EvaluationCommand c) {
    return insight.evaluate(companyId, c.supplierId(), c.from(), c.to(), c.manualScore(), c.comment());
  }

  @GetMapping("/suppliers/{supplierId}/evaluations")
  List<Map<String, Object>> evaluations(@PathVariable UUID supplierId) {
    return insight.evaluations(supplierId);
  }

  @GetMapping("/companies/{companyId}/alerts")
  List<Map<String, Object>> alerts(@PathVariable UUID companyId) {
    return insight.alerts(companyId);
  }
}
