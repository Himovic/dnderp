package dz.dnd.erp.customerportal.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.sales.CustomerAccounts;
import dz.dnd.erp.sales.SalesOrders;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer portal. The customer is always resolved from the caller's portal account; identifiers of another
 * customer answer "not found". Portal orders follow the same price, discount and credit controls as orders
 * entered by the sales administration (ADR 0011 principle).
 */
@Service
@Transactional
public class CustomerPortalService {

  record PortalUser(String username, UUID companyId, UUID partnerId) {
  }

  public record PortalLine(UUID itemId, BigDecimal qtyPrimary) {
  }

  public record PortalOrder(String customerReference, LocalDate requestedDate, String deliveryAddress,
      List<PortalLine> lines) {
  }

  private final JdbcTemplate jdbc;
  private final SalesOrders orders;
  private final CustomerAccounts accounts;
  private final PartnerDirectory partners;
  private final Ledger ledger;
  private final AccessControl access;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  CustomerPortalService(JdbcTemplate jdbc, SalesOrders orders, CustomerAccounts accounts, PartnerDirectory partners,
      Ledger ledger, AccessControl access, AuditTrail audit, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.orders = orders;
    this.accounts = accounts;
    this.partners = partners;
    this.ledger = ledger;
    this.access = access;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.require().username();
  }

  // ------------------------------------------------------------------ accounts (sales administration)

  public void grant(UUID companyId, String username, UUID partnerId) {
    access.require("customerportal:account:create");
    partners.requireUsable(partnerId, "CUSTOMER");
    jdbc.update("""
        INSERT INTO customerportal.portal_account (username, company_id, partner_id, granted_by, granted_at)
        VALUES (?, ?, ?, ?, ?)
        ON CONFLICT (username) DO UPDATE SET company_id = EXCLUDED.company_id, partner_id = EXCLUDED.partner_id,
          active = TRUE, granted_by = EXCLUDED.granted_by, granted_at = EXCLUDED.granted_at, revoked_by = NULL,
          revoked_at = NULL
        """, username, companyId, partnerId, me(), Timestamp.from(Instant.now()));
    audit.record("customerportal", "PortalAccount", username, "GRANT", null, Map.of("partner", partnerId.toString()),
        null, companyId);
  }

  public void revoke(String username, String reason) {
    access.require("customerportal:account:update");
    int n = jdbc.update("UPDATE customerportal.portal_account SET active = FALSE, revoked_by = ?, revoked_at = ? WHERE "
        + "username = ? AND active", me(), Timestamp.from(Instant.now()), username);
    if (n == 0) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "PortalAccount", username);
    }
    audit.record("customerportal", "PortalAccount", username, "REVOKE", null, null, reason, null);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> accounts(UUID companyId) {
    access.require("customerportal:account:read");
    return jdbc.queryForList("SELECT * FROM customerportal.portal_account WHERE company_id = ? ORDER BY username",
        companyId);
  }

  // ------------------------------------------------------------------ portal (customers)

  PortalUser current() {
    access.require("customerportal:portal:read");
    String username = me();
    return jdbc.queryForList("SELECT company_id, partner_id FROM customerportal.portal_account WHERE username = ? AND "
        + "active", username).stream().findFirst()
        .map(r -> new PortalUser(username, (UUID) r.get("company_id"), (UUID) r.get("partner_id")))
        .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "CUSTOMER_PORTAL_NO_ACCOUNT"));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> profile() {
    PortalUser u = current();
    PartnerDirectory.PartnerView p = partners.find(u.partnerId()).orElseThrow();
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("username", u.username());
    m.put("companyId", u.companyId());
    m.put("customer", p.legalName());
    m.put("creditLimit", p.creditLimit());
    m.put("balance", ledger.partnerBalance(u.companyId(), u.partnerId(), "CUSTOMER", LocalDate.now()));
    return m;
  }

  /** Price of an item for the customer (catalogue). */
  @Transactional(readOnly = true)
  public Map<String, Object> price(UUID itemId) {
    PortalUser u = current();
    return orders.unitPrice(u.companyId(), u.partnerId(), itemId, LocalDate.now())
        .<Map<String, Object>>map(p -> Map.of("unitPrice", p.unitPrice(), "priceBasis", p.priceBasis()))
        .orElseThrow(() -> new BusinessException("SAL_NO_PRICE", itemId));
  }

  @Transactional(readOnly = true)
  public List<CustomerAccounts.CatalogueItem> catalogue() {
    PortalUser u = current();
    return accounts.catalogue(u.companyId(), u.partnerId());
  }

  @Transactional(readOnly = true)
  public PageResponse<CustomerAccounts.OrderSummary> myOrders(int page, int size) {
    PortalUser u = current();
    int s = Math.min(Math.max(size, 1), 500);
    long total = accounts.countOrdersOf(u.companyId(), u.partnerId());
    return new PageResponse<>(accounts.ordersOf(u.companyId(), u.partnerId(), page, s), Math.max(page, 0), s, total,
        (int) ((total + s - 1) / s));
  }

  /** Places an order for the customer: no price or discount can be set from the portal (list price only). */
  public Map<String, Object> placeOrder(PortalOrder o) {
    access.require("customerportal:portal:create");
    PortalUser u = current();
    if (o.lines() == null || o.lines().isEmpty()) {
      throw new BusinessException("INV_LINES_REQUIRED");
    }
    UUID id = orders.createOrder(u.companyId(), new SalesOrders.OrderRequest(u.partnerId(), "PORTAL",
        o.customerReference(), o.requestedDate(), o.deliveryAddress(), null, o.lines().stream()
            .map(l -> new SalesOrders.OrderLine(l.itemId(), l.qtyPrimary(), null, null, null)).toList()));
    String status = orders.submitOrder(id);
    audit.record("customerportal", "SalesOrder", id.toString(), "PLACE", null, Map.of("status", status), null,
        u.companyId());
    return Map.of("orderId", id, "status", status);
  }

  /** One of the customer's orders; any other order is reported as not found. */
  @Transactional(readOnly = true)
  public CustomerAccounts.OrderSummary myOrder(UUID orderId) {
    PortalUser u = current();
    if (!accounts.customerOfOrder(orderId).map(c -> c.equals(u.partnerId())).orElse(false)) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "SalesOrder", orderId);
    }
    return accounts.ordersOf(u.companyId(), u.partnerId(), 0, 500).stream().filter(x -> x.id().equals(orderId))
        .findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "SalesOrder", orderId));
  }

  @Transactional(readOnly = true)
  public List<CustomerAccounts.InvoiceSummary> myInvoices() {
    PortalUser u = current();
    return accounts.invoicesOf(u.companyId(), u.partnerId());
  }

  /** Statement: open receivable items of the customer with the running balance. */
  @Transactional(readOnly = true)
  public Map<String, Object> statement() {
    PortalUser u = current();
    List<Ledger.OpenItem> items = ledger.openItems(u.companyId(), u.partnerId(), "CUSTOMER");
    return Map.of("items", items, "balance", items.stream().map(Ledger.OpenItem::balance)
        .reduce(BigDecimal.ZERO, BigDecimal::add));
  }
}
