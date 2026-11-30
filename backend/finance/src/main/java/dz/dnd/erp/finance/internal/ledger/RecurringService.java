package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Generates due recurring entries as drafts (they still need validation by an accountant). */
@Service
@Transactional
public class RecurringService {

  private final RecurringEntryRepository templates;
  private final JournalRepository journals;
  private final EntryRepository entries;
  private final LedgerService ledger;
  private final AccessControl access;
  private final AuditTrail audit;

  RecurringService(RecurringEntryRepository templates, JournalRepository journals, EntryRepository entries,
      LedgerService ledger, AccessControl access, AuditTrail audit) {
    this.templates = templates;
    this.journals = journals;
    this.entries = entries;
    this.ledger = ledger;
    this.access = access;
    this.audit = audit;
  }

  /** Lines: [{account, debit, credit, analytics:{axis:value}}]. */
  public RecurringEntry create(UUID companyId, String journalCode, String label, String frequency,
      LocalDate firstDate, LocalDate endDate, List<Map<String, Object>> lines) {
    access.require("finance:journal:create");
    if (!List.of("MONTHLY", "QUARTERLY", "YEARLY").contains(frequency)) {
      throw new BusinessException("FIN_RECURRENCE_INVALID", frequency);
    }
    Journal journal = ledger.journal(companyId, journalCode);
    RecurringEntry template = templates.save(new RecurringEntry(companyId, journal.getId(), label, frequency,
        firstDate, endDate, lines));
    audit.record("finance", "RecurringEntry", template.getId(), "CREATE", null, Map.of("label", label,
        "frequency", frequency));
    return template;
  }

  @Scheduled(cron = "${erp.finance.recurring-cron:0 0 3 * * *}", zone = "Africa/Algiers")
  @SchedulerLock(name = "finance-recurring-entries", lockAtMostFor = "PT30M")
  public void scheduled() {
    generateDue(LocalDate.now());
  }

  @SuppressWarnings("unchecked")
  public List<Entry> generateDue(LocalDate today) {
    List<Entry> created = new ArrayList<>();
    for (RecurringEntry t : templates.findByActiveTrueAndNextDateLessThanEqual(today)) {
      while (t.isActive() && !t.getNextDate().isAfter(today)) {
        Period period = ledger.periodFor(t.getCompanyId(), t.getNextDate());
        Entry entry = new Entry(t.getCompanyId(), t.getJournalId(), period.getId(), t.getNextDate(), null,
            t.getLabel());
        entry.source("finance", "RecurringEntry", t.getId().toString());
        List<EntryLine> lines = new ArrayList<>();
        for (Map<String, Object> l : t.getLines()) {
          Account account = ledger.account(t.getCompanyId(), String.valueOf(l.get("account")));
          EntryLine line = new EntryLine(account.getId(), null, t.getLabel(), amount(l.get("debit")),
              amount(l.get("credit")), null);
          if (l.get("analytics") instanceof Map<?, ?> a) {
            ledger.applyAnalytics(t.getCompanyId(), line, (Map<String, String>) a);
          }
          lines.add(line);
        }
        entry.replaceLines(lines);
        entries.save(entry);
        created.add(entry);
        t.advance();
      }
    }
    return created;
  }

  private static BigDecimal amount(Object o) {
    return o == null ? BigDecimal.ZERO : new BigDecimal(o.toString());
  }
}
