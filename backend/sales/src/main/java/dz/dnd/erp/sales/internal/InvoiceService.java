package dz.dnd.erp.sales.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.sales.SalesEvents;
import dz.dnd.erp.tax.TaxEngine;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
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
 * Customer invoices built only from delivered (POD) delivery notes — the order ↔ BL ↔ invoice match holds by
 * construction (O2C PCI 4/5) — with the customer's RC and NIF; credit notes justified and validated by another
 * user (PCI 6).
 */
@Service("salesInvoiceService")
@Transactional
public class InvoiceService {

  public record CreditLine(UUID invoiceLineId, BigDecimal qtyPrimary) {
  }

  private final JdbcTemplate jdbc;
  private final SalesSupport support;
  private final ItemCatalog items;
  private final PartnerDirectory partners;
  private final TaxEngine tax;
  private final Ledger ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final ApplicationEventPublisher events;

  InvoiceService(JdbcTemplate jdbc, SalesSupport support, ItemCatalog items, PartnerDirectory partners, TaxEngine tax,
      Ledger ledger, AccessControl access, SegregationOfDuties sod, ControlRules rules, Parameters parameters,
      NumberingService numbering, AuditTrail audit, ApplicationEventPublisher events) {
    this.jdbc = jdbc;
    this.support = support;
    this.items = items;
    this.partners = partners;
    this.tax = tax;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.events = events;
  }

  /** Revenue account of an item from its accounting category (parameter {@code sales.revenue-accounts}). */
  String revenueAccount(UUID company, ItemCatalog.ItemView item) {
    String map = parameters.string("sales.revenue-accounts", company,
        "PRODUIT:701,SOUSPRODUIT:703,EMBALLAGE:708,DEFAULT:700");
    String fallback = "700";
    for (String pair : map.split(",")) {
      String[] kv = pair.trim().split(":");
      if (kv.length == 2 && kv[0].equals(item.accountCategory())) {
        return kv[1];
      }
      if (kv.length == 2 && "DEFAULT".equals(kv[0])) {
        fallback = kv[1];
      }
    }
    return fallback;
  }

  /** Invoices every delivered and not yet invoiced delivery note of the order. */
  public UUID invoiceOrder(UUID orderId) {
    access.require("sales:invoice:create");
    Map<String, Object> o = support.row("sales_order", orderId, true);
    UUID company = (UUID) o.get("company_id");
    List<Map<String, Object>> deliveries = jdbc.queryForList("SELECT * FROM sales.delivery WHERE order_id = ? AND "
        + "status IN ('SHIPPED', 'DELIVERED') FOR UPDATE", orderId);
    boolean withoutPod = deliveries.stream().anyMatch(d -> "SHIPPED".equals(d.get("status")));
    List<Map<String, Object>> delivered = deliveries.stream().filter(d -> "DELIVERED".equals(d.get("status")))
        .toList();
    // PCI 4: no invoice without a signed delivery note
    rules.enforce("O2C_PCI_4_POD_REQUIRED", company, delivered.isEmpty() || withoutPod && parameters.bool(
        "sales.invoice.all-deliveries-signed", company, false), o.get("number"));
    if (delivered.isEmpty()) {
      throw new BusinessException("SAL_NOTHING_TO_INVOICE", o.get("number"));
    }
    PartnerDirectory.PartnerView customer = partners.find((UUID) o.get("customer_id")).orElseThrow();
    // PCI 5: identity of the customer (RC and NIF) on the invoice
    rules.enforce("O2C_PCI_5_CUSTOMER_ID", company, blank(customer.rc()) || blank(customer.nif()), customer.code());
    LocalDate today = LocalDate.now();
    UUID id = UUID.randomUUID();
    String number = numbering.next(company, "SALES_INVOICE", today);
    Map<String, BigDecimal[]> byAccount = new LinkedHashMap<>();
    BigDecimal net = BigDecimal.ZERO;
    BigDecimal vat = BigDecimal.ZERO;
    List<Object[]> lines = new ArrayList<>();
    for (Map<String, Object> d : delivered) {
      for (Map<String, Object> dl : jdbc.queryForList("SELECT dl.*, ol.unit_price, ol.discount_pct, ol.price_basis, "
          + "ol.vat_code, ol.promotion_code FROM sales.delivery_line dl JOIN sales.order_line ol ON ol.id = "
          + "dl.order_line_id WHERE dl.delivery_id = ? AND NOT dl.invoiced", d.get("id"))) {
        ItemCatalog.ItemView item = items.find((UUID) dl.get("item_id")).orElseThrow();
        BigDecimal qty = (BigDecimal) dl.get("accepted_primary");
        BigDecimal weight = dl.get("qty_secondary") == null ? null : ((BigDecimal) dl.get("qty_secondary"))
            .multiply(qty).divide(((BigDecimal) dl.get("qty_primary")), 3, RoundingMode.HALF_UP);
        BigDecimal basis = "SECONDARY".equals(dl.get("price_basis")) && weight != null ? weight : qty;
        BigDecimal pct = (BigDecimal) dl.get("discount_pct");
        if (dl.get("promotion_code") != null) {
          pct = pct.add(jdbc.queryForList("SELECT pct FROM sales.promotion WHERE company_id = ? AND code = ?",
              BigDecimal.class, company, dl.get("promotion_code")).stream().findFirst().orElse(BigDecimal.ZERO));
        }
        BigDecimal lineNet = basis.multiply((BigDecimal) dl.get("unit_price")).multiply(BigDecimal.ONE.subtract(
            pct.min(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)))
            .setScale(2, RoundingMode.HALF_UP);
        TaxEngine.VatSplit split = tax.vatOnNet((String) dl.get("vat_code"), lineNet, today);
        String account = revenueAccount(company, item);
        byAccount.computeIfAbsent(account, a -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
        byAccount.get(account)[0] = byAccount.get(account)[0].add(lineNet);
        byAccount.get(account)[1] = byAccount.get(account)[1].add(split.vat());
        net = net.add(lineNet);
        vat = vat.add(split.vat());
        lines.add(new Object[] {UUID.randomUUID(), id, dl.get("id"), dl.get("order_line_id"), dl.get("item_id"), qty,
            weight, dl.get("unit_price"), pct, lineNet, dl.get("vat_code"), split.vat(), account});
      }
    }
    LocalDate due = today.plusDays(customer.paymentTermsDays());
    jdbc.update("INSERT INTO sales.invoice (id, company_id, number, customer_id, order_id, invoice_date, due_date, "
        + "net, "
        + "vat, gross, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, company, number,
        customer.id(), orderId, today, due, net, vat, net.add(vat), support.me(), Timestamp.from(Instant.now()));
    for (Object[] l : lines) {
      jdbc.update("INSERT INTO sales.invoice_line (id, invoice_id, delivery_line_id, order_line_id, item_id, "
          + "qty_primary, qty_secondary, unit_price, discount_pct, net, vat_code, vat, revenue_account) VALUES "
          + "(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", l);
      jdbc.update("UPDATE sales.delivery_line SET invoiced = TRUE WHERE id = ?", l[2]);
      jdbc.update("UPDATE sales.order_line SET invoiced_primary = invoiced_primary + ? WHERE id = ?", l[5], l[3]);
    }
    List<String> entries = new ArrayList<>();
    byAccount.forEach((account, amounts) -> entries.add(ledger.post(new Ledger.PostingRequest(company,
        "CUSTOMER_INVOICE", today, number, "Facture " + number + " — " + customer.legalName(), customer.id(), due,
        Map.of("gross", amounts[0].add(amounts[1]), "net", amounts[0], "vat", amounts[1]),
        Map.of("revenueAccount", account), cc((String) o.get("cost_center")), "sales", "SalesInvoice",
        id + "/" + account)).number()));
    jdbc.update("UPDATE sales.invoice SET entry_number = ? WHERE id = ?", String.join(",", entries), id);
    for (Map<String, Object> d : delivered) {
      jdbc.update("UPDATE sales.delivery SET status = 'INVOICED' WHERE id = ?", d.get("id"));
    }
    Long open = jdbc.queryForObject("SELECT count(*) FROM sales.order_line WHERE order_id = ? AND invoiced_primary < "
        + "qty_primary", Long.class, orderId);
    if (open == 0) {
      jdbc.update("UPDATE sales.sales_order SET status = 'INVOICED', version = version + 1 WHERE id = ?", orderId);
    }
    audit.record("sales", "Invoice", number, "POST", null, Map.of("order", o.get("number"), "gross",
        net.add(vat).toPlainString()), null, company);
    events.publishEvent(new SalesEvents.InvoicePosted(company, id, number, customer.id(), net.add(vat)));
    return id;
  }

  static Map<String, String> cc(String costCenter) {
    return costCenter == null || costCenter.isBlank() ? Map.of() : Map.of("CC", costCenter);
  }

  private static boolean blank(String s) {
    return s == null || s.isBlank();
  }

  // ------------------------------------------------------------------ credit notes (PCI 6)

  public UUID createCreditNote(UUID invoiceId, String reason, List<CreditLine> lines) {
    access.require("sales:creditnote:create");
    SalesSupport.requireReason(reason);
    Map<String, Object> inv = support.row("invoice", invoiceId, true);
    if (lines == null || lines.isEmpty()) {
      throw new BusinessException("INV_LINES_REQUIRED");
    }
    UUID id = UUID.randomUUID();
    BigDecimal net = BigDecimal.ZERO;
    BigDecimal vat = BigDecimal.ZERO;
    List<Object[]> rows = new ArrayList<>();
    for (CreditLine c : lines) {
      Map<String, Object> il = jdbc.queryForList("SELECT * FROM sales.invoice_line WHERE id = ? AND invoice_id = ?",
          c.invoiceLineId(), invoiceId).stream().findFirst()
          .orElseThrow(() -> new BusinessException("SAL_INVOICE_LINE_UNKNOWN"));
      BigDecimal credited = jdbc.queryForObject("SELECT coalesce(sum(cl.qty_primary), 0) FROM "
          + "sales.credit_note_line cl "
          + "JOIN sales.credit_note cn ON cn.id = cl.credit_note_id WHERE cl.invoice_line_id = ? AND cn.status <> "
          + "'REJECTED'", BigDecimal.class, c.invoiceLineId());
      credited = credited == null ? BigDecimal.ZERO : credited;
      BigDecimal invoiced = (BigDecimal) il.get("qty_primary");
      if (c.qtyPrimary().signum() <= 0 || credited.add(c.qtyPrimary()).compareTo(invoiced) > 0) {
        throw new BusinessException("SAL_CREDIT_EXCEEDS_INVOICE", invoiced.subtract(credited).toPlainString());
      }
      BigDecimal lineNet = ((BigDecimal) il.get("net")).multiply(c.qtyPrimary()).divide(invoiced, 2,
          RoundingMode.HALF_UP);
      BigDecimal lineVat = ((BigDecimal) il.get("vat")).multiply(c.qtyPrimary()).divide(invoiced, 2,
          RoundingMode.HALF_UP);
      net = net.add(lineNet);
      vat = vat.add(lineVat);
      rows.add(new Object[] {UUID.randomUUID(), id, c.invoiceLineId(), c.qtyPrimary(), lineNet, lineVat});
    }
    jdbc.update("INSERT INTO sales.credit_note (id, company_id, invoice_id, customer_id, reason, net, vat, gross, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, inv.get("company_id"), invoiceId,
        inv.get("customer_id"), reason, net, vat, net.add(vat), support.me(), Timestamp.from(Instant.now()));
    for (Object[] r : rows) {
      jdbc.update("INSERT INTO sales.credit_note_line (id, credit_note_id, invoice_line_id, qty_primary, net, vat) "
          + "VALUES (?, ?, ?, ?, ?, ?)", r);
    }
    audit.record("sales", "CreditNote", id.toString(), "CREATE", null, Map.of("invoice", inv.get("number"), "gross",
        net.add(vat).toPlainString()), reason, (UUID) inv.get("company_id"));
    return id;
  }

  /** Validation by another user than the author, never by collections (role SoD), then posting. */
  public Map<String, Object> validateCreditNote(UUID creditNoteId) {
    access.require("sales:creditnote:validate");
    Map<String, Object> cn = support.row("credit_note", creditNoteId, true);
    if (!"DRAFT".equals(cn.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "SAL_CREDITNOTE_NOT_DRAFT");
    }
    sod.assertDistinct("O2C_CREDITNOTE", (String) cn.get("created_by"), support.me());
    UUID company = (UUID) cn.get("company_id");
    Map<String, Object> inv = support.row("invoice", (UUID) cn.get("invoice_id"), true);
    Map<String, Object> order = support.row("sales_order", (UUID) inv.get("order_id"), false);
    String number = numbering.next(company, "SALES_CREDIT_NOTE", LocalDate.now());
    Map<String, BigDecimal[]> byAccount = new HashMap<>();
    for (Map<String, Object> l : jdbc.queryForList("SELECT cl.*, il.revenue_account FROM sales.credit_note_line cl "
        + "JOIN "
        + "sales.invoice_line il ON il.id = cl.invoice_line_id WHERE cl.credit_note_id = ?", creditNoteId)) {
      BigDecimal[] a = byAccount.computeIfAbsent((String) l.get("revenue_account"),
          k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
      a[0] = a[0].add((BigDecimal) l.get("net"));
      a[1] = a[1].add((BigDecimal) l.get("vat"));
    }
    List<String> entries = new ArrayList<>();
    byAccount.forEach((account, a) -> entries.add(ledger.post(new Ledger.PostingRequest(company,
        "CUSTOMER_CREDIT_NOTE", LocalDate.now(), number, "Avoir " + number + " / " + inv.get("number"),
        (UUID) cn.get("customer_id"), null, Map.of("net", a[0], "vat", a[1], "gross", a[0].add(a[1])),
        Map.of("revenueAccount", account), cc((String) order.get("cost_center")), "sales", "SalesCreditNote",
        creditNoteId + "/" + account)).number()));
    jdbc.update("UPDATE sales.credit_note SET status = 'VALIDATED', number = ?, validated_by = ?, validated_at = ?, "
        + "entry_number = ?, version = version + 1 WHERE id = ?", number, support.me(), Timestamp.from(Instant.now()),
        String.join(",", entries), creditNoteId);
    BigDecimal credited = ((BigDecimal) inv.get("credited")).add((BigDecimal) cn.get("gross"));
    jdbc.update("UPDATE sales.invoice SET credited = ?, status = CASE WHEN ? >= gross THEN 'CREDITED' ELSE status END, "
        + "version = version + 1 WHERE id = ?", credited, credited, inv.get("id"));
    audit.record("sales", "CreditNote", number, "VALIDATE", Map.of("status", "DRAFT"), Map.of("status", "VALIDATED"),
        (String) cn.get("reason"), company);
    return creditNote(creditNoteId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> creditNote(UUID id) {
    access.require("sales:creditnote:read");
    Map<String, Object> cn = new LinkedHashMap<>(support.row("credit_note", id, false));
    cn.put("lines", jdbc.queryForList("SELECT * FROM sales.credit_note_line WHERE credit_note_id = ?", id));
    cn.put("invoice_number", jdbc.queryForObject("SELECT number FROM sales.invoice WHERE id = ?", String.class,
        cn.get("invoice_id")));
    return cn;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> creditNotes(UUID companyId, int page, int size) {
    access.require("sales:creditnote:read");
    return support.page("SELECT cn.*, i.number AS invoice_number", "FROM sales.credit_note cn JOIN sales.invoice i ON "
        + "i.id = cn.invoice_id WHERE cn.company_id = ?", "ORDER BY cn.created_at DESC", new Object[] {companyId}, page,
        size);
  }

  // ------------------------------------------------------------------ queries

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID invoiceId) {
    access.require("sales:invoice:read");
    Map<String, Object> inv = new LinkedHashMap<>(support.row("invoice", invoiceId, false));
    partners.find((UUID) inv.get("customer_id")).ifPresent(p -> {
      inv.put("customer_name", p.legalName());
      inv.put("customer_rc", p.rc());
      inv.put("customer_nif", p.nif());
    });
    List<Map<String, Object>> lines = new ArrayList<>();
    for (Map<String, Object> l : jdbc.queryForList("SELECT * FROM sales.invoice_line WHERE invoice_id = ?",
        invoiceId)) {
      Map<String, Object> m = new LinkedHashMap<>(l);
      items.find((UUID) l.get("item_id")).ifPresent(i -> {
        m.put("item_code", i.code());
        m.put("item_name", i.nameFr());
      });
      lines.add(m);
    }
    inv.put("lines", lines);
    inv.put("creditNotes", jdbc.queryForList("SELECT id, number, status, gross, reason FROM sales.credit_note WHERE "
        + "invoice_id = ? ORDER BY created_at", invoiceId));
    return inv;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, int page, int size) {
    access.require("sales:invoice:read");
    String st = status == null ? "" : status;
    PageResponse<Map<String, Object>> p = support.page("SELECT *", "FROM sales.invoice WHERE company_id = ? AND "
        + "(? = '' OR status = ?)", "ORDER BY invoice_date DESC, number DESC", new Object[] {companyId, st, st}, page,
        size);
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Map<String, Object> r : p.content()) {
      Map<String, Object> m = new LinkedHashMap<>(r);
      partners.find((UUID) r.get("customer_id")).ifPresent(c -> m.put("customer_name", c.legalName()));
      rows.add(m);
    }
    return new PageResponse<>(rows, p.page(), p.size(), p.totalElements(), p.totalPages());
  }
}
