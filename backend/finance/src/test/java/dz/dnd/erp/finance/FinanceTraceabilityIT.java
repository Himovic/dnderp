package dz.dnd.erp.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.finance.internal.ledger.ClosingService;
import dz.dnd.erp.finance.internal.ledger.Entry;
import dz.dnd.erp.finance.internal.ledger.EntryService;
import dz.dnd.erp.finance.internal.ledger.EntryService.LineCommand;
import dz.dnd.erp.finance.internal.ledger.LedgerService;
import dz.dnd.erp.finance.internal.ledger.Period;
import dz.dnd.erp.finance.internal.report.ReportService;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.platform.internal.audit.AuditVerifier;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** History and traceability of the finance objects, payment schedule control, closing check-list and audit. */
class FinanceTraceabilityIT extends FinanceIntegrationTest {

  @Autowired
  EntryService entries;
  @Autowired
  Ledger ledger;
  @Autowired
  LedgerService ledgerService;
  @Autowired
  ReportService reports;
  @Autowired
  ClosingService closing;
  @Autowired
  DocumentStore documents;
  @Autowired
  AuditVerifier verifier;
  @Autowired
  dz.dnd.erp.platform.internal.dms.DocumentService documentService;
  @Autowired
  JdbcTemplate jdbc;

  static LineCommand line(String account, String debit, String credit, Map<String, String> analytics) {
    return new LineCommand(account, null, null, new BigDecimal(debit), new BigDecimal(credit), null, analytics);
  }

  private static List<String> actions(List<AuditTrail.Change> history) {
    return history.stream().map(AuditTrail.Change::action).toList();
  }

  private Period period(UUID company, int month) {
    return setup.periods(company).stream().filter(p -> p.getNumber() == month).findFirst().orElseThrow();
  }

  private Ledger.PostedEntry supplierInvoice(UUID company, UUID supplier, LocalDate date, LocalDate due, String ref) {
    return ledger.post(new Ledger.PostingRequest(company, "SUPPLIER_INVOICE", date, ref, "Facture " + ref, supplier,
        due, Map.of("net", new BigDecimal("100000"), "vat", new BigDecimal("19000"), "gross", new BigDecimal("119000")),
        Map.of("expenseAccount", "602"), Map.of("CC", "PROD"), "purchasing", "SupplierInvoice", ref));
  }

  @Test
  @Requirement({"SCE-007", "FIN-005", "EXT-0003", "EXT-0037", "EXT-0038", "EXT-0039"})
  void closingChecksEntriesAndAnomaliesWithParameterisedRulesRightsAndAFullHistory() {
    UUID company = newCompany();
    String acc = unique("acc");
    users.as(acc, "ACCOUNTANT");
    // June: an invoice, a forgotten draft and an amount left on the suspense account
    supplierInvoice(company, partner(company, "SUPPLIER"), LocalDate.of(2026, 6, 3), LocalDate.of(2026, 7, 3),
        "FAF-J1");
    users.as(acc, "ACCOUNTANT");
    Entry draft = entries.createDraft(company, "OD", LocalDate.of(2026, 6, 20), null, "Brouillon oublié", List.of(
        line("613", "10", "0", Map.of("CC", "ADM")), line("531", "0", "10", null)));
    Entry suspense = entries.createDraft(company, "OD", LocalDate.of(2026, 6, 21), null, "Encaissement non identifié",
        List.of(line("512", "5000", "0", null), line("471", "0", "5000", null)));
    Entry other = entries.createDraft(company, "OD", LocalDate.of(2026, 6, 22), null, "Reclassement de frais",
        List.of(line("625", "700", "0", Map.of("CC", "ADM")), line("613", "0", "700", Map.of("CC", "ADM"))));
    users.as(unique("acc2"), "ACCOUNTANT");
    entries.validate(suspense.getId());
    entries.validate(other.getId());
    Period june = period(company, 6);

    // rights: read-only roles do not close
    users.as(unique("tres"), "TREASURER");
    assertThatThrownBy(() -> closing.closePeriod(june.getId())).hasMessage("ACCESS_DENIED");
    users.as(unique("aud"), "AUDITOR");
    assertThatThrownBy(() -> closing.closePeriod(june.getId())).hasMessage("ACCESS_DENIED");

    // the check-list lists the anomalies; blocking ones prevent the closing
    users.as(acc, "ACCOUNTANT");
    ClosingService.ClosingReport blocked = closing.closePeriod(june.getId());
    assertThat(blocked.status()).isEqualTo("BLOCKED");
    assertThat(blocked.checks()).filteredOn(c -> !c.passed()).extracting(c -> c.code())
        .contains("FIN_NO_DRAFT_ENTRIES", "FIN_SUSPENSE_ACCOUNT_ZERO");
    assertThat(blocked.checks()).filteredOn(c -> c.code().equals("FIN_ACCRUALS_REVIEWED")).singleElement()
        .satisfies(c -> assertThat(c.blocking()).isFalse());
    assertThat(blocked.checks()).filteredOn(c -> c.code().equals("FIN_NUMBERING_CONTINUOUS")).singleElement()
        .satisfies(c -> assertThat(c.passed()).isTrue());

    // parameterised check-list: the suspense account check made informative for this company
    jdbc.update("INSERT INTO platform.control_rule (id, code, company_id, mode, description, created_at, created_by, "
        + "updated_at, updated_by) VALUES (gen_random_uuid(), 'CLOSING_FIN_SUSPENSE_ACCOUNT_ZERO', ?, 'WARN', 'test', "
        + "now(), 'test', now(), 'test')", company);
    entries.deleteDraft(draft.getId());
    ClosingService.ClosingReport closed = closing.closePeriod(june.getId());
    assertThat(closed.status()).isEqualTo("CLOSED");
    assertThat(closed.checks()).filteredOn(c -> c.code().equals("FIN_SUSPENSE_ACCOUNT_ZERO")).singleElement()
        .satisfies(c -> {
          assertThat(c.passed()).isFalse();
          assertThat(c.blocking()).isFalse();
        });
    assertThatThrownBy(() -> entries.createDraft(company, "OD", LocalDate.of(2026, 6, 25), null, "Trop tard",
        List.of(line("613", "10", "0", Map.of("CC", "ADM")), line("531", "0", "10", null))))
        .hasMessage("FIN_PERIOD_CLOSED");

    // numbering continuity: a hole in the validated numbers blocks the next closing
    String number = jdbc.queryForObject("SELECT number FROM finance.entry WHERE id = ?", String.class,
        other.getId());
    jdbc.update("UPDATE finance.entry SET number = ? WHERE id = ?", number.replaceAll("[0-9]+$", "999999"),
        other.getId());
    ClosingService.ClosingReport hole = closing.closePeriod(period(company, 7).getId());
    assertThat(hole.status()).isEqualTo("BLOCKED");
    assertThat(hole.checks()).filteredOn(c -> !c.passed() && c.blocking()).extracting(c -> c.code())
        .containsExactly("FIN_NUMBERING_CONTINUOUS");
    jdbc.update("UPDATE finance.entry SET number = ? WHERE id = ?", number, other.getId());

    // history: every closing attempt with its checks, and the period changes (close, reopen with a reason)
    assertThat(closing.runs(company)).extracting(r -> r.get("status")).containsExactly("BLOCKED", "CLOSED",
        "BLOCKED");
    assertThatThrownBy(() -> closing.reopen(june.getId(), " ")).hasMessage("REASON_REQUIRED");
    closing.reopen(june.getId(), "Facture fournisseur de juin reçue en retard");
    List<AuditTrail.Change> history = entries.objectHistory("Period", june.getId().toString());
    assertThat(actions(history)).containsExactly("CLOSING_BLOCKED", "CLOSE", "REOPEN");
    assertThat(history.get(2).reason()).isEqualTo("Facture fournisseur de juin reçue en retard");
    assertThat(history.get(2).actor()).isEqualTo(acc);
    assertThatThrownBy(() -> entries.objectHistory("Salary", "x")).hasMessage("FIN_HISTORY_TYPE_UNKNOWN");
  }

  @Test
  @Requirement({"FIN-007", "EXT-0006", "EXT-0009", "EXT-0030"})
  void journalsAnalyticsAndEntriesKeepTheirHistoryAndNumbersAreContinuous() {
    UUID company = newCompany();
    String chief = unique("chief");
    users.as(chief, "ACCOUNTANT");
    // journal: creation then change of its supporting document rule, with before / after
    setup.configureJournal(company, "BQ2", "Banque 2", "BANK", false, null);
    setup.configureJournal(company, "BQ2", "Banque BNA", "BANK", true, new BigDecimal("100000"));
    List<AuditTrail.Change> journal = entries.objectHistory("Journal", company + "/BQ2");
    assertThat(actions(journal)).containsExactly("CREATE", "CONFIGURE");
    assertThat(journal.get(1).before()).contains("\"attachmentRequired\": false");
    assertThat(journal.get(1).after()).contains("\"attachmentRequired\": true").contains("Banque BNA");

    // analytics: axis, values and allocation keys are traced
    setup.createAxis(company, "ACT", "Activité", "6");
    setup.addAnalyticValue(company, "ACT", "DEC", "Découpe", null);
    setup.saveAllocationKey(company, "K-ACT", "ACT", Map.of("DEC", new BigDecimal("100")));
    assertThat(actions(entries.objectHistory("AnalyticAxis", company + "/ACT"))).containsExactly("CREATE");
    assertThat(actions(entries.objectHistory("AnalyticValue", company + "/ACT/DEC"))).containsExactly("CREATE");
    assertThat(entries.objectHistory("AllocationKey", company + "/K-ACT")).singleElement()
        .satisfies(c -> assertThat(c.after()).contains("DEC"));

    // entries: draft update kept with before / after, validation by another accountant with the number
    String clerk = unique("acc");
    users.as(clerk, "ACCOUNTANT");
    Entry e1 = entries.createDraft(company, "OD", LocalDate.of(2026, 3, 2), "R1", "Loyer", List.of(
        line("613", "1000", "0", Map.of("CC", "ADM", "ACT", "DEC")), line("467", "0", "1000", null)));
    entries.updateDraft(e1.getId(), "R1-bis", "Loyer de mars", List.of(
        line("613", "1200", "0", Map.of("CC", "ADM", "ACT", "DEC")), line("467", "0", "1200", null)));
    Entry e2 = entries.createDraft(company, "OD", LocalDate.of(2026, 3, 3), "R2", "Frais", List.of(
        line("625", "300", "0", Map.of("CC", "ADM", "ACT", "DEC")), line("531", "0", "300", null)));
    Entry e3 = entries.createDraft(company, "OD", LocalDate.of(2026, 3, 4), "R3", "Frais", List.of(
        line("625", "400", "0", Map.of("CC", "ADM", "ACT", "DEC")), line("531", "0", "400", null)));
    users.as(chief, "ACCOUNTANT");
    List<String> numbers = List.of(entries.validate(e1.getId()).getNumber(), entries.validate(e2.getId()).getNumber(),
        entries.validate(e3.getId()).getNumber());
    List<Long> seq = numbers.stream().map(n -> Long.parseLong(n.replaceAll("^.*?([0-9]+)$", "$1"))).toList();
    assertThat(seq.get(1)).isEqualTo(seq.get(0) + 1);
    assertThat(seq.get(2)).isEqualTo(seq.get(1) + 1);
    List<AuditTrail.Change> h = entries.history(e1.getId());
    assertThat(actions(h)).containsExactly("CREATE", "UPDATE", "VALIDATE");
    assertThat(h.get(1).before()).contains("1000.00").contains("\"R1\"");
    assertThat(h.get(1).after()).contains("1200.00").contains("R1-bis");
    assertThat(h.get(1).actor()).isEqualTo(clerk);
    assertThat(h.get(2).actor()).isEqualTo(chief);
    assertThat(h.get(2).after()).contains(numbers.get(0));
    // validated entries are immutable: corrected by reversal, both kept in the history
    users.as(clerk, "ACCOUNTANT");
    entries.reverse(e1.getId(), LocalDate.of(2026, 3, 31), "Loyer payé par le siège");
    assertThat(actions(entries.history(e1.getId()))).containsExactly("CREATE", "UPDATE", "VALIDATE", "REVERSE");
    assertThatThrownBy(() -> entries.updateDraft(e1.getId(), null, null, List.of(
        line("613", "1", "0", Map.of("CC", "ADM", "ACT", "DEC")), line("467", "0", "1", null))))
        .isInstanceOf(dz.dnd.erp.platform.api.BusinessException.class);
    // analytic balance of the axis over the period, from the lines
    assertThat(ledgerService.analyticBalance(company, "6", "ACT", "DEC", LocalDate.of(2026, 3, 1),
        LocalDate.of(2026, 3, 31))).isEqualByComparingTo("700");
  }

  @Test
  @Requirement({"EXT-0018", "EXT-0021"})
  void letteringIsTracedCancelledWithAReasonAndPastAgedBalancesAreReproducible() {
    UUID company = newCompany();
    UUID supplier = partner(company, "SUPPLIER");
    String acc = unique("acc");
    users.as(acc, "ACCOUNTANT");
    LocalDate invoiceDate = LocalDate.of(2026, 2, 1);
    Ledger.PostedEntry invoice = supplierInvoice(company, supplier, invoiceDate, LocalDate.of(2026, 3, 3), "FAF-L1");
    ledger.post(new Ledger.PostingRequest(company, "SUPPLIER_PAYMENT", LocalDate.of(2026, 3, 3), "FAF-L1",
        "Règlement", supplier, null, Map.of("amount", new BigDecimal("119000")), Map.of("bankAccount", "512"),
        Map.of(), "treasury", "Payment", "PAY-L1"));
    LocalDate yesterday = LocalDate.now().minusDays(1);
    assertThat(reports.agedBalance(company, "SUPPLIER", yesterday)).singleElement()
        .satisfies(l -> assertThat(l.total()).isZero());
    List<UUID> lines = ledger.openItems(company, supplier, "SUPPLIER").stream().map(Ledger.OpenItem::lineId).toList();
    assertThat(lines).hasSize(2);
    String code = ledger.letter(company, lines);
    assertThat(ledger.openItems(company, supplier, "SUPPLIER")).isEmpty();
    // the aged balance at an earlier date still shows the items open at that date (lettering date kept)
    BigDecimal atInvoice = reports.agedBalance(company, "SUPPLIER", LocalDate.of(2026, 2, 15)).get(0).total();
    assertThat(atInvoice).isEqualByComparingTo("-119000");
    assertThat(reports.agedBalance(company, "SUPPLIER", yesterday).get(0).total()).isZero();
    assertThat(reports.agedBalance(company, "SUPPLIER", LocalDate.now())).isEmpty();

    // a wrong lettering is cancelled with a reason, both kept in the history
    assertThatThrownBy(() -> ledgerService.unletter(company, code, "erreur")).hasMessage("REASON_REQUIRED");
    assertThat(ledgerService.unletter(company, code, "Règlement d’une autre facture du même montant")).isEqualTo(2);
    assertThat(ledger.openItems(company, supplier, "SUPPLIER")).hasSize(2);
    List<AuditTrail.Change> history = entries.objectHistory("Lettering", code);
    assertThat(actions(history)).containsExactly("LETTER", "UNLETTER");
    assertThat(history.get(0).after()).contains(lines.get(0).toString());
    assertThat(history.get(1).reason()).isEqualTo("Règlement d’une autre facture du même montant");
    assertThat(history.get(1).actor()).isEqualTo(acc);
    assertThat(invoice.number()).isNotBlank();
  }

  @Test
  @Requirement("EXT-0023")
  void paymentScheduleRefusesADueDateBeforeTheEntryOrBeyondTheParameterisedTerm() {
    UUID company = newCompany();
    UUID supplier = partner(company, "SUPPLIER");
    users.as(unique("acc"), "ACCOUNTANT");
    LocalDate d = LocalDate.of(2026, 4, 10);
    assertThatThrownBy(() -> supplierInvoice(company, supplier, d, d.minusDays(1), "FAF-E1"))
        .hasMessage("FIN_DUE_DATE_BEFORE_ENTRY");
    assertThatThrownBy(() -> supplierInvoice(company, supplier, d, d.plusDays(400), "FAF-E2"))
        .hasMessage("FIN_PAYMENT_TERM_EXCEEDED");
    assertThat(supplierInvoice(company, supplier, d, d.plusDays(60), "FAF-E3").lines()).anySatisfy(l ->
        assertThat(l.account()).isEqualTo("401"));
    assertThat(ledger.openItems(company, supplier, "SUPPLIER")).singleElement()
        .satisfies(i -> assertThat(i.dueDate()).isEqualTo(d.plusDays(60)));
    // the term is a company parameter: a stricter policy refuses 60 days
    jdbc.update("INSERT INTO platform.control_rule (id, code, company_id, mode, threshold, description, created_at, "
        + "created_by, updated_at, updated_by) VALUES (gen_random_uuid(), 'FIN_PAYMENT_TERM_EXCEEDED', ?, 'BLOCK', 30, "
        + "'test', now(), 'test', now(), 'test')", company);
    assertThatThrownBy(() -> supplierInvoice(company, supplier, d, d.plusDays(60), "FAF-E4"))
        .hasMessage("FIN_PAYMENT_TERM_EXCEEDED");
  }

  @Test
  @Requirement({"EXT-0041", "EXT-0042", "EXT-0045"})
  void auditorReadsEverythingChangesNothingAndTheTrailAndAttachmentsAreVerifiable() {
    UUID company = newCompany();
    String acc = unique("acc");
    users.as(acc, "ACCOUNTANT");
    Entry e = entries.createDraft(company, "OD", LocalDate.of(2026, 5, 5), "PJ-1", "Frais de mission", List.of(
        line("625", "8000", "0", Map.of("CC", "ADM")), line("531", "0", "8000", null)));
    // attachments of the entry are versioned with their fingerprint, each version traced
    DocumentStore.DocumentInfo v1 = documents.attach(company, "finance.Entry", e.getId().toString(), "INVOICE",
        "Justificatif", "note.pdf", "application/pdf", "v1".getBytes(StandardCharsets.UTF_8));
    DocumentStore.DocumentInfo v2 = documentService.addVersion(v1.id(), "note-v2.pdf", "application/pdf",
        "v2 corrigée".getBytes(StandardCharsets.UTF_8));
    assertThat(v2.currentVersion()).isEqualTo(2);
    assertThat(v2.sha256()).hasSize(64).isNotEqualTo(v1.sha256());
    assertThat(documents.list("finance.Entry", e.getId().toString())).singleElement()
        .satisfies(d -> assertThat(d.currentVersion()).isEqualTo(2));
    assertThat(new String(documentService.content(v1.id(), 1).bytes(), StandardCharsets.UTF_8)).isEqualTo("v1");
    assertThat(jdbc.queryForList("SELECT action FROM platform.audit_log WHERE entity_type = 'Document' AND entity_id = "
        + "? ORDER BY seq", String.class, v1.id().toString())).containsExactly("ATTACH", "NEW_VERSION");

    // the auditor reads entries, reports and histories but cannot change anything
    users.as(unique("aud"), "AUDITOR");
    assertThat(entries.get(e.getId()).getReference()).isEqualTo("PJ-1");
    assertThat(actions(entries.history(e.getId()))).containsExactly("CREATE");
    assertThat(reports.trialBalance(company, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), "")).isNotNull();
    assertThatThrownBy(() -> entries.createDraft(company, "OD", LocalDate.of(2026, 5, 6), null, "x", List.of(
        line("625", "1", "0", Map.of("CC", "ADM")), line("531", "0", "1", null)))).hasMessage("ACCESS_DENIED");
    assertThatThrownBy(() -> entries.validate(e.getId())).hasMessage("ACCESS_DENIED");
    // the trail is hash-chained and verifiable, and cannot be altered
    assertThat(verifier.verify().valid()).isTrue();
    assertThatThrownBy(() -> jdbc.update("UPDATE platform.audit_log SET actor = 'x' WHERE entity_id = ?",
        e.getId().toString())).isInstanceOf(org.springframework.dao.DataAccessException.class);
  }
}
