package dz.dnd.erp.sales.internal.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.sales.SalesOrders;
import dz.dnd.erp.sales.internal.CollectionService;
import dz.dnd.erp.sales.internal.DeliveryService;
import dz.dnd.erp.sales.internal.InvoiceService;
import dz.dnd.erp.sales.internal.OrderService;
import dz.dnd.erp.sales.internal.PricingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/sales")
@Tag(name = "Sales (O2C)", description = "Price lists, orders, credit control, deliveries, invoices, credit notes, "
    + "collections")
class SalesController {

  private final PricingService pricing;
  private final OrderService orders;
  private final DeliveryService deliveries;
  private final InvoiceService invoices;
  private final CollectionService collections;

  SalesController(PricingService pricing, OrderService orders, DeliveryService deliveries, InvoiceService invoices,
      CollectionService collections) {
    this.pricing = pricing;
    this.orders = orders;
    this.deliveries = deliveries;
    this.invoices = invoices;
    this.collections = collections;
  }

  record Reason(String reason) {
  }

  record Comment(String comment) {
  }

  record DiscountRule(String priceGroup, UUID itemId, BigDecimal maxPct, LocalDate validFrom, LocalDate validTo) {
  }

  record Promotion(String code, String label, UUID itemId, BigDecimal pct, LocalDate validFrom, LocalDate validTo) {
  }

  record CreditNoteCommand(String reason, List<InvoiceService.CreditLine> lines) {
  }

  // ---- prices (PCI 0)

  @GetMapping("/companies/{companyId}/price-lists")
  PageResponse<Map<String, Object>> priceLists(@PathVariable UUID companyId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return pricing.priceLists(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/price-lists")
  Map<String, Object> createPriceList(@PathVariable UUID companyId, @RequestBody PricingService.PriceListCommand c) {
    return pricing.priceList(pricing.createPriceList(companyId, c));
  }

  @GetMapping("/price-lists/{id}")
  Map<String, Object> priceList(@PathVariable UUID id) {
    return pricing.priceList(id);
  }

  @PutMapping("/price-lists/{id}/prices")
  Map<String, Object> prices(@PathVariable UUID id, @RequestBody List<PricingService.PriceLine> prices) {
    pricing.updatePrices(id, prices);
    return pricing.priceList(id);
  }

  @PostMapping("/price-lists/{id}/activate")
  @Operation(summary = "Activate a price list (another user than its author)")
  Map<String, Object> activate(@PathVariable UUID id) {
    pricing.activate(id);
    return pricing.priceList(id);
  }

  @GetMapping("/companies/{companyId}/grid")
  Map<String, Object> grid(@PathVariable UUID companyId) {
    return pricing.grid(companyId);
  }

  @PostMapping("/companies/{companyId}/discount-rules")
  Map<String, Object> discountRule(@PathVariable UUID companyId, @RequestBody DiscountRule r) {
    pricing.addDiscountRule(companyId, r.priceGroup(), r.itemId(), r.maxPct(), r.validFrom(), r.validTo());
    return pricing.grid(companyId);
  }

  @PostMapping("/companies/{companyId}/promotions")
  Map<String, Object> promotion(@PathVariable UUID companyId, @RequestBody Promotion p) {
    pricing.addPromotion(companyId, p.code(), p.label(), p.itemId(), p.pct(), p.validFrom(), p.validTo());
    return pricing.grid(companyId);
  }

  @GetMapping("/companies/{companyId}/price")
  @Operation(summary = "Applicable price of an item for a customer")
  Map<String, Object> price(@PathVariable UUID companyId, @RequestParam UUID customerId, @RequestParam UUID itemId) {
    orders.requireRead();
    return pricing.resolve(companyId, customerId, itemId, LocalDate.now())
        .<Map<String, Object>>map(p -> Map.of("unitPrice", p.unitPrice(), "priceBasis", p.priceBasis(), "priceList",
            p.priceListCode(), "maxDiscount", pricing.maxDiscount(companyId, customerId, itemId, LocalDate.now())))
        .orElse(Map.of());
  }

  // ---- orders (PCI 0, 1, 2)

  @GetMapping("/companies/{companyId}/orders")
  PageResponse<Map<String, Object>> orders(@PathVariable UUID companyId, @RequestParam(required = false) String status,
      @RequestParam(required = false) UUID customerId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return orders.list(companyId, status, customerId, page, size);
  }

  @PostMapping("/companies/{companyId}/orders")
  Map<String, Object> createOrder(@PathVariable UUID companyId, @RequestBody SalesOrders.OrderRequest r) {
    return orders.get(orders.create(companyId, r));
  }

  @GetMapping("/orders/{id}")
  Map<String, Object> order(@PathVariable UUID id) {
    return orders.get(id);
  }

  @PostMapping("/orders/{id}/submit")
  @Operation(summary = "Discount grid and credit controls, then system allocation (FEFO)")
  Map<String, Object> submit(@PathVariable UUID id) {
    orders.submit(id);
    return orders.get(id);
  }

  @PostMapping("/orders/{id}/approve-discount")
  Map<String, Object> approveDiscount(@PathVariable UUID id, @RequestBody(required = false) Comment c) {
    orders.approveDiscount(id, c == null ? null : c.comment());
    return orders.get(id);
  }

  @PostMapping("/orders/{id}/release-credit")
  Map<String, Object> releaseCredit(@PathVariable UUID id, @RequestBody Reason r) {
    orders.releaseCredit(id, r.reason());
    return orders.get(id);
  }

  @PostMapping("/orders/{id}/allocate")
  @Operation(summary = "Allocate back-orders on the stock now available")
  Map<String, Object> allocate(@PathVariable UUID id) {
    return orders.allocate(id);
  }

  @PostMapping("/orders/{id}/cancel")
  Map<String, Object> cancel(@PathVariable UUID id, @RequestBody Reason r) {
    orders.cancel(id, r.reason());
    return orders.get(id);
  }

  @GetMapping("/companies/{companyId}/backorders")
  List<Map<String, Object>> backorders(@PathVariable UUID companyId) {
    return orders.backorders(companyId);
  }

  // ---- deliveries (PCI 4)

  @GetMapping("/companies/{companyId}/deliveries")
  PageResponse<Map<String, Object>> deliveries(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return deliveries.list(companyId, status, page, size);
  }

  @GetMapping("/deliveries/{id}")
  Map<String, Object> delivery(@PathVariable UUID id) {
    return deliveries.get(id);
  }

  @PostMapping(value = "/deliveries/{id}/pod", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(summary = "Proof of delivery: signatory and scan of the signed delivery note")
  Map<String, Object> pod(@PathVariable UUID id, @RequestParam String signedBy,
      @RequestParam(required = false) String remarks, @RequestPart(value = "file", required = false) MultipartFile file)
      throws IOException {
    return deliveries.recordPod(id, signedBy, remarks, file == null ? null : file.getOriginalFilename(),
        file == null ? null : file.getContentType(), file == null ? null : file.getBytes());
  }

  // ---- invoices, credit notes (PCI 5, 6)

  @GetMapping("/companies/{companyId}/invoices")
  PageResponse<Map<String, Object>> invoices(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return invoices.list(companyId, status, page, size);
  }

  @PostMapping("/orders/{id}/invoice")
  @Operation(summary = "Invoice the delivered (signed) delivery notes of an order")
  Map<String, Object> invoice(@PathVariable UUID id) {
    return invoices.get(invoices.invoiceOrder(id));
  }

  @GetMapping("/invoices/{id}")
  Map<String, Object> invoiceDetail(@PathVariable UUID id) {
    return invoices.get(id);
  }

  @PostMapping("/invoices/{id}/credit-notes")
  Map<String, Object> creditNote(@PathVariable UUID id, @RequestBody CreditNoteCommand c) {
    return invoices.creditNote(invoices.createCreditNote(id, c.reason(), c.lines()));
  }

  @GetMapping("/companies/{companyId}/credit-notes")
  PageResponse<Map<String, Object>> creditNotes(@PathVariable UUID companyId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return invoices.creditNotes(companyId, page, size);
  }

  @GetMapping("/credit-notes/{id}")
  Map<String, Object> creditNoteDetail(@PathVariable UUID id) {
    return invoices.creditNote(id);
  }

  @PostMapping("/credit-notes/{id}/validate")
  Map<String, Object> validateCreditNote(@PathVariable UUID id) {
    return invoices.validateCreditNote(id);
  }

  // ---- collections (PCI 6, 7)

  @GetMapping("/companies/{companyId}/receipts")
  PageResponse<Map<String, Object>> receipts(@PathVariable UUID companyId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return collections.receipts(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/receipts")
  Map<String, Object> receive(@PathVariable UUID companyId, @RequestBody CollectionService.ReceiptCommand c) {
    return collections.receive(companyId, c);
  }

  @GetMapping("/companies/{companyId}/aging")
  List<Map<String, Object>> aging(@PathVariable UUID companyId, @RequestParam(required = false) LocalDate asOf) {
    return collections.aging(companyId, asOf);
  }

  @PostMapping("/companies/{companyId}/dunning")
  Map<String, Object> dunning(@PathVariable UUID companyId) {
    return Map.of("sent", collections.runDunningNow(companyId));
  }
}
