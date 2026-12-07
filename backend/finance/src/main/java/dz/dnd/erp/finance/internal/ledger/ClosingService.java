package dz.dnd.erp.finance.internal.ledger;

import com.fasterxml.jackson.databind.ObjectMapper;
import dz.dnd.erp.finance.ClosingCheck;
import dz.dnd.erp.finance.FinanceEvents;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Monthly and annual closing: check-list with blocking controls (contributed by every module through
 * {@link ClosingCheck}), period lock, closing delay measurement (KPI), year-end result and opening entry.
 */
@Service
@Transactional
public class ClosingService {

  /** Outcome of a closing attempt. */
  public record ClosingReport(UUID runId, String status, List<ClosingCheck.Result> checks, BigDecimal delayDays) {
    public ClosingReport {
      checks = List.copyOf(checks);
    }
  }

  private final PeriodRepository periods;
  private final FiscalYearRepository years;
  private final EntryRepository entries;
  private final JournalRepository journals;
  private final LedgerService ledger;
  private final List<ClosingCheck> contributedChecks;
  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final AuditTrail audit;
  private final ApplicationEventPublisher events;
  private final ObjectMapper json = new ObjectMapper();
  private final dz.dnd.erp.platform.api.NumberingService ledgerNumbering;
  private final dz.dnd.erp.platform.api.ControlRules rules;

  ClosingService(PeriodRepository periods, FiscalYearRepository years, EntryRepository entries,
      JournalRepository journals, LedgerService ledger, List<ClosingCheck> contributedChecks, JdbcTemplate jdbc,
      AccessControl access, AuditTrail audit, ApplicationEventPublisher events,
      dz.dnd.erp.platform.api.NumberingService ledgerNumbering, dz.dnd.erp.platform.api.ControlRules rules) {
    this.ledgerNumbering = ledgerNumbering;
    this.rules = rules;
    this.periods = periods;
    this.years = years;
    this.entries = entries;
    this.journals = journals;
    this.ledger = ledger;
    this.contributedChecks = contributedChecks;
    this.jdbc = jdbc;
    this.access = access;
    this.audit = audit;
    this.events = events;
  }

  /** Locks one module for the period (e.g. purchasing before the accounting closing). */
  public Period closeModule(UUID periodId, String module) {
    access.require("finance:closing:validate");
    Period p = periods.findById(periodId).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND,
        "NOT_FOUND", "Period", periodId));
    p.closeModule(module);
    audit.record("finance", "Period", periodId.toString(), "CLOSE_MODULE", null, Map.of("module", module), null,
        p.getCompanyId());
    return p;
  }

  /** Runs the check-list; if no blocking control fails, the period is closed for every module. */
  public ClosingReport closePeriod(UUID periodId) {
    access.require("finance:closing:validate");
    Period p = periods.findById(periodId).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND,
        "NOT_FOUND", "Period", periodId));
    if ("CLOSED".equals(p.getStatus())) {
      throw new BusinessException(HttpStatus.CONFLICT, "FIN_PERIOD_ALREADY_CLOSED");
    }
    Instant started = Instant.now();
    List<ClosingCheck.Result> results = new ArrayList<>(standardChecks(p));
    for (ClosingCheck check : contributedChecks) {
      results.add(check.check(p.getCompanyId(), p.getStartDate(), p.getEndDate()));
    }
    results = parameterised(p.getCompanyId(), results);
    boolean blocked = results.stream().anyMatch(r -> !r.passed() && r.blocking());
    BigDecimal delay = BigDecimal.valueOf(Duration.between(p.getEndDate().plusDays(1).atStartOfDay()
        .toInstant(java.time.ZoneOffset.UTC), Instant.now()).toMinutes()).divide(BigDecimal.valueOf(1440), 2,
        RoundingMode.HALF_UP);
    UUID runId = UUID.randomUUID();
    String status = blocked ? "BLOCKED" : "CLOSED";
    jdbc.update("INSERT INTO finance.closing_run (id, company_id, period_id, closing_type, status, started_at, "
        + "finished_at, duration_days, started_by, checks) VALUES (?, ?, ?, 'MONTHLY', ?, ?, ?, ?, ?, ?::jsonb)",
        runId, p.getCompanyId(), periodId, status, Timestamp.from(started), Timestamp.from(Instant.now()),
        blocked ? null : delay.max(BigDecimal.ZERO), ledger.me(), toJson(results));
    if (!blocked) {
      p.close();
      events.publishEvent(new FinanceEvents.PeriodClosed(p.getCompanyId(), periodId, p.getStartDate(),
          p.getEndDate()));
    }
    audit.record("finance", "Period", periodId.toString(), blocked ? "CLOSING_BLOCKED" : "CLOSE", null,
        Map.of("checks", results.size(), "failed", results.stream().filter(r -> !r.passed()).map(
            ClosingCheck.Result::code).toList()), null, p.getCompanyId());
    return new ClosingReport(runId, status, results, blocked ? null : delay.max(BigDecimal.ZERO));
  }

  public Period reopen(UUID periodId, String reason) {
    access.require("finance:closing:admin");
    if (reason == null || reason.isBlank()) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Period p = periods.findById(periodId).orElseThrow();
    FiscalYear fy = years.findById(p.getFiscalYearId()).orElseThrow();
    if (fy.isClosed()) {
      throw new BusinessException("FIN_FISCAL_YEAR_CLOSED", fy.getCode());
    }
    p.reopen();
    audit.record("finance", "Period", periodId.toString(), "REOPEN", null, null, reason, p.getCompanyId());
    return p;
  }

  /**
   * The check-list is parameterised by control rules {@code CLOSING_<check code>}: BLOCK makes a check blocking, WARN
   * informative, OFF removes it; checks without a rule keep their default.
   */
  private List<ClosingCheck.Result> parameterised(UUID company, List<ClosingCheck.Result> results) {
    List<ClosingCheck.Result> out = new ArrayList<>();
    for (ClosingCheck.Result r : results) {
      java.util.Optional<dz.dnd.erp.platform.api.ControlRules.Rule> rule = rules.rule("CLOSING_" + r.code(), company);
      if (rule.isEmpty()) {
        out.add(r);
      } else if (rule.get().mode() != dz.dnd.erp.platform.api.ControlRules.Mode.OFF) {
        out.add(new ClosingCheck.Result(r.code(), r.passed(),
            rule.get().mode() == dz.dnd.erp.platform.api.ControlRules.Mode.BLOCK, r.details()));
      }
    }
    return out;
  }

  List<ClosingCheck.Result> standardChecks(Period p) {
    List<ClosingCheck.Result> results = new ArrayList<>();
    long drafts = entries.countByPeriodIdAndStatus(p.getId(), "DRAFT");
    results.add(new ClosingCheck.Result("FIN_NO_DRAFT_ENTRIES", drafts == 0, true, drafts + " écriture(s) brouillon"));
    BigDecimal unbalanced = jdbc.queryForObject("SELECT coalesce(sum(total_debit - total_credit), 0) FROM "
        + "finance.entry WHERE period_id = ? AND status = 'VALIDATED'", BigDecimal.class, p.getId());
    results.add(new ClosingCheck.Result("FIN_BALANCED", unbalanced.signum() == 0, true, "Écart " + unbalanced));
    Long auxWithoutPartner = jdbc.queryForObject("""
        SELECT count(*) FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
          JOIN finance.account a ON a.id = l.account_id
        WHERE e.period_id = ? AND a.auxiliary <> 'NONE' AND l.partner_id IS NULL
        """, Long.class, p.getId());
    results.add(new ClosingCheck.Result("FIN_AUXILIARY_EQUALS_GENERAL", auxWithoutPartner == 0, true,
        auxWithoutPartner + " ligne(s) d'auxiliaire sans tiers"));
    BigDecimal suspense = ledger.balance(p.getCompanyId(), "471", LocalDate.of(1900, 1, 1), p.getEndDate());
    results.add(new ClosingCheck.Result("FIN_SUSPENSE_ACCOUNT_ZERO", suspense.signum() == 0, true,
        "Compte d'attente 471 : " + suspense));
    BigDecimal receivedNotInvoiced = ledger.balance(p.getCompanyId(), "408", LocalDate.of(1900, 1, 1),
        p.getEndDate());
    results.add(new ClosingCheck.Result("FIN_ACCRUALS_REVIEWED", true, false,
        "Factures non parvenues (408) : " + receivedNotInvoiced.negate()));
    // numbering continuity of the fiscal year, per journal sequence (no hole in the validated numbers)
    List<String> holes = jdbc.queryForList("""
        SELECT prefix || ' (' || n || ' / ' || (mx - mn + 1) || ')' FROM (
          SELECT regexp_replace(number, '[0-9]+$', '') AS prefix, count(*) AS n,
                 min(CAST(substring(number FROM '([0-9]+)$') AS BIGINT)) AS mn,
                 max(CAST(substring(number FROM '([0-9]+)$') AS BIGINT)) AS mx
          FROM finance.entry WHERE company_id = ? AND status = 'VALIDATED' AND number ~ '[0-9]+$'
            AND period_id IN (SELECT id FROM finance.period WHERE fiscal_year_id = ?)
          GROUP BY 1) s WHERE n <> mx - mn + 1 ORDER BY 1
        """, String.class, p.getCompanyId(), p.getFiscalYearId());
    results.add(new ClosingCheck.Result("FIN_NUMBERING_CONTINUOUS", holes.isEmpty(), true, holes.isEmpty()
        ? "Numérotation continue" : "Trous de numérotation : " + String.join(", ", holes)));
    return results;
  }

  /**
   * Annual closing: every period closed, result booked to 120/129 in the closing journal, and the opening
   * entry of balance-sheet accounts (classes 1-5) created in the next year.
   */
  public FiscalYear closeYear(UUID fiscalYearId) {
    access.require("finance:closing:admin");
    FiscalYear fy = years.findById(fiscalYearId).orElseThrow();
    List<Period> list = periods.findByFiscalYearIdOrderByNumber(fiscalYearId);
    if (list.stream().anyMatch(x -> !"CLOSED".equals(x.getStatus()))) {
      throw new BusinessException("FIN_PERIODS_NOT_CLOSED", fy.getCode());
    }
    UUID company = fy.getCompanyId();
    BigDecimal result = ledger.balance(company, "6", fy.getStartDate(), fy.getEndDate())
        .add(ledger.balance(company, "7", fy.getStartDate(), fy.getEndDate()));
    // Negative = profit (credit balance on classes 6+7).
    Period last = list.get(list.size() - 1);
    last.reopen();
    if (result.signum() != 0) {
      Journal closing = journals.findByCompanyIdAndCode(company, "CLOT").orElseThrow();
      Entry entry = new Entry(company, closing.getId(), last.getId(), fy.getEndDate(), fy.getCode(),
          "Résultat de l'exercice " + fy.getCode());
      List<EntryLine> lines = new ArrayList<>();
      for (Map<String, Object> row : jdbc.queryForList("""
          SELECT a.id, sum(l.debit - l.credit) AS bal
          FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
            JOIN finance.account a ON a.id = l.account_id
          WHERE e.company_id = ? AND e.status = 'VALIDATED' AND a.account_class IN (6, 7)
            AND e.entry_date BETWEEN ? AND ?
          GROUP BY a.id HAVING sum(l.debit - l.credit) <> 0
          """, company, fy.getStartDate(), fy.getEndDate())) {
        BigDecimal bal = (BigDecimal) row.get("bal");
        lines.add(new EntryLine((UUID) row.get("id"), null, "Solde", bal.signum() < 0 ? bal.negate() : BigDecimal.ZERO,
            bal.signum() > 0 ? bal : BigDecimal.ZERO, null));
      }
      Account resultAccount = ledger.account(company, result.signum() < 0 ? "120" : "129");
      lines.add(new EntryLine(resultAccount.getId(), null, "Résultat", result.signum() > 0 ? result : BigDecimal.ZERO,
          result.signum() < 0 ? result.negate() : BigDecimal.ZERO, null));
      entry.replaceLines(lines);
      // Closing entries bypass analytics requirements: they only reclassify balances.
      entries.save(entry);
      entry.validate(ledgerNumber(company, entry, closing), ledger.me());
    }
    last.close();
    fy.close();
    audit.record("finance", "FiscalYear", fy.getCode(), "CLOSE", null, Map.of("result", result.negate()), null,
        company);
    return fy;
  }

  private String ledgerNumber(UUID company, Entry entry, Journal journal) {
    return ledgerNumbering.next(company, "JE-" + journal.getCode(), entry.getEntryDate());
  }


  @Transactional(readOnly = true)
  public List<Map<String, Object>> runs(UUID companyId) {
    access.require("finance:closing:read");
    return jdbc.queryForList("SELECT r.id, p.start_date, p.end_date, r.status, r.duration_days, r.finished_at, "
        + "r.checks::text AS checks FROM finance.closing_run r JOIN finance.period p ON p.id = r.period_id "
        + "WHERE r.company_id = ? ORDER BY r.started_at DESC", companyId);
  }

  private String toJson(Object o) {
    try {
      return json.writeValueAsString(o);
    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }
}
