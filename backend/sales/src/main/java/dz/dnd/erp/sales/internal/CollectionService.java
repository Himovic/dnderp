package dz.dnd.erp.sales.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.tax.TaxEngine;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Collections: customer receipts posted and lettered against the invoices they settle (O2C PCI 7), aged balance
 * and automatic dunning — preventive before the due date, curative by levels after it (PCI 6).
 */
@Service
@Transactional
public class CollectionService {

  public record ReceiptCommand(UUID customerId, LocalDate date, BigDecimal amount, String method, String bankAccount,
      String reference, List<UUID> invoiceIds) {
  }

  private final JdbcTemplate jdbc;
  private final SalesSupport support;
  private final PartnerDirectory partners;
  private final Ledger ledger;
  private final TaxEngine tax;
  private final AccessControl access;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final Notifications notifications;
  private final AuditTrail audit;

  CollectionService(JdbcTemplate jdbc, SalesSupport support, PartnerDirectory partners, Ledger ledger, TaxEngine tax,
      AccessControl access, Parameters parameters, NumberingService numbering, Notifications notifications,
      AuditTrail audit) {
    this.jdbc = jdbc;
    this.support = support;
    this.partners = partners;
    this.ledger = ledger;
    this.tax = tax;
    this.access = access;
    this.parameters = parameters;
    this.numbering = numbering;
    this.notifications = notifications;
    this.audit = audit;
  }

  /** Records a receipt, settles the selected invoices (oldest first) and letters the fully settled ones. */
  public Map<String, Object> receive(UUID companyId, ReceiptCommand c) {
    access.require("treasury:receipt:create");
    PartnerDirectory.PartnerView customer = partners.requireUsable(c.customerId(), "CUSTOMER");
    if (c.amount() == null || c.amount().signum() <= 0) {
      throw new BusinessException("SAL_RECEIPT_AMOUNT_INVALID");
    }
    if (c.bankAccount() == null || c.bankAccount().isBlank()) {
      throw new BusinessException("SAL_RECEIPT_ACCOUNT_REQUIRED");
    }
    LocalDate date = c.date() == null ? LocalDate.now() : c.date();
    String method = c.method() == null ? "TRANSFER" : c.method();
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "CUSTOMER_RECEIPT", date);
    BigDecimal stamp = "CASH".equals(method) ? tax.cashStampDuty(c.amount(), date) : BigDecimal.ZERO;
    Ledger.PostedEntry entry = ledger.post(new Ledger.PostingRequest(companyId, "CUSTOMER_RECEIPT", date, number,
        "Encaissement " + number + " — " + customer.legalName(), customer.id(), null, Map.of("amount", c.amount()),
        Map.of("bankAccount", c.bankAccount().trim()), Map.of(), "sales", "CustomerReceipt", id.toString()));
    jdbc.update("INSERT INTO sales.customer_receipt (id, company_id, number, customer_id, receipt_date, amount, "
        + "method, "
        + "bank_account, reference, stamp, entry_number, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
        + "?, ?, ?)", id, companyId, number, customer.id(), date, c.amount(), method, c.bankAccount().trim(),
        c.reference(), stamp, entry.number(), support.me(), Timestamp.from(Instant.now()));
    BigDecimal left = c.amount();
    List<String> settled = new ArrayList<>();
    List<UUID> invoiceIds = c.invoiceIds() == null || c.invoiceIds().isEmpty()
        ? jdbc.queryForList("SELECT id FROM sales.invoice WHERE company_id = ? AND customer_id = ? AND status IN "
            + "('POSTED', 'PARTIALLY_PAID') ORDER BY due_date", UUID.class, companyId, customer.id())
        : c.invoiceIds();
    for (UUID invoiceId : invoiceIds) {
      if (left.signum() <= 0) {
        break;
      }
      Map<String, Object> inv = support.row("invoice", invoiceId, true);
      BigDecimal due = ((BigDecimal) inv.get("gross")).subtract((BigDecimal) inv.get("credited"))
          .subtract((BigDecimal) inv.get("paid"));
      if (due.signum() <= 0) {
        continue;
      }
      BigDecimal pay = due.min(left);
      left = left.subtract(pay);
      boolean full = pay.compareTo(due) == 0;
      jdbc.update("UPDATE sales.invoice SET paid = paid + ?, status = ?, version = version + 1 WHERE id = ?", pay,
          full ? "PAID" : "PARTIALLY_PAID", invoiceId);
      settled.add((String) inv.get("number"));
      if (full) {
        letter(companyId, invoiceId, id);
      }
    }
    audit.record("sales", "CustomerReceipt", number, "RECEIVE", null, Map.of("amount", c.amount().toPlainString(),
        "settled", String.join(",", settled)), c.reference(), companyId);
    Map<String, Object> out = new LinkedHashMap<>(support.row("customer_receipt", id, false));
    out.put("settled", settled);
    out.put("unapplied", left);
    return out;
  }

  /** Letters the receivable lines of a fully paid invoice (and its credit notes) with the receipt line. */
  private void letter(UUID companyId, UUID invoiceId, UUID receiptId) {
    List<UUID> entryIds = new ArrayList<>();
    jdbc.queryForList("SELECT DISTINCT revenue_account FROM sales.invoice_line WHERE invoice_id = ?", String.class,
        invoiceId).forEach(account -> ledger.findBySource("SalesInvoice", invoiceId + "/" + account)
            .ifPresent(e -> entryIds.add(e.entryId())));
    for (Map<String, Object> cn : jdbc.queryForList("SELECT cn.id, il.revenue_account FROM sales.credit_note cn JOIN "
        + "sales.credit_note_line cl ON cl.credit_note_id = cn.id JOIN sales.invoice_line il ON il.id = "
        + "cl.invoice_line_id WHERE cn.invoice_id = ? AND cn.status = 'VALIDATED'", invoiceId)) {
      ledger.findBySource("SalesCreditNote", cn.get("id") + "/" + cn.get("revenue_account"))
          .ifPresent(e -> entryIds.add(e.entryId()));
    }
    ledger.findBySource("CustomerReceipt", receiptId.toString()).ifPresent(e -> entryIds.add(e.entryId()));
    Map<String, Object> inv = support.row("invoice", invoiceId, false);
    List<UUID> lines = ledger.openItems(companyId, (UUID) inv.get("customer_id"), "CUSTOMER").stream()
        .filter(i -> entryIds.contains(i.entryId())).map(Ledger.OpenItem::lineId).toList();
    BigDecimal sum = ledger.openItems(companyId, (UUID) inv.get("customer_id"), "CUSTOMER").stream()
        .filter(i -> lines.contains(i.lineId())).map(Ledger.OpenItem::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
    if (lines.size() > 1 && sum.signum() == 0) {
      String code = ledger.letter(companyId, lines);
      jdbc.update("UPDATE sales.customer_receipt SET lettering = ? WHERE id = ?", code, receiptId);
    }
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> receipts(UUID companyId, int page, int size) {
    access.require("sales:invoice:read");
    PageResponse<Map<String, Object>> p = support.page("SELECT *", "FROM sales.customer_receipt WHERE company_id = ?",
        "ORDER BY receipt_date DESC, number DESC", new Object[] {companyId}, page, size);
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Map<String, Object> r : p.content()) {
      Map<String, Object> m = new LinkedHashMap<>(r);
      partners.find((UUID) r.get("customer_id")).ifPresent(cu -> m.put("customer_name", cu.legalName()));
      rows.add(m);
    }
    return new PageResponse<>(rows, p.page(), p.size(), p.totalElements(), p.totalPages());
  }

  /** Aged balance of open invoices per customer: not due, 1-30, 31-60, 61-90, over 90 days. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> aging(UUID companyId, LocalDate asOf) {
    access.require("sales:invoice:read");
    LocalDate date = asOf == null ? LocalDate.now() : asOf;
    Map<UUID, Map<String, Object>> byCustomer = new LinkedHashMap<>();
    for (Map<String, Object> inv : jdbc.queryForList("SELECT customer_id, due_date, gross - credited - paid AS open "
        + "FROM sales.invoice WHERE company_id = ? AND status IN ('POSTED', 'PARTIALLY_PAID') AND gross - credited - "
        + "paid > 0 ORDER BY customer_id", companyId)) {
      UUID customer = (UUID) inv.get("customer_id");
      Map<String, Object> row = byCustomer.computeIfAbsent(customer, k -> {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("customer_id", k);
        partners.find(k).ifPresent(p -> {
          m.put("customer_code", p.code());
          m.put("customer_name", p.legalName());
          m.put("credit_limit", p.creditLimit());
        });
        for (String b : List.of("not_due", "d30", "d60", "d90", "over90", "total")) {
          m.put(b, BigDecimal.ZERO);
        }
        return m;
      });
      long late = ChronoUnit.DAYS.between(((java.sql.Date) inv.get("due_date")).toLocalDate(), date);
      String bucket = late <= 0 ? "not_due" : late <= 30 ? "d30" : late <= 60 ? "d60" : late <= 90 ? "d90" : "over90";
      BigDecimal open = (BigDecimal) inv.get("open");
      row.put(bucket, ((BigDecimal) row.get(bucket)).add(open));
      row.put("total", ((BigDecimal) row.get("total")).add(open));
    }
    return new ArrayList<>(byCustomer.values());
  }

  /**
   * Dunning: preventive reminder N days before the due date, curative levels after it (parameters
   * {@code sales.dunning.preventive-days}, {@code sales.dunning.levels}); each reminder is sent once.
   */
  public int runDunning(UUID companyId) {
    LocalDate today = LocalDate.now();
    int preventive = parameters.integer("sales.dunning.preventive-days", companyId, 3);
    String[] levels = parameters.string("sales.dunning.levels", companyId, "1,15,30").split(",");
    int sent = 0;
    for (Map<String, Object> inv : jdbc.queryForList("SELECT * FROM sales.invoice WHERE company_id = ? AND status IN "
        + "('POSTED', 'PARTIALLY_PAID')", companyId)) {
      LocalDate due = ((java.sql.Date) inv.get("due_date")).toLocalDate();
      long late = ChronoUnit.DAYS.between(due, today);
      String kind = null;
      int level = 0;
      if (late < 0 && -late <= preventive) {
        kind = "PREVENTIVE";
      } else {
        for (int i = levels.length - 1; i >= 0; i--) {
          if (late >= Integer.parseInt(levels[i].trim())) {
            kind = "CURATIVE";
            level = i + 1;
            break;
          }
        }
      }
      if (kind == null) {
        continue;
      }
      int inserted = jdbc.update("INSERT INTO sales.dunning (id, company_id, invoice_id, level, kind, sent_at) "
          + "VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (invoice_id, kind, level) DO NOTHING", UUID.randomUUID(), companyId,
          inv.get("id"), level, kind, Timestamp.from(Instant.now()));
      if (inserted > 0) {
        sent++;
        String customer = partners.find((UUID) inv.get("customer_id")).map(PartnerDirectory.PartnerView::legalName)
            .orElse("");
        notifications.notifyRole("ACCOUNTANT", "SALES", ("PREVENTIVE".equals(kind) ? "Relance préventive "
            : "Relance niveau " + level + " ") + inv.get("number") + " — " + customer,
            "Échéance " + due + ", reste " + ((BigDecimal) inv.get("gross")).subtract((BigDecimal) inv.get("credited"))
                .subtract((BigDecimal) inv.get("paid")).toPlainString(), "/sales/invoices/" + inv.get("id"));
      }
    }
    return sent;
  }

  public int runDunningNow(UUID companyId) {
    access.require("sales:collection:update");
    return runDunning(companyId);
  }

  @Scheduled(cron = "${erp.sales.dunning-cron:0 30 7 * * *}")
  @SchedulerLock(name = "sales-dunning", lockAtMostFor = "PT30M")
  public void scheduledDunning() {
    jdbc.queryForList("SELECT DISTINCT company_id FROM sales.invoice WHERE status IN ('POSTED', 'PARTIALLY_PAID')",
        UUID.class).forEach(this::runDunning);
  }
}
