package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.finance.FinanceEvents;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUser;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * General ledger engine: entry validation (balance, open period, auxiliary partner, 100 % analytics,
 * supporting document), gapless numbering per journal, scheme-driven posting, reversal, lettering.
 */
@Service
@Transactional
public class LedgerService implements Ledger {

  private final EntryRepository entries;
  private final AccountRepository accounts;
  private final ChartRepository charts;
  private final JournalRepository journals;
  private final PeriodRepository periods;
  private final PostingSchemeRepository schemes;
  private final AnalyticAxisRepository axes;
  private final AnalyticValueRepository values;
  private final AllocationKeyRepository keys;
  private final EntryLineRepository lines;
  private final NumberingService numbering;
  private final DocumentStore documents;
  private final Parameters parameters;
  private final AuditTrail audit;
  private final CurrentUserProvider users;
  private final ApplicationEventPublisher events;
  private final JdbcTemplate jdbc;
  private final dz.dnd.erp.platform.api.ControlRules rules;

  LedgerService(EntryRepository entries, AccountRepository accounts, ChartRepository charts, JournalRepository journals,
      PeriodRepository periods, PostingSchemeRepository schemes, AnalyticAxisRepository axes,
      AnalyticValueRepository values, AllocationKeyRepository keys, EntryLineRepository lines,
      NumberingService numbering, DocumentStore documents, Parameters parameters, AuditTrail audit,
      CurrentUserProvider users, ApplicationEventPublisher events, JdbcTemplate jdbc,
      dz.dnd.erp.platform.api.ControlRules rules) {
    this.entries = entries;
    this.accounts = accounts;
    this.charts = charts;
    this.journals = journals;
    this.periods = periods;
    this.schemes = schemes;
    this.axes = axes;
    this.values = values;
    this.keys = keys;
    this.lines = lines;
    this.numbering = numbering;
    this.documents = documents;
    this.parameters = parameters;
    this.audit = audit;
    this.users = users;
    this.events = events;
    this.jdbc = jdbc;
    this.rules = rules;
  }

  String me() {
    return users.current().map(CurrentUser::username).orElse("system");
  }

  // ------------------------------------------------------------------ lookups

  Account account(UUID companyId, String number) {
    Chart chart = charts.findFirstByCompanyIdAndDefaultChartTrue(companyId)
        .orElseThrow(() -> new BusinessException("FIN_CHART_MISSING", companyId));
    return accounts.findByChartIdAndNumber(chart.getId(), number)
        .orElseThrow(() -> new BusinessException("FIN_ACCOUNT_UNKNOWN", number));
  }

  Journal journal(UUID companyId, String code) {
    return journals.findByCompanyIdAndCode(companyId, code)
        .orElseThrow(() -> new BusinessException("FIN_JOURNAL_UNKNOWN", code));
  }

  Period periodFor(UUID companyId, LocalDate date) {
    return periods.findForDate(companyId, date)
        .orElseThrow(() -> new BusinessException("FIN_NO_FISCAL_PERIOD", date));
  }

  @Override
  @Transactional(readOnly = true)
  public void requireOpenPeriod(UUID companyId, LocalDate date, String module) {
    Period p = periodFor(companyId, date);
    if (p.isClosedFor(module)) {
      throw new BusinessException("FIN_PERIOD_CLOSED", date, module);
    }
  }

  // ------------------------------------------------------------------ validation

  /** Full control of an entry before validation. Returns the entry's period. */
  void check(Entry entry, String module) {
    if (entry.getLines().size() < 2) {
      throw new BusinessException("FIN_ENTRY_TOO_FEW_LINES");
    }
    if (entry.getTotalDebit().compareTo(entry.getTotalCredit()) != 0 || entry.getTotalDebit().signum() == 0) {
      throw new BusinessException("FIN_ENTRY_UNBALANCED", entry.getTotalDebit().toPlainString(),
          entry.getTotalCredit().toPlainString());
    }
    Period period = periodFor(entry.getCompanyId(), entry.getEntryDate());
    if (!period.getId().equals(entry.getPeriodId())) {
      throw new BusinessException("FIN_PERIOD_MISMATCH");
    }
    if (period.isClosedFor(module)) {
      throw new BusinessException("FIN_PERIOD_CLOSED", entry.getEntryDate(), module);
    }
    List<AnalyticAxis> companyAxes = axes.findByCompanyIdOrderByCode(entry.getCompanyId());
    for (EntryLine line : entry.getLines()) {
      Account a = accounts.findById(line.getAccountId())
          .orElseThrow(() -> new BusinessException("FIN_ACCOUNT_UNKNOWN", line.getAccountId()));
      if (!a.getCompanyId().equals(entry.getCompanyId()) || !a.isActive() || !a.isPostable()) {
        throw new BusinessException("FIN_ACCOUNT_NOT_POSTABLE", a.getNumber());
      }
      if (!"NONE".equals(a.getAuxiliary()) && line.getPartnerId() == null) {
        throw new BusinessException("FIN_PARTNER_REQUIRED", a.getNumber());
      }
      // payment schedule (échéancier): a due date is never before the entry, and the term is bounded (rule)
      if (line.getDueDate() != null) {
        if (line.getDueDate().isBefore(entry.getEntryDate())) {
          throw new BusinessException("FIN_DUE_DATE_BEFORE_ENTRY", a.getNumber(), line.getDueDate(),
              entry.getEntryDate());
        }
        rules.enforceMax("FIN_PAYMENT_TERM_EXCEEDED", entry.getCompanyId(), BigDecimal.valueOf(
            java.time.temporal.ChronoUnit.DAYS.between(entry.getEntryDate(), line.getDueDate())), a.getNumber(),
            line.getDueDate());
      }
      for (AnalyticAxis axis : companyAxes) {
        boolean required = axis.requiredFor(a.getAccountClass()) || (a.isAnalyticRequired()
            && axis.getCode().equals(parameters.string("finance.analytic.default-axis", entry.getCompanyId(), "CC")));
        BigDecimal assigned = line.getAnalytics().stream().filter(x -> x.getAxisCode().equals(axis.getCode()))
            .map(LineAnalytic::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean present = line.getAnalytics().stream().anyMatch(x -> x.getAxisCode().equals(axis.getCode()));
        if ((required || present) && assigned.compareTo(line.amount()) != 0) {
          throw new BusinessException("FIN_ANALYTIC_INCOMPLETE", a.getNumber(), axis.getCode(),
              assigned.toPlainString(), line.amount().toPlainString());
        }
      }
    }
  }

  /** Validates (numbers) a checked entry; supporting document controls apply to manual entries. */
  void validateEntry(Entry entry, String module) {
    check(entry, module);
    Journal journal = journals.findById(entry.getJournalId()).orElseThrow();
    if (entry.getSourceType() == null && journal.isAttachmentRequired()
        && (journal.getAttachmentThreshold() == null
            || entry.getTotalDebit().compareTo(journal.getAttachmentThreshold()) >= 0)
        && !documents.hasDocument("JournalEntry", entry.getId().toString(), "SUPPORTING")) {
      throw new BusinessException("FIN_SUPPORTING_DOCUMENT_REQUIRED", journal.getCode());
    }
    String number = numbering.next(entry.getCompanyId(), "JE-" + journal.getCode(), entry.getEntryDate());
    entry.validate(number, me());
    audit.record("finance", "Entry", entry.getId().toString(), "VALIDATE", null,
        Map.of("number", number, "journal", journal.getCode(), "debit", entry.getTotalDebit().toPlainString(),
            "source", String.valueOf(entry.getSourceType()) + "/" + entry.getSourceId()), null, entry.getCompanyId());
    events.publishEvent(new FinanceEvents.EntryValidated(entry.getCompanyId(), entry.getId(), number,
        entry.getSourceType(), entry.getSourceId()));
  }

  // ------------------------------------------------------------------ analytics helpers

  /** Applies {@code axis → value} (or {@code KEY:code}) assignments to a line, distributing by keys. */
  void applyAnalytics(UUID companyId, EntryLine line, Map<String, String> analytics) {
    for (Map.Entry<String, String> a : analytics.entrySet()) {
      AnalyticAxis axis = axes.findByCompanyIdAndCode(companyId, a.getKey())
          .orElseThrow(() -> new BusinessException("FIN_ANALYTIC_AXIS_UNKNOWN", a.getKey()));
      if (a.getValue().startsWith("KEY:")) {
        AllocationKey key = keys.findByCompanyIdAndCode(companyId, a.getValue().substring(4))
            .orElseThrow(() -> new BusinessException("FIN_ALLOCATION_KEY_UNKNOWN", a.getValue()));
        distribute(line, axis.getCode(), key.getDistribution());
      } else {
        values.findByAxisIdAndCode(axis.getId(), a.getValue())
            .orElseThrow(() -> new BusinessException("FIN_ANALYTIC_VALUE_UNKNOWN", a.getKey(), a.getValue()));
        line.addAnalytic(axis.getCode(), a.getValue(), line.amount());
      }
    }
  }

  /** Distributes the line amount by percentages; the rounding remainder goes to the last value. */
  static void distribute(EntryLine line, String axis, Map<String, BigDecimal> percents) {
    BigDecimal total = line.amount();
    BigDecimal allocated = BigDecimal.ZERO;
    List<Map.Entry<String, BigDecimal>> parts = new ArrayList<>(percents.entrySet());
    for (int i = 0; i < parts.size(); i++) {
      BigDecimal amount = i == parts.size() - 1 ? total.subtract(allocated)
          : total.multiply(parts.get(i).getValue()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
      allocated = allocated.add(amount);
      line.addAnalytic(axis, parts.get(i).getKey(), amount);
    }
  }

  // ------------------------------------------------------------------ Ledger API

  @Override
  public PostedEntry post(PostingRequest req) {
    PostingScheme scheme = scheme(req.companyId(), req.eventType());
    Journal journal = journal(req.companyId(), scheme.getJournalCode());
    Period period = periodFor(req.companyId(), req.date());
    Entry entry = new Entry(req.companyId(), journal.getId(), period.getId(), req.date(), req.reference(),
        req.description() == null ? scheme.getDescription() : req.description());
    entry.source(req.sourceModule(), req.sourceType(), req.sourceId());
    List<EntryLine> built = new ArrayList<>();
    for (Map<String, Object> rule : scheme.getRules()) {
      BigDecimal amount = req.amounts().get(String.valueOf(rule.get("amount")));
      if (amount == null || amount.signum() == 0) {
        continue;
      }
      String number = rule.get("account") != null ? rule.get("account").toString()
          : req.accounts().get(String.valueOf(rule.get("accountVar")));
      if (number == null) {
        throw new BusinessException("FIN_POSTING_ACCOUNT_MISSING", req.eventType(), rule.get("accountVar"));
      }
      Account account = account(req.companyId(), number);
      boolean debit = "DEBIT".equals(rule.get("side")) ^ amount.signum() < 0;
      BigDecimal abs = amount.abs();
      EntryLine line = new EntryLine(account.getId(),
          Boolean.TRUE.equals(rule.get("partner")) ? req.partnerId() : null,
          req.description() == null ? scheme.getDescription() : req.description(),
          debit ? abs : BigDecimal.ZERO, debit ? BigDecimal.ZERO : abs,
          Boolean.TRUE.equals(rule.get("dueDate")) ? (req.dueDate() == null ? req.date() : req.dueDate()) : null);
      if (Boolean.TRUE.equals(rule.get("analytic"))) {
        applyAnalytics(req.companyId(), line, req.analytics());
      }
      built.add(line);
    }
    entry.replaceLines(built);
    entries.save(entry);
    validateEntry(entry, req.sourceModule() == null ? "finance" : req.sourceModule());
    return posted(entry);
  }

  PostingScheme scheme(UUID companyId, String eventType) {
    List<PostingScheme> candidates = schemes.findByEventType(eventType);
    return candidates.stream().filter(s -> companyId.equals(s.getCompanyId())).findFirst()
        .or(() -> candidates.stream().filter(s -> s.getCompanyId() == null).findFirst())
        .orElseThrow(() -> new BusinessException("FIN_POSTING_SCHEME_MISSING", eventType));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<PostedEntry> findBySource(String sourceType, String sourceId) {
    return entries.findFirstBySourceTypeAndSourceIdAndReversalOfIsNullOrderByCreatedAtDesc(sourceType, sourceId)
        .map(this::posted);
  }

  @Override
  public PostedEntry reverse(UUID entryId, LocalDate date, String reason) {
    Entry original = entries.findById(entryId)
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Entry", entryId));
    if (!original.isValidated()) {
      throw new BusinessException("FIN_ENTRY_NOT_VALIDATED");
    }
    if (original.getReversedBy() != null) {
      throw new BusinessException(HttpStatus.CONFLICT, "FIN_ENTRY_ALREADY_REVERSED", original.getNumber());
    }
    if (reason == null || reason.isBlank()) {
      throw new BusinessException("REASON_REQUIRED");
    }
    LocalDate when = date == null ? original.getEntryDate() : date;
    Period period = periodFor(original.getCompanyId(), when);
    Entry reversal = new Entry(original.getCompanyId(), original.getJournalId(), period.getId(), when,
        original.getNumber(), "Extourne " + original.getNumber() + " — " + reason);
    reversal.source(original.getSourceModule(), original.getSourceType(), original.getSourceId());
    reversal.markReversalOf(original.getId());
    List<EntryLine> inverted = new ArrayList<>();
    for (EntryLine l : original.getLines()) {
      EntryLine inv = new EntryLine(l.getAccountId(), l.getPartnerId(), l.getDescription(), l.getCredit(),
          l.getDebit(), l.getDueDate());
      l.getAnalytics().forEach(a -> inv.addAnalytic(a.getAxisCode(), a.getValueCode(), a.getAmount()));
      inverted.add(inv);
    }
    reversal.replaceLines(inverted);
    entries.save(reversal);
    validateEntry(reversal, original.getSourceModule() == null ? "finance" : original.getSourceModule());
    original.markReversedBy(reversal.getId());
    // An entry and its reversal cancel out: letter them together on auxiliary accounts.
    for (int i = 0; i < original.getLines().size(); i++) {
      EntryLine a = original.getLines().get(i);
      EntryLine b = reversal.getLines().get(i);
      if (a.getPartnerId() != null && a.getLetteringCode() == null) {
        String code = letteringCode(original.getCompanyId());
        a.letter(code);
        b.letter(code);
      }
    }
    audit.record("finance", "Entry", entryId.toString(), "REVERSE", null,
        Map.of("reversal", reversal.getNumber()), reason, original.getCompanyId());
    return posted(reversal);
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal balance(UUID companyId, String accountPrefix, LocalDate from, LocalDate to) {
    return jdbc.queryForObject("""
        SELECT coalesce(sum(l.debit - l.credit), 0) FROM finance.entry_line l
          JOIN finance.entry e ON e.id = l.entry_id JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND a.number LIKE ? AND e.entry_date BETWEEN ? AND ?
        """, BigDecimal.class, companyId, accountPrefix + "%", from, to);
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal analyticBalance(UUID companyId, String accountPrefix, String axis, String value, LocalDate from,
      LocalDate to) {
    return jdbc.queryForObject("""
        SELECT coalesce(sum(CASE WHEN l.debit > 0 THEN x.amount ELSE -x.amount END), 0)
        FROM finance.entry_line_analytic x JOIN finance.entry_line l ON l.id = x.line_id
          JOIN finance.entry e ON e.id = l.entry_id JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND a.number LIKE ? AND x.axis_code = ?
          AND x.value_code = ? AND e.entry_date BETWEEN ? AND ?
        """, BigDecimal.class, companyId, accountPrefix + "%", axis, value, from, to);
  }

  @Override
  @Transactional(readOnly = true)
  public List<OpenItem> openItems(UUID companyId, UUID partnerId, String auxiliary) {
    return jdbc.query("""
        SELECT l.id, e.id AS entry_id, e.number, e.entry_date, l.due_date, a.number AS account, l.partner_id,
               e.reference, l.debit, l.credit
        FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
          JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND l.partner_id = ? AND a.auxiliary = ?
          AND l.lettering_code IS NULL
        ORDER BY coalesce(l.due_date, e.entry_date), e.number
        """, (rs, i) -> new OpenItem(rs.getObject("id", UUID.class), rs.getObject("entry_id", UUID.class),
            rs.getString("number"), rs.getObject("entry_date", LocalDate.class),
            rs.getObject("due_date", LocalDate.class), rs.getString("account"),
            rs.getObject("partner_id", UUID.class), rs.getString("reference"), rs.getBigDecimal("debit"),
            rs.getBigDecimal("credit")), companyId, partnerId, auxiliary);
  }

  @Override
  public String letter(UUID companyId, List<UUID> lineIds) {
    List<EntryLine> selected = lines.findAllById(lineIds);
    if (selected.size() != lineIds.size() || selected.size() < 2) {
      throw new BusinessException("FIN_LETTERING_SELECTION_INVALID");
    }
    UUID account = selected.get(0).getAccountId();
    UUID partner = selected.get(0).getPartnerId();
    BigDecimal balance = BigDecimal.ZERO;
    for (EntryLine l : selected) {
      if (!l.getAccountId().equals(account) || !java.util.Objects.equals(l.getPartnerId(), partner)
          || l.getLetteringCode() != null || !l.getEntry().isValidated()
          || !l.getEntry().getCompanyId().equals(companyId)) {
        throw new BusinessException("FIN_LETTERING_SELECTION_INVALID");
      }
      balance = balance.add(l.getDebit()).subtract(l.getCredit());
    }
    BigDecimal tolerance = parameters.decimal("finance.lettering.tolerance", companyId, BigDecimal.ZERO);
    if (balance.abs().compareTo(tolerance) > 0) {
      throw new BusinessException("FIN_LETTERING_UNBALANCED", balance.toPlainString(), tolerance.toPlainString());
    }
    String code = letteringCode(companyId);
    selected.forEach(l -> l.letter(code));
    audit.record("finance", "Lettering", code, "LETTER", null,
        Map.of("lines", lineIds.stream().map(UUID::toString).toList(), "difference", balance.toPlainString()), null,
        companyId);
    return code;
  }

  /**
   * Cancels a lettering (wrong match): the items are open again, the reason and the lines are kept in the audit
   * trail; the aged balance at a past date is unchanged (it uses the lettering date).
   */
  public int unletter(UUID companyId, String code, String reason) {
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    List<EntryLine> lettered = lines.findByLetteringCode(code).stream()
        .filter(l -> l.getEntry().getCompanyId().equals(companyId)).toList();
    if (lettered.isEmpty()) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Lettering", code);
    }
    Map<String, Object> before = Map.of("lines", lettered.stream().map(l -> l.getId().toString()).toList());
    lettered.forEach(EntryLine::unletter);
    audit.record("finance", "Lettering", code, "UNLETTER", before, Map.of("lines", 0), reason, companyId);
    return lettered.size();
  }

  String letteringCode(UUID companyId) {
    return numbering.next(companyId, "LETTERING", LocalDate.now());
  }

  /**
   * Automatic lettering of a partner account: payments are matched with invoices of the same reference,
   * then with a single open item of exactly the same amount.
   */
  public int autoLetter(UUID companyId, UUID partnerId, String auxiliary) {
    List<OpenItem> open = new ArrayList<>(openItems(companyId, partnerId, auxiliary));
    int lettered = 0;
    Map<String, List<OpenItem>> byReference = new LinkedHashMap<>();
    for (OpenItem item : open) {
      if (item.reference() != null && !item.reference().isBlank()) {
        byReference.computeIfAbsent(item.account() + "|" + item.reference(), k -> new ArrayList<>()).add(item);
      }
    }
    List<UUID> done = new ArrayList<>();
    for (List<OpenItem> group : byReference.values()) {
      BigDecimal sum = group.stream().map(OpenItem::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
      if (group.size() > 1 && sum.signum() == 0) {
        letter(companyId, group.stream().map(OpenItem::lineId).toList());
        group.forEach(g -> done.add(g.lineId()));
        lettered++;
      }
    }
    open.removeIf(o -> done.contains(o.lineId()));
    Map<String, OpenItem> pending = new HashMap<>();
    for (OpenItem item : open) {
      String opposite = item.account() + "|" + item.balance().negate().toPlainString();
      OpenItem match = pending.remove(opposite);
      if (match != null) {
        letter(companyId, List.of(match.lineId(), item.lineId()));
        lettered++;
      } else {
        pending.putIfAbsent(item.account() + "|" + item.balance().toPlainString(), item);
      }
    }
    return lettered;
  }

  @Override
  @Transactional(readOnly = true)
  public List<AccountLine> accountLines(UUID companyId, String accountPrefix, LocalDate from, LocalDate to) {
    return jdbc.query("""
        SELECT l.id, e.id AS entry_id, e.number, e.entry_date, e.reference, coalesce(l.description, e.description) AS d,
               l.debit, l.credit
        FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
        JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND a.number LIKE ? AND e.entry_date BETWEEN ? AND ?
        ORDER BY e.entry_date, e.number
        """, (rs, i) -> new AccountLine(rs.getObject("id", UUID.class), rs.getObject("entry_id", UUID.class),
            rs.getString("number"), rs.getObject("entry_date", LocalDate.class), rs.getString("reference"),
            rs.getString("d"), rs.getBigDecimal("debit"), rs.getBigDecimal("credit")),
        companyId, accountPrefix + "%", from, to);
  }

  @Override
  @Transactional(readOnly = true)
  public List<AccountBalance> accountBalances(UUID companyId, LocalDate from, LocalDate to) {
    return jdbc.query("""
        SELECT a.number, coalesce(a.group_account, a.number) AS g, a.account_class, sum(l.debit - l.credit) AS bal
        FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
        JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND e.entry_date BETWEEN ? AND ?
        GROUP BY a.number, a.group_account, a.account_class ORDER BY a.number
        """, (rs, i) -> new AccountBalance(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getBigDecimal(4)),
        companyId, from, to);
  }

  @Override
  @Transactional(readOnly = true)
  public List<AccountBalance> intercompanyBalances(UUID companyId, java.util.Set<UUID> partnerIds, LocalDate from,
      LocalDate to) {
    if (partnerIds.isEmpty()) {
      return List.of();
    }
    return jdbc.query("""
        SELECT a.number, coalesce(a.group_account, a.number) AS g, a.account_class, sum(l.debit - l.credit) AS bal
        FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
        JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND e.entry_date BETWEEN ? AND ?
          AND EXISTS (SELECT 1 FROM finance.entry_line p WHERE p.entry_id = e.id AND p.partner_id = ANY (?))
        GROUP BY a.number, a.group_account, a.account_class ORDER BY a.number
        """, ps -> {
          ps.setObject(1, companyId);
          ps.setObject(2, from);
          ps.setObject(3, to);
          ps.setArray(4, ps.getConnection().createArrayOf("uuid", partnerIds.toArray()));
        }, (rs, i) -> new AccountBalance(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getBigDecimal(4)));
  }

  @Override
  @Transactional(readOnly = true)
  public List<OpenItem> openItemsDue(UUID companyId, String auxiliary, LocalDate dueUntil) {
    return jdbc.query("""
        SELECT l.id, e.id AS entry_id, e.number, e.entry_date, l.due_date, a.number AS account, l.partner_id,
               e.reference, l.debit, l.credit
        FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
          JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND a.auxiliary = ? AND l.lettering_code IS NULL
          AND coalesce(l.due_date, e.entry_date) <= ?
        ORDER BY l.partner_id, coalesce(l.due_date, e.entry_date)
        """, (rs, i) -> new OpenItem(rs.getObject("id", UUID.class), rs.getObject("entry_id", UUID.class),
            rs.getString("number"), rs.getObject("entry_date", LocalDate.class),
            rs.getObject("due_date", LocalDate.class), rs.getString("account"),
            rs.getObject("partner_id", UUID.class), rs.getString("reference"), rs.getBigDecimal("debit"),
            rs.getBigDecimal("credit")), companyId, auxiliary, dueUntil);
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal partnerBalance(UUID companyId, UUID partnerId, String auxiliary, LocalDate to) {
    return jdbc.queryForObject("""
        SELECT coalesce(sum(l.debit - l.credit), 0) FROM finance.entry_line l
          JOIN finance.entry e ON e.id = l.entry_id JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND l.partner_id = ? AND a.auxiliary = ? AND e.entry_date <= ?
        """, BigDecimal.class, companyId, partnerId, auxiliary, to);
  }

  @Override
  @Transactional(readOnly = true)
  public void requireAnalyticValue(UUID companyId, String axis, String value) {
    Long n = jdbc.queryForObject("SELECT count(*) FROM finance.analytic_value v JOIN finance.analytic_axis a "
        + "ON a.id = v.axis_id WHERE a.company_id = ? AND a.code = ? AND v.code = ?", Long.class, companyId, axis,
        value);
    if (n == 0) {
      throw new BusinessException("FIN_ANALYTIC_VALUE_UNKNOWN", axis, value);
    }
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal exchangeRate(String currency, LocalDate date, String rateType) {
    if ("DZD".equals(currency)) {
      return BigDecimal.ONE;
    }
    List<BigDecimal> rates = jdbc.queryForList("SELECT rate_to_dzd FROM finance.exchange_rate WHERE currency = ? "
        + "AND rate_type = ? AND rate_date <= ? ORDER BY rate_date DESC LIMIT 1", BigDecimal.class, currency,
        rateType == null ? "SPOT" : rateType, date);
    if (rates.isEmpty()) {
      throw new BusinessException("FIN_EXCHANGE_RATE_MISSING", currency, date);
    }
    return rates.get(0);
  }

  PostedEntry posted(Entry e) {
    List<PostedLine> out = new ArrayList<>();
    for (EntryLine l : e.getLines()) {
      out.add(new PostedLine(l.getId(), accounts.findById(l.getAccountId()).map(Account::getNumber).orElse("?"),
          l.getPartnerId(), l.getDebit(), l.getCredit()));
    }
    return new PostedEntry(e.getId(), e.getNumber(), e.getEntryDate(), out);
  }
}
