package dz.dnd.erp.treasury.internal;

import dz.dnd.erp.finance.ClosingCheck;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Treasury: bank accounts and signature mandates, statement import and automatic reconciliation,
 * payment proposals and double-signature transfer orders with RIB anti-fraud control, cheques,
 * cash forecast. Every bank validation is audited.
 */
@Service
@Transactional
public class TreasuryService implements ClosingCheck {

  private final JdbcTemplate jdbc;
  private final Ledger ledger;
  private final PartnerDirectory partners;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  TreasuryService(JdbcTemplate jdbc, Ledger ledger, PartnerDirectory partners, AccessControl access,
      SegregationOfDuties sod, ControlRules rules, Parameters parameters, NumberingService numbering, AuditTrail audit,
      CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.ledger = ledger;
    this.partners = partners;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.require().username();
  }

  // ------------------------------------------------------------------ accounts and mandates

  public UUID createBankAccount(UUID companyId, String code, String bankName, String rib, String currency,
      String glAccount) {
    access.require("treasury:account:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO treasury.bank_account (id, company_id, code, bank_name, rib, currency, gl_account, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, code, bankName, rib,
        currency == null ? "DZD" : currency, glAccount, me(), Timestamp.from(Instant.now()));
    audit.record("treasury", "BankAccount", id.toString(), "CREATE", null, Map.of("code", code, "bank", bankName,
        "gl", glAccount), null, companyId);
    return id;
  }

  public UUID grantMandate(UUID bankAccountId, String username, BigDecimal maxAmount, LocalDate from, LocalDate to) {
    access.require("treasury:mandate:create");
    sod.assertDistinct("TRS_MANDATE_SELF_GRANT", me(), username);
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO treasury.signatory_mandate (id, bank_account_id, username, max_amount, valid_from, "
        + "valid_to, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, bankAccountId, username, maxAmount,
        from == null ? LocalDate.now() : from, to, me(), Timestamp.from(Instant.now()));
    audit.record("treasury", "SignatoryMandate", id.toString(), "CREATE", null,
        Map.of("account", bankAccountId.toString(), "user", username, "max", maxAmount.toPlainString()));
    return id;
  }

  Map<String, Object> bankAccount(UUID id) {
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM treasury.bank_account WHERE id = ?", id);
    if (rows.isEmpty()) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "BankAccount", id);
    }
    return rows.get(0);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> bankAccounts(UUID companyId) {
    access.require("treasury:account:read");
    return jdbc.queryForList("SELECT id, code, bank_name, rib, currency, gl_account, active FROM treasury.bank_account "
        + "WHERE company_id = ? ORDER BY code", companyId);
  }

  // ------------------------------------------------------------------ statements

  @Transactional(readOnly = true)
  public List<Map<String, Object>> statementFormats() {
    access.require("treasury:statement:read");
    return jdbc.queryForList("SELECT code, label FROM treasury.statement_format ORDER BY code");
  }

  /** Imports a statement file with a parameterised format; a file cannot be imported twice. */
  public Map<String, Object> importStatement(UUID bankAccountId, String formatCode, String filename, byte[] content) {
    access.require("treasury:statement:create");
    Map<String, Object> account = bankAccount(bankAccountId);
    Map<String, Object> format = jdbc.queryForList("SELECT * FROM treasury.statement_format WHERE code = ?",
        formatCode).stream().findFirst().orElseThrow(() -> new BusinessException("TRS_FORMAT_UNKNOWN", formatCode));
    String sha = sha256(content);
    if (jdbc.queryForObject("SELECT count(*) FROM treasury.bank_statement WHERE bank_account_id = ? AND sha256 = ?",
        Long.class, bankAccountId, sha) > 0) {
      throw new BusinessException(HttpStatus.CONFLICT, "TRS_STATEMENT_ALREADY_IMPORTED", filename);
    }
    List<Object[]> parsed = parse(format, new String(content, StandardCharsets.UTF_8));
    UUID statementId = UUID.randomUUID();
    LocalDate last = parsed.stream().map(p -> (LocalDate) p[0]).max(LocalDate::compareTo).orElse(LocalDate.now());
    jdbc.update("INSERT INTO treasury.bank_statement (id, bank_account_id, statement_date, filename, sha256, "
        + "imported_by, imported_at) VALUES (?, ?, ?, ?, ?, ?, ?)", statementId, bankAccountId, last, filename, sha,
        me(), Timestamp.from(Instant.now()));
    for (Object[] p : parsed) {
      jdbc.update("INSERT INTO treasury.statement_line (id, statement_id, bank_account_id, operation_date, label, "
          + "reference, amount) VALUES (?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), statementId, bankAccountId, p[0],
          p[1], p[2], p[3]);
    }
    audit.record("treasury", "BankStatement", statementId.toString(), "IMPORT", null,
        Map.of("file", filename, "lines", parsed.size(), "sha256", sha), null, (UUID) account.get("company_id"));
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("statementId", statementId);
    result.put("lines", parsed.size());
    result.put("matched", autoReconcile(bankAccountId));
    return result;
  }

  private static List<Object[]> parse(Map<String, Object> f, String text) {
    List<Object[]> out = new ArrayList<>();
    String delimiter = java.util.regex.Pattern.quote((String) f.get("delimiter"));
    DateTimeFormatter dates = DateTimeFormatter.ofPattern((String) f.get("date_pattern"));
    boolean comma = Boolean.TRUE.equals(f.get("decimal_comma"));
    try (BufferedReader reader = new BufferedReader(new StringReader(text.replace("﻿", "")))) {
      String line;
      int n = 0;
      while ((line = reader.readLine()) != null) {
        if (n++ < (Integer) f.get("skip_lines") || line.isBlank()) {
          continue;
        }
        String[] c = line.split(delimiter, -1);
        try {
          LocalDate date = LocalDate.parse(c[(Integer) f.get("date_column")].trim(), dates);
          BigDecimal amount;
          if (f.get("amount_column") != null) {
            amount = number(c[(Integer) f.get("amount_column")], comma);
          } else {
            amount = number(c[(Integer) f.get("credit_column")], comma)
                .subtract(number(c[(Integer) f.get("debit_column")], comma));
          }
          String ref = f.get("reference_column") == null ? null : c[(Integer) f.get("reference_column")].trim();
          out.add(new Object[] {date, c[(Integer) f.get("label_column")].trim(), ref, amount});
        } catch (RuntimeException e) {
          throw new BusinessException("TRS_STATEMENT_LINE_INVALID", n, e.getMessage());
        }
      }
    } catch (IOException e) {
      throw new BusinessException("TRS_STATEMENT_LINE_INVALID", 0, e.getMessage());
    }
    return out;
  }

  private static BigDecimal number(String s, boolean comma) {
    String v = s == null ? "" : s.trim().replace(" ", "").replace(" ", "");
    if (v.isEmpty()) {
      return BigDecimal.ZERO;
    }
    return new BigDecimal(comma ? v.replace(".", "").replace(',', '.') : v.replace(",", ""));
  }

  /**
   * Automatic reconciliation rules: same amount and sign on the bank GL account, operation date within
   * ± N days (parameter), reference contained in the label preferred; a single candidate is required.
   */
  public int autoReconcile(UUID bankAccountId) {
    Map<String, Object> account = bankAccount(bankAccountId);
    UUID company = (UUID) account.get("company_id");
    int days = parameters.integer("treasury.reconciliation.days", company, 3);
    int matched = 0;
    for (Map<String, Object> st : jdbc.queryForList("SELECT * FROM treasury.statement_line WHERE bank_account_id = ? "
        + "AND status = 'UNMATCHED' ORDER BY operation_date", bankAccountId)) {
      LocalDate date = ((java.sql.Date) st.get("operation_date")).toLocalDate();
      BigDecimal amount = (BigDecimal) st.get("amount");
      List<Ledger.AccountLine> candidates = ledger.accountLines(company, (String) account.get("gl_account"),
          date.minusDays(days), date.plusDays(days)).stream()
          .filter(l -> l.signedAmount().compareTo(amount) == 0)
          .filter(l -> jdbc.queryForObject("SELECT count(*) FROM treasury.statement_line WHERE ledger_line_id = ?",
              Long.class, l.lineId()) == 0)
          .toList();
      String label = String.valueOf(st.get("label")) + " " + String.valueOf(st.get("reference"));
      List<Ledger.AccountLine> byRef = candidates.stream().filter(l -> l.reference() != null
          && label.contains(l.reference())).toList();
      List<Ledger.AccountLine> chosen = byRef.size() == 1 ? byRef : candidates;
      if (chosen.size() == 1) {
        match((UUID) st.get("id"), chosen.get(0).lineId(), byRef.size() == 1 ? "AMOUNT_DATE_REFERENCE"
            : "AMOUNT_DATE", "system");
        matched++;
      }
    }
    return matched;
  }

  private void match(UUID statementLineId, UUID ledgerLineId, String rule, String by) {
    jdbc.update("UPDATE treasury.statement_line SET status = 'MATCHED', ledger_line_id = ?, matched_by = ?, "
        + "matched_at = ?, match_rule = ? WHERE id = ?", ledgerLineId, by, Timestamp.from(Instant.now()), rule,
        statementLineId);
    audit.record("treasury", "StatementLine", statementLineId.toString(), "MATCH", null,
        Map.of("ledgerLine", ledgerLineId.toString(), "rule", rule));
  }

  /** Manual matching of an exception. */
  public void manualMatch(UUID statementLineId, UUID ledgerLineId) {
    access.require("treasury:reconciliation:create");
    match(statementLineId, ledgerLineId, "MANUAL", me());
  }

  /** Books a bank-only operation (fees, agios) from a statement line and matches it. */
  public Ledger.PostedEntry bookBankFees(UUID statementLineId, String costCenter) {
    access.require("treasury:reconciliation:create");
    Map<String, Object> st = jdbc.queryForMap("SELECT * FROM treasury.statement_line WHERE id = ?", statementLineId);
    Map<String, Object> account = bankAccount((UUID) st.get("bank_account_id"));
    BigDecimal amount = ((BigDecimal) st.get("amount")).negate();
    Ledger.PostedEntry entry = ledger.post(new Ledger.PostingRequest((UUID) account.get("company_id"), "BANK_FEES",
        ((java.sql.Date) st.get("operation_date")).toLocalDate(), (String) st.get("reference"),
        (String) st.get("label"), null, null, Map.of("amount", amount),
        Map.of("bankAccount", (String) account.get("gl_account")), costCenter == null ? Map.of() : Map.of("CC",
            costCenter), "treasury", "StatementLine", statementLineId.toString()));
    UUID bankLine = entry.lines().stream().filter(l -> l.account().equals(account.get("gl_account"))).findFirst()
        .orElseThrow().lineId();
    match(statementLineId, bankLine, "BANK_FEES", me());
    return entry;
  }

  /** Reconciliation statement (SCE-008): ledger vs bank balances and unmatched items on both sides. */
  @Transactional(readOnly = true)
  public Map<String, Object> reconciliationReport(UUID bankAccountId, LocalDate asOf) {
    access.require("treasury:reconciliation:read");
    Map<String, Object> account = bankAccount(bankAccountId);
    UUID company = (UUID) account.get("company_id");
    String gl = (String) account.get("gl_account");
    BigDecimal ledgerBalance = ledger.balance(company, gl, LocalDate.of(1900, 1, 1), asOf);
    BigDecimal bankBalance = jdbc.queryForObject("SELECT coalesce(sum(amount), 0) FROM treasury.statement_line "
        + "WHERE bank_account_id = ? AND operation_date <= ?", BigDecimal.class, bankAccountId, asOf);
    List<Map<String, Object>> unmatchedBank = jdbc.queryForList("SELECT id, operation_date, label, reference, amount "
        + "FROM treasury.statement_line WHERE bank_account_id = ? AND status = 'UNMATCHED' AND operation_date <= ? "
        + "ORDER BY operation_date", bankAccountId, asOf);
    List<UUID> matchedLines = jdbc.queryForList("SELECT ledger_line_id FROM treasury.statement_line WHERE "
        + "bank_account_id = ? AND ledger_line_id IS NOT NULL", UUID.class, bankAccountId);
    List<Ledger.AccountLine> unmatchedLedger = ledger.accountLines(company, gl, LocalDate.of(1900, 1, 1), asOf)
        .stream().filter(l -> !matchedLines.contains(l.lineId())).toList();
    Map<String, Object> report = new LinkedHashMap<>();
    report.put("ledgerBalance", ledgerBalance);
    report.put("bankBalance", bankBalance);
    report.put("unmatchedBank", unmatchedBank);
    report.put("unmatchedLedger", unmatchedLedger);
    BigDecimal explained = ledgerBalance
        .add(unmatchedBank.stream().map(m -> (BigDecimal) m.get("amount")).reduce(BigDecimal.ZERO, BigDecimal::add))
        .subtract(unmatchedLedger.stream().map(Ledger.AccountLine::signedAmount).reduce(BigDecimal.ZERO,
            BigDecimal::add));
    report.put("reconciled", explained.compareTo(bankBalance) == 0);
    return report;
  }

  /** Closing control: no unmatched statement line in the period. */
  @Override
  @Transactional(readOnly = true)
  public Result check(UUID companyId, LocalDate from, LocalDate to) {
    Long unmatched = jdbc.queryForObject("""
        SELECT count(*) FROM treasury.statement_line s JOIN treasury.bank_account b ON b.id = s.bank_account_id
        WHERE b.company_id = ? AND s.status = 'UNMATCHED' AND s.operation_date BETWEEN ? AND ?
        """, Long.class, companyId, from, to);
    return new Result("TRS_BANK_RECONCILED", unmatched == 0,
        parameters.bool("treasury.closing.reconciliation-blocking", companyId, true),
        unmatched + " opération(s) bancaire(s) non rapprochée(s)");
  }

  // ------------------------------------------------------------------ payments

  /** Payment order from the supplier open items due by the date (one line per partner). */
  public UUID proposePayments(UUID companyId, UUID bankAccountId, LocalDate dueUntil, LocalDate executionDate) {
    access.require("treasury:payment:create");
    Map<String, Map<String, Object>> byPartner = new TreeMap<>();
    // Only invoices are payable: accruals such as 408 (goods received not invoiced) are excluded.
    List<String> payable = java.util.Arrays.stream(parameters.string("treasury.payable-accounts", companyId,
        "401,404").split(",")).map(String::trim).toList();
    for (Ledger.OpenItem item : ledger.openItemsDue(companyId, "SUPPLIER", dueUntil)) {
      if (item.balance().signum() >= 0 || payable.stream().noneMatch(item.account()::startsWith)) {
        continue;
      }
      byPartner.computeIfAbsent(item.partnerId().toString(), k -> new LinkedHashMap<>(Map.of("amount",
          BigDecimal.ZERO, "items", new ArrayList<Ledger.OpenItem>())));
      Map<String, Object> agg = byPartner.get(item.partnerId().toString());
      agg.put("amount", ((BigDecimal) agg.get("amount")).add(item.balance().negate()));
      @SuppressWarnings("unchecked")
      List<Ledger.OpenItem> items = (List<Ledger.OpenItem>) agg.get("items");
      items.add(item);
    }
    if (byPartner.isEmpty()) {
      throw new BusinessException("TRS_NOTHING_TO_PAY", dueUntil);
    }
    UUID orderId = UUID.randomUUID();
    String number = numbering.next(companyId, "PAYMENT_ORDER", executionDate);
    BigDecimal total = BigDecimal.ZERO;
    List<Object[]> lines = new ArrayList<>();
    List<Object[]> paid = new ArrayList<>();
    for (Map.Entry<String, Map<String, Object>> e : byPartner.entrySet()) {
      UUID partnerId = UUID.fromString(e.getKey());
      PartnerDirectory.BankAccountView rib = verifiedRib(companyId, partnerId);
      BigDecimal amount = (BigDecimal) e.getValue().get("amount");
      total = total.add(amount);
      long ageDays = Duration.between(rib.changedAt(), Instant.now()).toDays();
      int quarantine = parameters.integer("treasury.rib.recent-change-days", companyId, 30);
      String warning = null;
      if (ageDays < quarantine) {
        // Verified by call-back, but recent: the rule decides (WARN by default, BLOCK if configured).
        warning = rules.enforce("TRS_RIB_RECENT_CHANGE", companyId, true, ageDays, quarantine).warning()
            ? "RIB modifié il y a " + ageDays + " jour(s)" : null;
      }
      @SuppressWarnings("unchecked")
      List<Ledger.OpenItem> items = (List<Ledger.OpenItem>) e.getValue().get("items");
      String refs = String.join(",", items.stream().map(Ledger.OpenItem::reference).filter(r -> r != null).toList());
      UUID lineId = UUID.randomUUID();
      lines.add(new Object[] {lineId, orderId, partnerId, partners.find(partnerId).orElseThrow()
          .legalName(), rib.rib(), rib.enteredBy(), amount, refs, items.size() == 1 ? items.get(0).lineId() : null,
          warning});
      items.forEach(i -> paid.add(new Object[] {lineId, i.lineId()}));
    }
    jdbc.update("INSERT INTO treasury.payment_order (id, company_id, number, bank_account_id, execution_date, status, "
        + "total, created_by, created_at) VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)", orderId, companyId, number,
        bankAccountId, executionDate, total, me(), Timestamp.from(Instant.now()));
    for (Object[] l : lines) {
      jdbc.update("INSERT INTO treasury.payment_order_line (id, order_id, partner_id, partner_name, rib, "
          + "rib_entered_by, amount, reference, open_item_line_id, rib_warning) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
          l);
    }
    jdbc.batchUpdate("INSERT INTO treasury.payment_order_line_item (line_id, open_item_line_id) VALUES (?, ?)", paid);
    audit.record("treasury", "PaymentOrder", number, "CREATE", null, Map.of("total", total.toPlainString(),
        "lines", lines.size()), null, companyId);
    return orderId;
  }

  /** Anti-fraud: only a RIB confirmed by call-back can be paid. */
  PartnerDirectory.BankAccountView verifiedRib(UUID companyId, UUID partnerId) {
    Optional<PartnerDirectory.BankAccountView> rib = partners.activeBankAccount(partnerId);
    if (rib.isEmpty() || !rib.get().verified()) {
      String name = partners.find(partnerId).map(PartnerDirectory.PartnerView::legalName).orElse("?");
      throw new BusinessException("TRS_RIB_NOT_VERIFIED", name);
    }
    return rib.get();
  }

  /**
   * Signature: the signatory needs a valid mandate covering the total; the two signatures come from two
   * different persons; a signatory cannot have entered one of the RIBs of the order (PCI P2P-6).
   */
  public Map<String, Object> sign(UUID orderId) {
    access.require("treasury:payment:validate");
    Map<String, Object> order = jdbc.queryForMap("SELECT * FROM treasury.payment_order WHERE id = ? FOR UPDATE",
        orderId);
    String status = (String) order.get("status");
    String me = me();
    BigDecimal total = (BigDecimal) order.get("total");
    Long mandates = jdbc.queryForObject("SELECT count(*) FROM treasury.signatory_mandate WHERE bank_account_id = ? "
        + "AND username = ? AND max_amount >= ? AND valid_from <= current_date AND (valid_to IS NULL OR "
        + "valid_to >= current_date)", Long.class, order.get("bank_account_id"), me, total);
    if (mandates == 0) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "TRS_NO_MANDATE", total.toPlainString());
    }
    for (String enteredBy : jdbc.queryForList("SELECT DISTINCT rib_entered_by FROM treasury.payment_order_line "
        + "WHERE order_id = ?", String.class, orderId)) {
      sod.assertDistinct("TRS_RIB_ENTRY_SIGNATURE", enteredBy, me);
    }
    if ("DRAFT".equals(status)) {
      jdbc.update("UPDATE treasury.payment_order SET status = 'SIGNED_1', signer1 = ?, signed1_at = ?, "
          + "version = version + 1 WHERE id = ?", me, Timestamp.from(Instant.now()), orderId);
    } else if ("SIGNED_1".equals(status)) {
      sod.assertDistinct("TRS_PAYMENT_DOUBLE_SIGNATURE", (String) order.get("signer1"), me);
      jdbc.update("UPDATE treasury.payment_order SET status = 'APPROVED', signer2 = ?, signed2_at = ?, "
          + "version = version + 1 WHERE id = ?", me, Timestamp.from(Instant.now()), orderId);
    } else {
      throw new BusinessException(HttpStatus.CONFLICT, "TRS_ORDER_STATUS_INVALID", status);
    }
    audit.record("treasury", "PaymentOrder", (String) order.get("number"), "SIGN", Map.of("status", status),
        Map.of("signer", me), null, (UUID) order.get("company_id"));
    return order(orderId);
  }

  /**
   * Execution of an approved order: transfer file (generic CSV), supplier payment entries lettered with
   * the invoices. The payroll clerk / requester cannot execute (permission and SoD on signatures).
   */
  public byte[] execute(UUID orderId) {
    access.require("treasury:payment:update");
    Map<String, Object> order = jdbc.queryForMap("SELECT * FROM treasury.payment_order WHERE id = ? FOR UPDATE",
        orderId);
    if (!"APPROVED".equals(order.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "TRS_ORDER_NOT_APPROVED", order.get("number"));
    }
    UUID company = (UUID) order.get("company_id");
    Map<String, Object> account = bankAccount((UUID) order.get("bank_account_id"));
    LocalDate date = ((java.sql.Date) order.get("execution_date")).toLocalDate();
    StringBuilder file = new StringBuilder("rib_donneur;rib_beneficiaire;beneficiaire;montant;reference\n");
    for (Map<String, Object> line : jdbc.queryForList("SELECT * FROM treasury.payment_order_line WHERE order_id = ?",
        orderId)) {
      // Re-check at execution: the RIB must still be the active verified one.
      PartnerDirectory.BankAccountView rib = verifiedRib(company, (UUID) line.get("partner_id"));
      if (!rib.rib().equals(line.get("rib"))) {
        throw new BusinessException("TRS_RIB_CHANGED_SINCE_SIGNATURE", line.get("partner_name"));
      }
      BigDecimal amount = (BigDecimal) line.get("amount");
      List<UUID> items = new ArrayList<>(jdbc.queryForList("SELECT open_item_line_id FROM "
          + "treasury.payment_order_line_item WHERE line_id = ?", UUID.class, line.get("id")));
      if (items.isEmpty() && line.get("open_item_line_id") != null) {
        items.add((UUID) line.get("open_item_line_id"));
      }
      // The entry carries the invoice reference when the line pays one invoice, else the order number (the full
      // list of invoices stays on the payment line and the lettering links every invoice to the payment).
      String reference = items.size() == 1 ? (String) line.get("reference") : (String) order.get("number");
      Ledger.PostedEntry payment = ledger.post(new Ledger.PostingRequest(company, "SUPPLIER_PAYMENT", date,
          reference, "Virement " + order.get("number"), (UUID) line.get("partner_id"), null,
          Map.of("amount", amount), Map.of("bankAccount", (String) account.get("gl_account")), Map.of(), "treasury",
          "PaymentOrderLine", line.get("id").toString()));
      if (!items.isEmpty()) {
        UUID paymentLine = payment.lines().stream().filter(l -> l.partnerId() != null).findFirst().orElseThrow()
            .lineId();
        items.add(paymentLine);
        ledger.letter(company, items);
      }
      file.append(account.get("rib")).append(';').append(line.get("rib")).append(';')
          .append(String.valueOf(line.get("partner_name")).replace(';', ' ')).append(';')
          .append(amount.toPlainString()).append(';').append(order.get("number")).append('\n');
    }
    byte[] bytes = file.toString().getBytes(StandardCharsets.UTF_8);
    jdbc.update("UPDATE treasury.payment_order SET status = 'EXECUTED', executed_by = ?, executed_at = ?, "
        + "transfer_file_sha256 = ?, version = version + 1 WHERE id = ?", me(), Timestamp.from(Instant.now()),
        sha256(bytes), orderId);
    audit.record("treasury", "PaymentOrder", (String) order.get("number"), "EXECUTE", null,
        Map.of("file", sha256(bytes)), null, company);
    return bytes;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> order(UUID orderId) {
    access.require("treasury:payment:read");
    Map<String, Object> order = new LinkedHashMap<>(
        jdbc.queryForMap("SELECT * FROM treasury.payment_order WHERE id = ?",
        orderId));
    order.put("lines", jdbc.queryForList("SELECT * FROM treasury.payment_order_line WHERE order_id = ?", orderId));
    return order;
  }

  /** Payment orders of a company, most recent first (server-side pagination). */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> orders(UUID companyId, int page, int size) {
    access.require("treasury:payment:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM treasury.payment_order WHERE company_id = ?", Long.class,
        companyId);
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT id, number, execution_date, status, total, signer1, "
        + "signer2, executed_by FROM treasury.payment_order WHERE company_id = ? ORDER BY created_at DESC "
        + "LIMIT ? OFFSET ?", companyId, s, (long) p * s);
    return new PageResponse<>(rows, p, s, total, (int) ((total + s - 1) / s));
  }

  // ------------------------------------------------------------------ cheques and forecast

  public UUID registerInstrument(UUID companyId, String kind, String direction, String number, String bank,
      UUID partnerId, BigDecimal amount, LocalDate dueDate) {
    access.require("treasury:instrument:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO treasury.negotiable_instrument (id, company_id, kind, direction, number, bank, "
        + "partner_id, "
        + "amount, due_date, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, kind,
        direction, number, bank, partnerId, amount, dueDate, me(), Timestamp.from(Instant.now()));
    audit.record("treasury", "Instrument", id.toString(), "CREATE", null, Map.of("number", number, "amount",
        amount.toPlainString()), null, companyId);
    return id;
  }

  public void changeInstrumentStatus(UUID id, String status) {
    access.require("treasury:instrument:update");
    jdbc.update("UPDATE treasury.negotiable_instrument SET status = ? WHERE id = ?", status, id);
    audit.record("treasury", "Instrument", id.toString(), status, null, null);
  }

  public UUID addForecastLine(UUID companyId, LocalDate date, BigDecimal amount, String category, String label) {
    access.require("treasury:forecast:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO treasury.forecast_line (id, company_id, forecast_date, amount, category, label, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, date, amount, category, label, me(),
        Timestamp.from(Instant.now()));
    return id;
  }

  /**
   * Cash forecast by week: expected receipts and payments (open items by due date), manual lines,
   * cheques in portfolio, compared with the actual bank movements.
   */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> forecast(UUID companyId, LocalDate from, LocalDate to) {
    access.require("treasury:forecast:read");
    TreeMap<LocalDate, BigDecimal[]> weeks = new TreeMap<>();
    for (LocalDate d = from; !d.isAfter(to); d = d.plusWeeks(1)) {
      weeks.put(d, new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
    }
    java.util.function.BiConsumer<LocalDate, BigDecimal[]> add = (date, values) -> {
      LocalDate key = weeks.floorKey(date.isBefore(from) ? from : date);
      if (key != null && !date.isAfter(to)) {
        BigDecimal[] w = weeks.get(key);
        for (int i = 0; i < 4; i++) {
          w[i] = w[i].add(values[i]);
        }
      }
    };
    for (Ledger.OpenItem i : ledger.openItemsDue(companyId, "CUSTOMER", to)) {
      add.accept(i.dueDate() == null ? i.date() : i.dueDate(), new BigDecimal[] {i.balance(), BigDecimal.ZERO,
          BigDecimal.ZERO, BigDecimal.ZERO});
    }
    for (Ledger.OpenItem i : ledger.openItemsDue(companyId, "SUPPLIER", to)) {
      add.accept(i.dueDate() == null ? i.date() : i.dueDate(), new BigDecimal[] {BigDecimal.ZERO, i.balance(),
          BigDecimal.ZERO, BigDecimal.ZERO});
    }
    jdbc.query("SELECT forecast_date, amount FROM treasury.forecast_line WHERE company_id = ? AND forecast_date "
        + "BETWEEN ? AND ?", rs -> {
          add.accept(rs.getObject(1, LocalDate.class), new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO,
              rs.getBigDecimal(2), BigDecimal.ZERO});
        }, companyId, from, to);
    for (Ledger.AccountLine l : ledger.accountLines(companyId, "5", from, to)) {
      add.accept(l.date(), new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, l.signedAmount()});
    }
    List<Map<String, Object>> out = new ArrayList<>();
    weeks.forEach((week, v) -> {
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("week", week);
      row.put("expectedReceipts", v[0]);
      row.put("expectedPayments", v[1]);
      row.put("manual", v[2]);
      row.put("forecastNet", v[0].add(v[1]).add(v[2]));
      row.put("actualNet", v[3]);
      out.add(row);
    });
    return out;
  }

  static String sha256(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
