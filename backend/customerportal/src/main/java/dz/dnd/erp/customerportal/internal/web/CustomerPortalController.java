package dz.dnd.erp.customerportal.internal.web;

import dz.dnd.erp.customerportal.internal.CustomerPortalService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.sales.CustomerAccounts;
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
@RequestMapping("/api/v1/customerportal")
@Tag(name = "Customer portal", description = "Customer self-service: catalogue prices, orders, invoices, statement")
class CustomerPortalController {

  private final CustomerPortalService portal;

  CustomerPortalController(CustomerPortalService portal) {
    this.portal = portal;
  }

  record Grant(String username, UUID partnerId) {
  }

  record Reason(String reason) {
  }

  @GetMapping("/companies/{companyId}/accounts")
  List<Map<String, Object>> accounts(@PathVariable UUID companyId) {
    return portal.accounts(companyId);
  }

  @PostMapping("/companies/{companyId}/accounts")
  List<Map<String, Object>> grant(@PathVariable UUID companyId, @RequestBody Grant g) {
    portal.grant(companyId, g.username(), g.partnerId());
    return portal.accounts(companyId);
  }

  @PostMapping("/accounts/{username}/revoke")
  void revoke(@PathVariable String username, @RequestBody Reason r) {
    portal.revoke(username, r.reason());
  }

  @GetMapping("/me")
  Map<String, Object> profile() {
    return portal.profile();
  }

  @GetMapping("/me/catalogue")
  List<CustomerAccounts.CatalogueItem> catalogue() {
    return portal.catalogue();
  }

  @GetMapping("/me/price")
  Map<String, Object> price(@RequestParam UUID itemId) {
    return portal.price(itemId);
  }

  @GetMapping("/me/orders")
  PageResponse<CustomerAccounts.OrderSummary> orders(@RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return portal.myOrders(page, size);
  }

  @PostMapping("/me/orders")
  Map<String, Object> place(@RequestBody CustomerPortalService.PortalOrder o) {
    return portal.placeOrder(o);
  }

  @GetMapping("/me/orders/{id}")
  CustomerAccounts.OrderSummary order(@PathVariable UUID id) {
    return portal.myOrder(id);
  }

  @GetMapping("/me/invoices")
  List<CustomerAccounts.InvoiceSummary> invoices() {
    return portal.myInvoices();
  }

  @GetMapping("/me/statement")
  Map<String, Object> statement() {
    return portal.statement();
  }
}
