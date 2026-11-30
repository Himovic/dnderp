package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manual journal entries (draft → validated by another accountant) and recurring entries. */
@Service
@Transactional
public class EntryService {

  /** Line of a manual entry. */
  public record LineCommand(String account, UUID partnerId, String description, BigDecimal debit, BigDecimal credit,
      LocalDate dueDate, Map<String, String> analytics) {
  }

  private final EntryRepository entries;
  private final LedgerService ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final AuditTrail audit;

  EntryService(EntryRepository entries, LedgerService ledger, AccessControl access, SegregationOfDuties sod,
      AuditTrail audit) {
    this.entries = entries;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.audit = audit;
  }

  public Entry createDraft(UUID companyId, String journalCode, LocalDate date, String reference, String description,
      List<LineCommand> lines) {
    access.require("finance:journal:create");
    Journal journal = ledger.journal(companyId, journalCode);
    Period period = ledger.periodFor(companyId, date);
    Entry entry = new Entry(companyId, journal.getId(), period.getId(), date, reference, description);
    entry.replaceLines(build(companyId, lines));
    ledger.check(entry, "finance");
    entries.save(entry);
    audit.record("finance", "Entry", entry.getId().toString(), "CREATE", null,
        Map.of("journal", journalCode, "debit", entry.getTotalDebit().toPlainString()), null, companyId);
    return entry;
  }

  public Entry updateDraft(UUID id, String reference, String description, List<LineCommand> lines) {
    access.require("finance:journal:update");
    Entry entry = get(id);
    entry.requireDraft();
    entry.replaceLines(build(entry.getCompanyId(), lines));
    ledger.check(entry, "finance");
    return entry;
  }

  /** Validation by a user other than the one who entered the entry (FIN_JOURNAL_VALIDATION). */
  public Entry validate(UUID id) {
    access.require("finance:journal:validate");
    Entry entry = get(id);
    sod.assertDistinct("FIN_JOURNAL_VALIDATION", entry.getCreatedBy(), ledger.me());
    ledger.validateEntry(entry, "finance");
    return entry;
  }

  public void deleteDraft(UUID id) {
    access.require("finance:journal:update");
    Entry entry = get(id);
    entry.requireDraft();
    audit.record("finance", "Entry", id.toString(), "DELETE_DRAFT", null, null, null, entry.getCompanyId());
    entries.delete(entry);
  }

  public Entry reverse(UUID id, LocalDate date, String reason) {
    access.require("finance:journal:create");
    return get(ledger.reverse(id, date, reason).entryId());
  }

  private List<EntryLine> build(UUID companyId, List<LineCommand> lines) {
    List<EntryLine> built = new ArrayList<>();
    for (LineCommand c : lines) {
      Account account = ledger.account(companyId, c.account());
      EntryLine line = new EntryLine(account.getId(), c.partnerId(), c.description(), c.debit(), c.credit(),
          c.dueDate());
      if (line.getDebit().signum() != 0 && line.getCredit().signum() != 0) {
        throw new BusinessException("FIN_LINE_DEBIT_AND_CREDIT");
      }
      if (c.analytics() != null) {
        ledger.applyAnalytics(companyId, line, c.analytics());
      }
      built.add(line);
    }
    return built;
  }

  @Transactional(readOnly = true)
  public Entry get(UUID id) {
    access.require("finance:journal:read");
    return entries.findById(id)
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Entry", id));
  }

  @Transactional(readOnly = true)
  public Page<Entry> list(UUID companyId, LocalDate from, LocalDate to, Pageable pageable) {
    access.require("finance:journal:read");
    return entries.findByCompanyIdAndEntryDateBetweenOrderByEntryDateDescNumberDesc(companyId, from, to, pageable);
  }
}
