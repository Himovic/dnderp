package dz.dnd.erp.supplierportal.internal.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.purchasing.PurchaseOrders;
import dz.dnd.erp.supplierportal.internal.PortalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/supplierportal")
@Tag(name = "Supplier portal", description = "Supplier self-service (own orders, invoices, payments)")
class PortalController {

  private final PortalService portal;

  PortalController(PortalService portal) {
    this.portal = portal;
  }

  record GrantCommand(UUID partnerId) {
  }

  record ProcessCommand(boolean recorded, String note) {
  }

  record Reason(String reason) {
  }

  // ---- internal administration

  @GetMapping("/companies/{companyId}/accounts")
  List<Map<String, Object>> accounts(@PathVariable UUID companyId) {
    return portal.accounts(companyId);
  }

  @PutMapping("/companies/{companyId}/accounts/{username}")
  void grant(@PathVariable UUID companyId, @PathVariable String username, @RequestBody GrantCommand c) {
    portal.grant(companyId, username, c.partnerId());
  }

  @PostMapping("/accounts/{username}/revoke")
  void revoke(@PathVariable String username, @RequestBody Reason r) {
    portal.revoke(username, r.reason());
  }

  @GetMapping("/companies/{companyId}/submissions")
  PageResponse<Map<String, Object>> submissions(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return portal.submissions(companyId, status, page, size);
  }

  @PostMapping("/submissions/{id}/process")
  void process(@PathVariable UUID id, @RequestBody ProcessCommand c) {
    portal.process(id, c.recorded(), c.note());
  }

  // ---- supplier self-service (scoped to the caller's supplier)

  @GetMapping("/me")
  Map<String, Object> me() {
    return portal.profile();
  }

  @GetMapping("/me/orders")
  PageResponse<PurchaseOrders.OrderView> orders(@RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return portal.myOrders(page, size);
  }

  @GetMapping("/me/orders/{id}")
  PurchaseOrders.OrderView order(@PathVariable UUID id) {
    return portal.myOrder(id);
  }

  @PostMapping("/me/orders/{id}/confirm")
  void confirm(@PathVariable UUID id) {
    portal.confirm(id);
  }

  @Operation(summary = "Deposit an invoice (PDF) on one of the supplier's orders")
  @PostMapping(path = "/me/orders/{id}/invoices", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  Map<String, UUID> submit(@PathVariable UUID id, @RequestParam String supplierNumber,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate invoiceDate,
      @RequestParam BigDecimal amount, @RequestParam(required = false) MultipartFile file) throws IOException {
    return Map.of("id", portal.submitInvoice(id, supplierNumber, invoiceDate, amount,
        file == null ? null : file.getOriginalFilename(), file == null ? null : file.getContentType(),
        file == null ? null : file.getBytes()));
  }

  @GetMapping("/me/invoices")
  List<Map<String, Object>> invoices(@RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return portal.myInvoices(page, size);
  }

  @GetMapping("/me/submissions")
  List<Map<String, Object>> mySubmissions() {
    return portal.mySubmissions();
  }
}
