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
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class LedgerIT extends FinanceIntegrationTest {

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

  static final LocalDate D = LocalDate.of(2026, 3, 15);

  static LineCommand line(String account, String debit, String credit, Map<String, String> analytics) {
    return new LineCommand(account, null, null, new BigDecimal(debit), new BigDecimal(credit), null, analytics);
  }

  @Test
  @Requirement({"FIN-001", "EXT-0004", "EXT-0005", "EXT-0007", "EXT-0008"})
  @Requirement(value = "FIN-009", partial = true)
  void manualEntryIsBalancedNumberedAndValidatedByAnotherAccountant() {
    UUID company = newCompany();
    String clerk = unique("clerk");
    users.as(clerk, "ACCOUNTANT");
    assertThatThrownBy(() -> entries.createDraft(company, "OD", D, "R1", "Déséquilibrée",
        List.of(line("613", "1000", "0", Map.of("CC", "ADM")), line("531", "0", "900", null))))
        .hasMessage("FIN_ENTRY_UNBALANCED");
    Entry draft = entries.createDraft(company, "OD", D, "R1", "Loyer dépôt", List.of(
        line("613", "1000", "0", Map.of("CC", "ADM")), line("531", "0", "1000", null)));
    assertThat(draft.getStatus()).isEqualTo("DRAFT");
    assertThatThrownBy(() -> entries.validate(draft.getId())).hasMessage("SOD_FIN_JOURNAL_VALIDATION");
    users.as(unique("chief"), "ACCOUNTANT");
    Entry validated = entries.validate(draft.getId());
    assertThat(validated.getNumber()).isEqualTo("JE-OD-2026-000001");
    assertThatThrownBy(() -> entries.updateDraft(draft.getId(), null, null, List.of()))
        .hasMessage("FIN_ENTRY_IMMUTABLE");
  }

  @Test
  @Requirement({"FIN-002", "EXT-0028", "EXT-0029"})
  void analyticIsMandatoryOnClassSixAndDistributedByKeys() {
    UUID company = newCompany();
    users.as(unique("acc"), "ACCOUNTANT");
    assertThatThrownBy(() -> entries.createDraft(company, "OD", D, null, "Sans analytique", List.of(
        line("615", "300", "0", null), line("531", "0", "300", null)))).hasMessage("FIN_ANALYTIC_INCOMPLETE");
    setup.saveAllocationKey(company, "ENERGIE", "CC", Map.of("PROD", new BigDecimal("70"), "ADM", new BigDecimal("30")));
    Entry e = entries.createDraft(company, "OD", D, null, "Électricité", List.of(
        line("615", "1000.01", "0", Map.of("CC", "KEY:ENERGIE")), line("531", "0", "1000.01", null)));
    assertThat(e.getLines().get(0).getAnalytics()).extracting(a -> a.getAmount())
        .containsExactlyInAnyOrder(new BigDecimal("700.01"), new BigDecimal("300.00"));
    assertThatThrownBy(() -> setup.saveAllocationKey(company, "BAD", "CC",
        Map.of("PROD", new BigDecimal("60"), "ADM", new BigDecimal("30")))).hasMessage("FIN_ALLOCATION_NOT_100");
  }

  @Test
  @Requirement({"FIN-003", "FIN-004", "EXT-0016", "EXT-0017", "EXT-0019", "EXT-0022"})
  @Requirement(value = "FIN-007", partial = true)
  void postingSchemeLetteringAgedBalanceAndReversal() {
    UUID company = newCompany();
    UUID supplier = partner(company, "SUPPLIER");
    users.as(unique("acc"), "ACCOUNTANT");
    Ledger.PostedEntry invoice = ledger.post(new Ledger.PostingRequest(company, "SUPPLIER_INVOICE",
        LocalDate.of(2026, 1, 10), "FAF-001", "Facture emballages", supplier, LocalDate.of(2026, 2, 9),
        Map.of("net", new BigDecimal("100000"), "vat", new BigDecimal("19000"), "gross", new BigDecimal("119000")),
        Map.of("expenseAccount", "602"), Map.of("CC", "PROD"), "purchasing", "SupplierInvoice", "INV-1"));
    assertThat(invoice.lines()).extracting(Ledger.PostedLine::account).containsExactly("602", "4456", "401");
    assertThat(invoice.number()).startsWith("JE-ACH-2026-");
    assertThat(ledger.openItems(company, supplier, "SUPPLIER")).hasSize(1);
    assertThat(reports.agedBalance(company, "SUPPLIER", LocalDate.of(2026, 3, 31)).get(0).buckets().get("30-60"))
        .isEqualByComparingTo("-119000");

    Ledger.PostedEntry payment = ledger.post(new Ledger.PostingRequest(company, "SUPPLIER_PAYMENT",
        LocalDate.of(2026, 2, 9), "FAF-001", "Règlement", supplier, null, Map.of("amount", new BigDecimal("119000")),
        Map.of("bankAccount", "512"), Map.of(), "treasury", "Payment", "PAY-1"));
    assertThat(ledgerService.autoLetter(company, supplier, "SUPPLIER")).isEqualTo(1);
    assertThat(ledger.openItems(company, supplier, "SUPPLIER")).isEmpty();

    Ledger.PostedEntry reversal = ledger.reverse(payment.entryId(), LocalDate.of(2026, 2, 10), "Erreur de banque");
    assertThat(reversal.lines().get(0).credit()).isEqualByComparingTo("119000");
    assertThatThrownBy(() -> ledger.reverse(payment.entryId(), null, "encore"))
        .hasMessage("FIN_ENTRY_ALREADY_REVERSED");
  }

  @Test
  @Requirement({"FIN-006", "EXT-0001", "EXT-0002"})
  @Requirement(value = {"FIN-005", "EXT-0037", "EXT-0038", "EXT-0039"}, partial = true)
  void statementsBalanceAndMonthlyClosingBlocksOnDraftsThenLocksThePeriod() {
    UUID company = newCompany();
    UUID customer = partner(company, "CUSTOMER");
    users.as(unique("acc"), "ACCOUNTANT");
    ledger.post(new Ledger.PostingRequest(company, "CUSTOMER_INVOICE", LocalDate.of(2026, 4, 5), "FA-1", "Vente",
        customer, LocalDate.of(2026, 5, 5), Map.of("net", new BigDecimal("500000"), "vat", new BigDecimal("95000"),
            "stamp", BigDecimal.ZERO, "gross", new BigDecimal("595000")), Map.of("revenueAccount", "701"),
        Map.of("CC", "PROD"), "sales", "Invoice", "FA-1"));
    BigDecimal assets = reports.statement(company, "BALANCE_ASSETS", LocalDate.of(2026, 1, 1),
        LocalDate.of(2026, 4, 30)).stream().filter(ReportService.StatementLine::total).findFirst().orElseThrow().amount();
    BigDecimal liabilities = reports.statement(company, "BALANCE_LIABILITIES", LocalDate.of(2026, 1, 1),
        LocalDate.of(2026, 4, 30)).stream().filter(ReportService.StatementLine::total).findFirst().orElseThrow()
        .amount();
    assertThat(assets).isEqualByComparingTo(liabilities).isEqualByComparingTo("595000");
    assertThat(reports.statement(company, "INCOME", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)).stream()
        .filter(ReportService.StatementLine::total).findFirst().orElseThrow().amount()).isEqualByComparingTo("500000");

    entries.createDraft(company, "OD", LocalDate.of(2026, 4, 20), null, "Brouillon oublié", List.of(
        line("613", "10", "0", Map.of("CC", "ADM")), line("531", "0", "10", null)));
    Period april = setup.periods(company).stream().filter(p -> p.getNumber() == 4).findFirst().orElseThrow();
    ClosingService.ClosingReport blocked = closing.closePeriod(april.getId());
    assertThat(blocked.status()).isEqualTo("BLOCKED");
    assertThat(blocked.checks()).anyMatch(c -> c.code().equals("FIN_NO_DRAFT_ENTRIES") && !c.passed());

    Period may = setup.periods(company).stream().filter(p -> p.getNumber() == 5).findFirst().orElseThrow();
    ClosingService.ClosingReport closed = closing.closePeriod(may.getId());
    assertThat(closed.status()).isEqualTo("CLOSED");
    assertThatThrownBy(() -> ledger.post(new Ledger.PostingRequest(company, "BANK_FEES", LocalDate.of(2026, 5, 10),
        null, "Frais", null, null, Map.of("amount", BigDecimal.TEN), Map.of("bankAccount", "512"),
        Map.of("CC", "ADM"), "treasury", "Fees", "F1"))).isInstanceOf(BusinessException.class)
        .hasMessage("FIN_PERIOD_CLOSED");
  }

  @Autowired
  dz.dnd.erp.finance.internal.ledger.RecurringService recurring;

  @Test
  @Requirement({"EXT-0010", "EXT-0011", "EXT-0012", "EXT-0013", "EXT-0014", "EXT-0015"})
  void recurringEntriesAreGeneratedAsDraftsAndReversalsAreLinked() {
    UUID company = newCompany();
    users.as(unique("acc"), "ACCOUNTANT");
    recurring.create(company, "OD", "Loyer entrepôt", "MONTHLY", LocalDate.of(2026, 1, 31), LocalDate.of(2026, 12, 31),
        List.of(Map.of("account", "613", "debit", "250000", "analytics", Map.of("CC", "ADM")),
            Map.of("account", "467", "credit", "250000")));
    List<Entry> generated = recurring.generateDue(LocalDate.of(2026, 3, 31));
    assertThat(generated).hasSize(3).allSatisfy(e -> assertThat(e.getStatus()).isEqualTo("DRAFT"));
    assertThat(recurring.generateDue(LocalDate.of(2026, 3, 31))).as("idempotent").isEmpty();
    users.as(unique("chief"), "ACCOUNTANT");
    Entry validated = entries.validate(generated.get(0).getId());
    Entry reversal = entries.reverse(validated.getId(), LocalDate.of(2026, 2, 1), "Bail résilié");
    assertThat(reversal.getReversalOf()).isEqualTo(validated.getId());
    assertThat(entries.get(validated.getId()).getReversedBy()).isEqualTo(reversal.getId());
  }

  @Test
  @Requirement({"FIN-008", "EXT-0043", "EXT-0044"})
  void journalRequiringSupportingDocumentsAboveAThreshold() {
    UUID company = newCompany();
    users.as(unique("acc"), "ACCOUNTANT");
    setup.configureJournal(company, "CAI", "Caisse", "CASH", true, new BigDecimal("50000"));
    Entry small = entries.createDraft(company, "CAI", D, null, "Petite dépense", List.of(
        line("625", "2000", "0", Map.of("CC", "ADM")), line("531", "0", "2000", null)));
    Entry big = entries.createDraft(company, "CAI", D, null, "Grosse dépense", List.of(
        line("625", "60000", "0", Map.of("CC", "ADM")), line("531", "0", "60000", null)));
    users.as(unique("acc2"), "ACCOUNTANT", "ERP_ADMIN");
    entries.validate(small.getId());
    assertThatThrownBy(() -> entries.validate(big.getId())).hasMessage("FIN_SUPPORTING_DOCUMENT_REQUIRED");
  }
}
