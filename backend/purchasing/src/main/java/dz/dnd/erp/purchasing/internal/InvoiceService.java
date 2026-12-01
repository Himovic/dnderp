package dz.dnd.erp.purchasing.internal;

import dz.dnd.erp.budget.BudgetControl;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.purchasing.PurchasingEvents;
import dz.dnd.erp.tax.TaxEngine;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Supplier invoices and credit notes. PCI 5: three-way match order ↔ receipt ↔ invoice (invoiced
 * quantity within the accepted quantity, price deviation within the threshold of rule
 * {@code PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED}); an exception is either accepted with a reason by another
 * user or settled by a credit note. The BAP (bon à payer) is given by another user than the one who
 * recorded the invoice and posts it: only BAP invoices become payable (PCI 6).
 */
@Service
@Transactional
public class InvoiceService {

  public record InvoiceLineCommand(UUID poLineId, BigDecimal qtyPrimary, BigDecimal qtySecondary,
      BigDecimal unitPrice) {
  }

  public record InvoiceCommand(String supplierNumber, LocalDate invoiceDate, LocalDate dueDate,
      List<InvoiceLineCommand> lines, UUID documentId) {
  }

  /** Credit note: amount per order line (price reduction or return), with a reason. */
  public record CreditNoteCommand(String supplierNumber, LocalDate date, Map<UUID, BigDecimal> netByPoLine,
      String reason) {
  }

  private static final String MATCH_RULE = "PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED";
  private static final String QTY_RULE = "PCI_P2P_5_QTY_NOT_RECEIVED";

  private final JdbcTemplate jdbc;
  private final PurchasingSupport support;
  private final PartnerDirectory partners;
  private final TaxEngine taxes;
  private final Ledger ledger;
  private final BudgetControl budget;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final ApplicationEventPublisher events;

  InvoiceService(JdbcTemplate jdbc, PurchasingSupport support, PartnerDirectory partners, TaxEngine taxes,
      Ledger ledger, BudgetControl budget, AccessControl access, SegregationOfDuties sod, ControlRules rules,
      Parameters parameters, NumberingService numbering, AuditTrail audit, ApplicationEventPublisher events) {
    this.jdbc = jdbc;
    this.support = support;
    this.partners = partners;
    this.taxes = taxes;
    this.ledger = ledger;
    this.budget = budget;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.events = events;
  }

  /** Records the invoice and performs the three-way match (the result is stored with the invoice). */
  public UUID record(UUID poId, InvoiceCommand c) {
    access.require("purchasing:invoice:create");
    Map<String, Object> po = support.row("purchase_order", poId, true);
    sod.assertDistinct("PUR_ORDER_INVOICE", (String) po.get("buyer"), support.me());
    UUID company = (UUID) po.get("company_id");
    UUID supplier = (UUID) po.get("supplier_id");
    duplicateCheck(supplier, c.supplierNumber(), "INVOICE");
    if (c.lines() == null || c.lines().isEmpty()) {
      throw new BusinessException("PUR_LINES_REQUIRED");
    }
    BigDecimal threshold = rules.rule(MATCH_RULE, company).map(ControlRules.Rule::threshold).orElse(BigDecimal.ONE);
    boolean matchActive = rules.rule(MATCH_RULE, company).map(r -> r.mode() != ControlRules.Mode.OFF).orElse(true);
    LocalDate date = c.invoiceDate() == null ? LocalDate.now() : c.invoiceDate();
    BigDecimal net = BigDecimal.ZERO;
    BigDecimal vat = BigDecimal.ZERO;
    BigDecimal received = BigDecimal.ZERO;
    BigDecimal maxDeviation = BigDecimal.ZERO;
    List<String> details = new ArrayList<>();
    List<Object[]> lines = new ArrayList<>();
    UUID id = UUID.randomUUID();
    for (InvoiceLineCommand l : c.lines()) {
      Map<String, Object> pl = support.row("po_line", l.poLineId(), true);
      if (!poId.equals(pl.get("po_id"))) {
        throw new BusinessException("PUR_LINE_NOT_IN_ORDER");
      }
      boolean bySecondary = "SECONDARY".equals(pl.get("price_basis"));
      BigDecimal qty = bySecondary ? l.qtySecondary() : l.qtyPrimary();
      if (qty == null || qty.signum() <= 0) {
        throw new BusinessException("PUR_INVOICE_QTY_REQUIRED", pl.get("line_no"));
      }
      BigDecimal invoicable = bySecondary
          ? ((BigDecimal) pl.get("accepted_secondary")).subtract((BigDecimal) pl.get("invoiced_secondary"))
          : ((BigDecimal) pl.get("accepted_primary")).subtract((BigDecimal) pl.get("invoiced_primary"));
      BigDecimal poPrice = (BigDecimal) pl.get("unit_price");
      BigDecimal deviation = poPrice.signum() == 0 ? BigDecimal.ZERO
          : l.unitPrice().subtract(poPrice).abs().multiply(BigDecimal.valueOf(100)).divide(poPrice, 3,
              RoundingMode.HALF_UP);
      if (qty.compareTo(invoicable) > 0) {
        details.add("Ligne " + pl.get("line_no") + " : quantité facturée " + qty.toPlainString()
            + " > quantité reçue acceptée non facturée " + invoicable.toPlainString());
      }
      if (matchActive && deviation.compareTo(threshold) > 0) {
        details.add("Ligne " + pl.get("line_no") + " : écart de prix " + deviation.toPlainString() + " % > "
            + threshold.toPlainString() + " %");
      }
      maxDeviation = maxDeviation.max(deviation);
      BigDecimal lineNet = qty.multiply(l.unitPrice()).setScale(2, RoundingMode.HALF_UP);
      BigDecimal lineVat = taxes.vatOnNet((String) pl.get("vat_code"), lineNet, date).vat();
      BigDecimal lineReceived = qty.multiply(poPrice).setScale(2, RoundingMode.HALF_UP);
      net = net.add(lineNet);
      vat = vat.add(lineVat);
      received = received.add(lineReceived);
      lines.add(new Object[] {id, l.poLineId(), l.qtyPrimary() == null ? BigDecimal.ZERO : l.qtyPrimary(),
          l.qtySecondary(), l.unitPrice(), lineNet, lineVat, lineReceived, deviation});
    }
    int terms = partners.find(supplier).map(PartnerDirectory.PartnerView::paymentTermsDays).orElse(30);
    String number = numbering.next(company, "SUPPLIER_INVOICE", date);
    jdbc.update("""
        INSERT INTO purchasing.supplier_invoice (id, company_id, number, supplier_id, supplier_number, po_id,
          invoice_date, due_date, net, vat, gross, received_value, max_deviation_pct, match_status, match_details,
          recorded_by, recorded_at, document_id)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, id, company, number, supplier, c.supplierNumber(), poId, date,
        c.dueDate() == null ? date.plusDays(terms) : c.dueDate(), net, vat, net.add(vat), received, maxDeviation,
        details.isEmpty() ? "MATCHED" : "EXCEPTION", details.isEmpty() ? null : String.join("\n", details),
        support.me(), PurchasingSupport.now(), c.documentId());
    for (Object[] l : lines) {
      jdbc.update("INSERT INTO purchasing.supplier_invoice_line (invoice_id, po_line_id, qty_primary, qty_secondary, "
          + "unit_price, net, vat, received_value, deviation_pct) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", l);
      jdbc.update("UPDATE purchasing.po_line SET invoiced_primary = invoiced_primary + ?, invoiced_secondary = "
          + "invoiced_secondary + coalesce(?, 0) WHERE id = ?", l[2], l[3], l[1]);
    }
    audit.record("purchasing", "SupplierInvoice", number, "RECORD", null, Map.of("supplierNumber", c.supplierNumber(),
        "gross", net.add(vat).toPlainString(), "match", details.isEmpty() ? "MATCHED" : "EXCEPTION"), null, company);
    return id;
  }

  private void duplicateCheck(UUID supplier, String supplierNumber, String kind) {
    if (supplierNumber == null || supplierNumber.isBlank()) {
      throw new BusinessException("PUR_SUPPLIER_NUMBER_REQUIRED");
    }
    Long n = jdbc.queryForObject("SELECT count(*) FROM purchasing.supplier_invoice WHERE supplier_id = ? AND "
        + "supplier_number = ? AND kind = ? AND status <> 'CANCELLED'", Long.class, supplier, supplierNumber, kind);
    if (n > 0) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_INVOICE_DUPLICATE", supplierNumber);
    }
  }

  /** Acceptance of a match exception by another user than the recorder, with a reason. */
  public void acceptException(UUID invoiceId, String reason) {
    access.require("purchasing:invoice:admin");
    PurchasingSupport.requireReason(reason);
    Map<String, Object> inv = support.row("supplier_invoice", invoiceId, true);
    if (!"EXCEPTION".equals(inv.get("match_status")) || !"RECORDED".equals(inv.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_NO_MATCH_EXCEPTION", inv.get("number"));
    }
    sod.assertDistinct("PUR_MATCH_EXCEPTION", (String) inv.get("recorded_by"), support.me());
    jdbc.update("UPDATE purchasing.supplier_invoice SET exception_approved_by = ?, exception_reason = ?, "
        + "version = version + 1 WHERE id = ?", support.me(), reason, invoiceId);
    audit.record("purchasing", "SupplierInvoice", (String) inv.get("number"), "ACCEPT_EXCEPTION", null,
        Map.of("details", String.valueOf(inv.get("match_details"))), reason, (UUID) inv.get("company_id"));
  }

  /** BAP: visa by another user, blocking on an unaccepted match exception; the invoice is then posted. */
  public Map<String, Object> approve(UUID invoiceId) {
    access.require("purchasing:invoice:validate");
    Map<String, Object> inv = support.row("supplier_invoice", invoiceId, true);
    if (!"RECORDED".equals(inv.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_DOCUMENT_NOT_EDITABLE", inv.get("number"),
          inv.get("status"));
    }
    sod.assertDistinct("P2P_INVOICE_BAP", (String) inv.get("recorded_by"), support.me());
    UUID company = (UUID) inv.get("company_id");
    if ("EXCEPTION".equals(inv.get("match_status")) && inv.get("exception_approved_by") == null) {
      String details = String.valueOf(inv.get("match_details"));
      rules.enforce(QTY_RULE, company, details.contains("quantité"), inv.get("number"));
      rules.enforceMax(MATCH_RULE, company, (BigDecimal) inv.get("max_deviation_pct"), inv.get("number"),
          ((BigDecimal) inv.get("max_deviation_pct")).toPlainString());
    }
    Map<String, Object> po = support.row("purchase_order", (UUID) inv.get("po_id"), false);
    String costCenter = jdbc.queryForObject("SELECT cost_center FROM purchasing.requisition WHERE id = ?",
        String.class, po.get("requisition_id"));
    String entry;
    if ("CREDIT_NOTE".equals(inv.get("kind"))) {
      entry = postCreditNote(inv, costCenter);
      settleException(inv);
    } else {
      BigDecimal net = (BigDecimal) inv.get("net");
      BigDecimal receivedValue = (BigDecimal) inv.get("received_value");
      entry = ledger.post(new Ledger.PostingRequest(company, "SUPPLIER_INVOICE_MATCHED",
          PurchasingSupport.date(inv, "invoice_date"), (String) inv.get("supplier_number"),
          "Facture " + inv.get("supplier_number") + " / " + po.get("number"), (UUID) inv.get("supplier_id"),
          PurchasingSupport.date(inv, "due_date"), Map.of("received", receivedValue, "variance",
              net.subtract(receivedValue), "vat", (BigDecimal) inv.get("vat"), "gross", (BigDecimal) inv.get("gross")),
          Map.of("varianceAccount", parameters.string("purchasing.price-variance-account", company, "608")),
          Map.of("CC", costCenter), "purchasing", "SupplierInvoice", invoiceId.toString())).number();
      for (Map<String, Object> l : jdbc.queryForList("SELECT il.net, pl.requisition_line_id, pl.item_id, il.unit_price "
          + "FROM purchasing.supplier_invoice_line il JOIN purchasing.po_line pl ON pl.id = il.po_line_id "
          + "WHERE il.invoice_id = ?", invoiceId)) {
        if (l.get("requisition_line_id") != null) {
          try {
            budget.consume(RequisitionService.COMMITMENT_TYPE, l.get("requisition_line_id").toString(),
                (BigDecimal) l.get("net"));
          } catch (BusinessException e) {
            // no commitment for this line
          }
        }
        jdbc.update("INSERT INTO purchasing.price_history (id, company_id, item_id, supplier_id, price_date, "
            + "unit_price, source, reference) VALUES (?, ?, ?, ?, ?, ?, 'INVOICE', ?)", UUID.randomUUID(), company,
            l.get("item_id"), inv.get("supplier_id"), inv.get("invoice_date"), l.get("unit_price"),
            inv.get("supplier_number"));
      }
    }
    if ("INVOICE".equals(inv.get("kind"))) {
      letterAccruals((UUID) inv.get("po_id"), company, (UUID) inv.get("supplier_id"), invoiceId);
    }
    jdbc.update("UPDATE purchasing.supplier_invoice SET status = 'APPROVED', bap_by = ?, bap_at = ?, entry_number = ?, "
        + "version = version + 1 WHERE id = ?", support.me(), PurchasingSupport.now(), entry, invoiceId);
    audit.record("purchasing", "SupplierInvoice", (String) inv.get("number"), "BAP", Map.of("status", "RECORDED"),
        Map.of("status", "APPROVED", "entry", entry), null, company);
    events.publishEvent(new PurchasingEvents.InvoiceApproved(company, invoiceId, (String) inv.get("number"),
        (UUID) inv.get("supplier_id"), (BigDecimal) inv.get("gross"), entry));
    return get(invoiceId);
  }

  /**
   * A credit note on an invoice in price exception settles it when the credited amount brings the
   * invoice back within the tolerated deviation.
   */
  private void settleException(Map<String, Object> cn) {
    Map<String, Object> inv = support.row("supplier_invoice", (UUID) cn.get("credited_invoice_id"), true);
    if (!"EXCEPTION".equals(inv.get("match_status")) || inv.get("exception_approved_by") != null) {
      return;
    }
    UUID company = (UUID) inv.get("company_id");
    BigDecimal threshold = rules.rule(MATCH_RULE, company).map(ControlRules.Rule::threshold).orElse(BigDecimal.ONE);
    BigDecimal credited = jdbc.queryForObject("SELECT coalesce(sum(net), 0) FROM purchasing.supplier_invoice WHERE "
        + "credited_invoice_id = ? AND kind = 'CREDIT_NOTE' AND (status = 'APPROVED' OR id = ?)", BigDecimal.class,
        inv.get("id"), cn.get("id"));
    BigDecimal received = (BigDecimal) inv.get("received_value");
    BigDecimal allowed = received.multiply(BigDecimal.ONE.add(threshold.divide(BigDecimal.valueOf(100), 6,
        RoundingMode.HALF_UP)));
    boolean qtyIssue = String.valueOf(inv.get("match_details")).contains("quantité");
    if (!qtyIssue && ((BigDecimal) inv.get("net")).subtract(credited).compareTo(allowed) <= 0) {
      jdbc.update("UPDATE purchasing.supplier_invoice SET exception_approved_by = ?, exception_reason = ?, "
          + "version = version + 1 WHERE id = ?", "AVOIR " + cn.get("number"),
          "Écart soldé par l’avoir " + cn.get("supplier_number"), inv.get("id"));
      audit.record("purchasing", "SupplierInvoice", (String) inv.get("number"), "EXCEPTION_SETTLED", null,
          Map.of("creditNote", cn.get("number")), null, company);
    }
  }

  /**
   * Once an order's receipts are entirely invoiced, the 408 accrual lines of its receipts, rejections and
   * invoices balance out: they are lettered so that only real payables remain open for the supplier.
   */
  private void letterAccruals(UUID poId, UUID company, UUID supplier, UUID approvedInvoiceId) {
    List<UUID> lines = new ArrayList<>();
    BigDecimal balance = BigDecimal.ZERO;
    List<String[]> sources = new ArrayList<>();
    for (Map<String, Object> r : jdbc.queryForList("SELECT DISTINCT r.id, l.receipt_account FROM purchasing.receipt r "
        + "JOIN purchasing.po_line l ON l.po_id = r.po_id WHERE r.po_id = ?", poId)) {
      sources.add(new String[] {"Receipt", r.get("id") + "/" + r.get("receipt_account")});
    }
    for (UUID rl : jdbc.queryForList("SELECT l.id FROM purchasing.receipt_line l JOIN purchasing.receipt r ON "
        + "r.id = l.receipt_id WHERE r.po_id = ? AND l.quality_status = 'REJECTED'", UUID.class, poId)) {
      sources.add(new String[] {"ReceiptRejection", rl.toString()});
    }
    for (UUID i : jdbc.queryForList("SELECT id FROM purchasing.supplier_invoice WHERE po_id = ? AND kind = 'INVOICE' "
        + "AND (status = 'APPROVED' OR id = ?)", UUID.class, poId, approvedInvoiceId)) {
      sources.add(new String[] {"SupplierInvoice", i.toString()});
    }
    for (String[] src : sources) {
      for (Ledger.PostedLine l : ledger.findBySource(src[0], src[1]).map(Ledger.PostedEntry::lines)
          .orElse(List.of())) {
        if ("408".equals(l.account()) && supplier.equals(l.partnerId())) {
          lines.add(l.lineId());
          balance = balance.add(l.debit()).subtract(l.credit());
        }
      }
    }
    if (lines.size() > 1 && balance.signum() == 0) {
      ledger.letter(company, lines);
    }
  }

  private String postCreditNote(Map<String, Object> cn, String costCenter) {
    UUID company = (UUID) cn.get("company_id");
    Map<String, Object> credited = support.row("supplier_invoice", (UUID) cn.get("credited_invoice_id"), false);
    String priceAccount = "EXCEPTION".equals(credited.get("match_status"))
        ? parameters.string("purchasing.price-variance-account", company, "608") : null;
    String last = null;
    for (Map<String, Object> l : jdbc.queryForList("SELECT il.net, il.vat, pl.receipt_account FROM "
        + "purchasing.supplier_invoice_line il JOIN purchasing.po_line pl ON pl.id = il.po_line_id WHERE "
        + "il.invoice_id = ?", cn.get("id"))) {
      BigDecimal net = (BigDecimal) l.get("net");
      BigDecimal vat = (BigDecimal) l.get("vat");
      last = ledger.post(new Ledger.PostingRequest(company, "SUPPLIER_CREDIT_NOTE", PurchasingSupport.date(cn,
          "invoice_date"), (String) cn.get("supplier_number"), "Avoir " + cn.get("supplier_number"),
          (UUID) cn.get("supplier_id"), null, Map.of("net", net, "vat", vat, "gross", net.add(vat)),
          Map.of("expenseAccount", priceAccount != null ? priceAccount : (String) l.get("receipt_account")),
          Map.of("CC", costCenter), "purchasing",
          "SupplierCreditNote", cn.get("id") + "/" + l.get("receipt_account"))).number();
    }
    return last;
  }

  /** Credit note on an invoice (settles a price exception or a dispute); BAP by another user as well. */
  public UUID creditNote(UUID invoiceId, CreditNoteCommand c) {
    access.require("purchasing:invoice:create");
    PurchasingSupport.requireReason(c.reason());
    Map<String, Object> inv = support.row("supplier_invoice", invoiceId, false);
    if (!"INVOICE".equals(inv.get("kind")) || "CANCELLED".equals(inv.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_DOCUMENT_NOT_EDITABLE", inv.get("number"),
          inv.get("status"));
    }
    duplicateCheck((UUID) inv.get("supplier_id"), c.supplierNumber(), "CREDIT_NOTE");
    UUID company = (UUID) inv.get("company_id");
    LocalDate date = c.date() == null ? LocalDate.now() : c.date();
    UUID id = UUID.randomUUID();
    BigDecimal net = BigDecimal.ZERO;
    BigDecimal vat = BigDecimal.ZERO;
    List<Object[]> lines = new ArrayList<>();
    for (Map.Entry<UUID, BigDecimal> e : c.netByPoLine().entrySet()) {
      Map<String, Object> pl = support.row("po_line", e.getKey(), false);
      if (!inv.get("po_id").equals(pl.get("po_id"))) {
        throw new BusinessException("PUR_LINE_NOT_IN_ORDER");
      }
      BigDecimal lineNet = e.getValue().setScale(2, RoundingMode.HALF_UP);
      BigDecimal lineVat = taxes.vatOnNet((String) pl.get("vat_code"), lineNet, date).vat();
      net = net.add(lineNet);
      vat = vat.add(lineVat);
      lines.add(new Object[] {id, e.getKey(), BigDecimal.ZERO, null, BigDecimal.ZERO, lineNet, lineVat,
          BigDecimal.ZERO, BigDecimal.ZERO});
    }
    String number = numbering.next(company, "SUPPLIER_CREDIT_NOTE", date);
    jdbc.update("""
        INSERT INTO purchasing.supplier_invoice (id, company_id, number, kind, credited_invoice_id, supplier_id,
          supplier_number, po_id, invoice_date, due_date, net, vat, gross, received_value, max_deviation_pct,
          match_status, match_details, recorded_by, recorded_at)
        VALUES (?, ?, ?, 'CREDIT_NOTE', ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 'MATCHED', ?, ?, ?)
        """, id, company, number, invoiceId, inv.get("supplier_id"), c.supplierNumber(), inv.get("po_id"), date, date,
        net, vat, net.add(vat), c.reason(), support.me(), PurchasingSupport.now());
    for (Object[] l : lines) {
      jdbc.update("INSERT INTO purchasing.supplier_invoice_line (invoice_id, po_line_id, qty_primary, qty_secondary, "
          + "unit_price, net, vat, received_value, deviation_pct) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", l);
    }
    audit.record("purchasing", "SupplierInvoice", number, "CREDIT_NOTE", null, Map.of("invoice", inv.get("number"),
        "net", net.toPlainString()), c.reason(), company);
    return id;
  }

  /** Cancels a recorded (not yet BAP) invoice; the invoiced quantities are released. */
  public void cancel(UUID invoiceId, String reason) {
    access.require("purchasing:invoice:update");
    PurchasingSupport.requireReason(reason);
    Map<String, Object> inv = support.row("supplier_invoice", invoiceId, true);
    if (!"RECORDED".equals(inv.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_DOCUMENT_NOT_EDITABLE", inv.get("number"),
          inv.get("status"));
    }
    if ("INVOICE".equals(inv.get("kind"))) {
      for (Map<String, Object> l : jdbc.queryForList("SELECT * FROM purchasing.supplier_invoice_line WHERE "
          + "invoice_id = ?", invoiceId)) {
        jdbc.update("UPDATE purchasing.po_line SET invoiced_primary = invoiced_primary - ?, invoiced_secondary = "
            + "invoiced_secondary - coalesce(?, 0) WHERE id = ?", l.get("qty_primary"), l.get("qty_secondary"),
            l.get("po_line_id"));
      }
    }
    jdbc.update("UPDATE purchasing.supplier_invoice SET status = 'CANCELLED', version = version + 1 WHERE id = ?",
        invoiceId);
    audit.record("purchasing", "SupplierInvoice", (String) inv.get("number"), "CANCEL", Map.of("status", "RECORDED"),
        Map.of("status", "CANCELLED"), reason, (UUID) inv.get("company_id"));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID invoiceId) {
    access.require("purchasing:invoice:read");
    Map<String, Object> inv = new LinkedHashMap<>(support.row("supplier_invoice", invoiceId, false));
    inv.put("lines", support.withItemCodes(jdbc.queryForList("SELECT il.*, pl.line_no, pl.item_id, "
        + "pl.unit_price AS po_price, "
        + "pl.qty_primary AS ordered_primary, pl.accepted_primary FROM purchasing.supplier_invoice_line il JOIN "
        + "purchasing.po_line pl ON pl.id = il.po_line_id WHERE il.invoice_id = ? ORDER BY pl.line_no", invoiceId)));
    return inv;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, int page, int size) {
    access.require("purchasing:invoice:read");
    String s = status == null ? "" : status;
    String where = " FROM purchasing.supplier_invoice WHERE company_id = ? AND (? = '' OR status = ?)";
    return support.page("SELECT count(*)" + where, "SELECT id, number, kind, supplier_id, supplier_number, po_id, "
        + "invoice_date, due_date, gross, match_status, max_deviation_pct, status, recorded_by, bap_by" + where
        + " ORDER BY recorded_at DESC", page, size, companyId, s, s);
  }
}
