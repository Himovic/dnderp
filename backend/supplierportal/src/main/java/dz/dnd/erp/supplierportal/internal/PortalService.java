package dz.dnd.erp.supplierportal.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.purchasing.PurchaseOrders;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Supplier portal. Every portal call resolves the supplier from the caller's portal account: a supplier
 * only ever sees its own orders, invoices and payments; foreign identifiers answer "not found".
 */
@Service
@Transactional
public class PortalService {

  /** The supplier behind the current portal account. */
  record PortalUser(String username, UUID companyId, UUID partnerId) {
  }

  private final JdbcTemplate jdbc;
  private final PurchaseOrders orders;
  private final PartnerDirectory partners;
  private final Ledger ledger;
  private final DocumentStore documents;
  private final Notifications notifications;
  private final AccessControl access;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  PortalService(JdbcTemplate jdbc, PurchaseOrders orders, PartnerDirectory partners, Ledger ledger,
      DocumentStore documents, Notifications notifications, AccessControl access, AuditTrail audit,
      CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.orders = orders;
    this.partners = partners;
    this.ledger = ledger;
    this.documents = documents;
    this.notifications = notifications;
    this.access = access;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.require().username();
  }

  // ------------------------------------------------------------------ accounts (internal users)

  public void grant(UUID companyId, String username, UUID partnerId) {
    access.require("supplierportal:account:create");
    partners.requireUsable(partnerId, "SUPPLIER");
    jdbc.update("""
        INSERT INTO supplierportal.portal_account (username, company_id, partner_id, granted_by, granted_at)
        VALUES (?, ?, ?, ?, ?)
        ON CONFLICT (username) DO UPDATE SET company_id = EXCLUDED.company_id, partner_id = EXCLUDED.partner_id,
          active = TRUE, granted_by = EXCLUDED.granted_by, granted_at = EXCLUDED.granted_at, revoked_by = NULL,
          revoked_at = NULL
        """, username, companyId, partnerId, me(), Timestamp.from(Instant.now()));
    audit.record("supplierportal", "PortalAccount", username, "GRANT", null, Map.of("partner", partnerId.toString()),
        null, companyId);
  }

  public void revoke(String username, String reason) {
    access.require("supplierportal:account:update");
    int n = jdbc.update("UPDATE supplierportal.portal_account SET active = FALSE, revoked_by = ?, revoked_at = ? "
        + "WHERE username = ? AND active", me(), Timestamp.from(Instant.now()), username);
    if (n == 0) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "PortalAccount", username);
    }
    audit.record("supplierportal", "PortalAccount", username, "REVOKE", null, null, reason, null);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> accounts(UUID companyId) {
    access.require("supplierportal:account:read");
    return jdbc.queryForList("SELECT * FROM supplierportal.portal_account WHERE company_id = ? ORDER BY username",
        companyId);
  }

  // ------------------------------------------------------------------ portal (suppliers)

  PortalUser current() {
    access.require("supplierportal:portal:read");
    String username = me();
    return jdbc.queryForList("SELECT company_id, partner_id FROM supplierportal.portal_account WHERE username = ? "
        + "AND active", username).stream().findFirst()
        .map(r -> new PortalUser(username, (UUID) r.get("company_id"), (UUID) r.get("partner_id")))
        .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "PORTAL_NO_ACCOUNT"));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> profile() {
    PortalUser u = current();
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("username", u.username());
    m.put("companyId", u.companyId());
    m.put("partner", partners.find(u.partnerId()).map(PartnerDirectory.PartnerView::legalName).orElse("?"));
    return m;
  }

  @Transactional(readOnly = true)
  public PageResponse<PurchaseOrders.OrderView> myOrders(int page, int size) {
    PortalUser u = current();
    int s = Math.min(Math.max(size, 1), 500);
    long total = orders.countOrdersOfSupplier(u.companyId(), u.partnerId());
    return new PageResponse<>(orders.ordersOfSupplier(u.companyId(), u.partnerId(), page, s), Math.max(page, 0), s,
        total, (int) ((total + s - 1) / s));
  }

  /** One of the supplier's orders; any other order is reported as not found (no information leak). */
  @Transactional(readOnly = true)
  public PurchaseOrders.OrderView myOrder(UUID orderId) {
    PortalUser u = current();
    return orders.find(orderId).filter(o -> o.supplierId().equals(u.partnerId()))
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "PurchaseOrder", orderId));
  }

  public void confirm(UUID orderId) {
    access.require("supplierportal:portal:update");
    PortalUser u = current();
    myOrder(orderId);
    orders.confirmBySupplier(orderId, u.partnerId());
  }

  /** Invoice deposit: the PDF goes to the DMS on the order, accounts payable is notified. */
  public UUID submitInvoice(UUID orderId, String supplierNumber, LocalDate invoiceDate, BigDecimal amount,
      String filename, String contentType, byte[] content) {
    access.require("supplierportal:portal:create");
    PortalUser u = current();
    PurchaseOrders.OrderView po = myOrder(orderId);
    if (supplierNumber == null || supplierNumber.isBlank() || amount == null || amount.signum() <= 0) {
      throw new BusinessException("PORTAL_INVOICE_INCOMPLETE");
    }
    Long dup = jdbc.queryForObject("SELECT count(*) FROM supplierportal.invoice_submission WHERE partner_id = ? AND "
        + "supplier_number = ?", Long.class, u.partnerId(), supplierNumber);
    if (dup > 0) {
      throw new BusinessException(HttpStatus.CONFLICT, "PORTAL_INVOICE_DUPLICATE", supplierNumber);
    }
    UUID id = UUID.randomUUID();
    UUID documentId = content == null || content.length == 0 ? null : documents.attach(u.companyId(),
        "PurchaseOrder", orderId.toString(), "SUPPLIER_INVOICE", "Facture " + supplierNumber, filename, contentType,
        content).id();
    jdbc.update("INSERT INTO supplierportal.invoice_submission (id, company_id, partner_id, po_id, supplier_number, "
        + "invoice_date, amount, document_id, submitted_by, submitted_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id,
        u.companyId(), u.partnerId(), orderId, supplierNumber, invoiceDate == null ? LocalDate.now() : invoiceDate,
        amount, documentId, u.username(), Timestamp.from(Instant.now()));
    audit.record("supplierportal", "InvoiceSubmission", id.toString(), "SUBMIT", null,
        Map.of("order", po.number(), "number", supplierNumber, "amount", amount.toPlainString()), null, u.companyId());
    notifications.notifyRole("ACCOUNTANT", "PURCHASING", "Facture déposée sur le portail : " + supplierNumber,
        po.number() + " — " + amount.toPlainString() + " DZD", "/purchasing/invoices");
    return id;
  }

  /** The supplier's invoices with their payment status (paid when no longer open in the ledger). */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> myInvoices(int page, int size) {
    PortalUser u = current();
    Set<String> open = ledger.openItems(u.companyId(), u.partnerId(), "SUPPLIER").stream()
        .map(Ledger.OpenItem::reference).filter(r -> r != null).collect(Collectors.toSet());
    return orders.invoicesOfSupplier(u.companyId(), u.partnerId(), page, size).stream().map(i -> {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("number", i.supplierNumber());
      m.put("kind", i.kind());
      m.put("invoiceDate", i.invoiceDate());
      m.put("dueDate", i.dueDate());
      m.put("gross", i.gross());
      m.put("status", !"APPROVED".equals(i.status()) ? "IN_PROCESS" : open.contains(i.supplierNumber())
          ? "APPROVED_UNPAID" : "PAID");
      return m;
    }).toList();
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> mySubmissions() {
    PortalUser u = current();
    return jdbc.queryForList("SELECT id, po_id, supplier_number, invoice_date, amount, status, submitted_at, note FROM "
        + "supplierportal.invoice_submission WHERE partner_id = ? ORDER BY submitted_at DESC LIMIT 200",
        u.partnerId());
  }

  // ------------------------------------------------------------------ submissions (accounts payable)

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> submissions(UUID companyId, String status, int page, int size) {
    access.require("supplierportal:submission:read");
    String s = status == null ? "SUBMITTED" : status;
    int sz = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM supplierportal.invoice_submission WHERE company_id = ? "
        + "AND status = ?", Long.class, companyId, s);
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM supplierportal.invoice_submission WHERE "
        + "company_id = ? AND status = ? ORDER BY submitted_at LIMIT ? OFFSET ?", companyId, s, sz, (long) p * sz);
    return new PageResponse<>(rows, p, sz, total, (int) ((total + sz - 1) / sz));
  }

  public void process(UUID submissionId, boolean recorded, String note) {
    access.require("supplierportal:submission:update");
    int n = jdbc.update("UPDATE supplierportal.invoice_submission SET status = ?, processed_by = ?, processed_at = ?, "
        + "note = ? WHERE id = ? AND status = 'SUBMITTED'", recorded ? "PROCESSED" : "REJECTED", me(),
        Timestamp.from(Instant.now()), note, submissionId);
    if (n == 0) {
      throw new BusinessException(HttpStatus.CONFLICT, "PORTAL_SUBMISSION_PROCESSED");
    }
    audit.record("supplierportal", "InvoiceSubmission", submissionId.toString(), recorded ? "PROCESS" : "REJECT",
        null, null, note, null);
  }
}
