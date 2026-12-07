package dz.dnd.erp.treasury;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.finance.ClosingCheck;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.finance.internal.ledger.FinanceSetupService;
import dz.dnd.erp.masterdata.internal.partner.BankAccount;
import dz.dnd.erp.masterdata.internal.partner.LegalIds;
import dz.dnd.erp.masterdata.internal.partner.Partner;
import dz.dnd.erp.masterdata.internal.partner.PartnerService;
import dz.dnd.erp.platform.internal.config.ConfigurationService;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import dz.dnd.erp.testsupport.TestUsers;
import dz.dnd.erp.treasury.internal.TreasuryService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(classes = TreasuryTestApplication.class)
@Import({PostgresTestConfiguration.class, TestUsers.class})
@EntityScan("dz.dnd.erp")
@EnableJpaRepositories("dz.dnd.erp")
class TreasuryIT {

  static final LocalDate D = LocalDate.of(2026, 3, 10);

  @Autowired
  TestUsers users;
  @Autowired
  OrganizationService organization;
  @Autowired
  FinanceSetupService setup;
  @Autowired
  PartnerService partners;
  @Autowired
  Ledger ledger;
  @Autowired
  TreasuryService treasury;
  @Autowired
  ConfigurationService configuration;
  @Autowired
  JdbcTemplate jdbc;

  @AfterEach
  void logout() {
    users.clear();
  }

  static String unique(String prefix) {
    return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
  }

  UUID newCompany() {
    users.as(unique("admin"), "ERP_ADMIN");
    UUID company = organization.createCompany(new OrganizationService.CompanyCommand(unique("CO"), "Société test",
        null, null, null, null, true)).getId();
    users.as(unique("chief-acc"), "ACCOUNTANT");
    setup.initialiseCompany(company, 2026);
    setup.addAnalyticValue(company, "CC", "ADM", "Administration", null);
    users.clear();
    return company;
  }

  record Supplier(UUID id, String rib, String ribClerk) {
  }

  /** Supplier with a RIB entered by an accountant and, when {@code callback}, confirmed by a key user. */
  Supplier supplier(UUID company, boolean callback) {
    users.as(unique("ku-fin"), "KEY_USER_FINANCE");
    String n = String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L));
    String digits = ("000000000000000" + n).substring(n.length());
    Partner p = partners.create(company, unique("F"), new Partner.Attributes("Fournisseur " + n, "SARL",
        Set.of("SUPPLIER"), "16/00-" + digits.substring(8) + "B19", digits, null, null, null, 30, null, null, null),
        null, null).partner();
    String body = "0020012300" + digits.substring(7);
    String rib = body + LegalIds.ribKey(body);
    String clerk = unique("comptable");
    users.as(clerk, "ACCOUNTANT");
    BankAccount account = partners.addBankAccount(p.getId(), "BNA", rib, null, null, "DZD");
    if (callback) {
      users.as(unique("ku-callback"), "KEY_USER_FINANCE");
      partners.recordCallback(account.getId(), true, "Contre-appel au numéro du dossier fournisseur, confirmé");
    }
    users.clear();
    return new Supplier(p.getId(), rib, clerk);
  }

  Ledger.PostedEntry invoice(UUID company, UUID supplier, String ref, String net) {
    BigDecimal n = new BigDecimal(net);
    BigDecimal vat = n.multiply(new BigDecimal("0.19")).setScale(2);
    return ledger.post(new Ledger.PostingRequest(company, "SUPPLIER_INVOICE", D, ref, "Facture " + ref, supplier,
        D.plusDays(30), Map.of("net", n, "vat", vat, "gross", n.add(vat)), Map.of("expenseAccount", "602"),
        Map.of("CC", "ADM"), "purchasing", "SupplierInvoice", unique(ref)));
  }

  @Test
  @Requirement({"TRS-013", "TRS-014", "TRS-015", "TRS-017", "TRS-018", "TRS-019", "SCE-008"})
  @Requirement(value = "D07", partial = true)
  void supplierPaymentIsDoubleSignedExecutedLetteredAndReconciled() {
    UUID company = newCompany();
    Supplier s = supplier(company, true);
    users.as(unique("acc"), "ACCOUNTANT");
    Ledger.PostedEntry inv = invoice(company, s.id(), "FA-100", "100000.00");

    String treasurer = unique("tresorier");
    users.as(treasurer, "TREASURER");
    UUID bank = treasury.createBankAccount(company, "BNA-01", "BNA Agence Corso", "00200123000099999999", "DZD", "512");

    String dg = unique("dg");
    String daf = unique("daf");
    users.ensure(dg, "EXECUTIVE");
    users.ensure(daf, "KEY_USER_FINANCE");
    String grantor = unique("ku-grant");
    users.as(grantor, "KEY_USER_FINANCE");
    assertThatThrownBy(() -> treasury.grantMandate(bank, grantor, new BigDecimal("1000000"), null, null))
        .hasMessage("SOD_TRS_MANDATE_SELF_GRANT");
    treasury.grantMandate(bank, dg, new BigDecimal("10000000"), null, null);
    treasury.grantMandate(bank, daf, new BigDecimal("500000"), null, null);
    String smallSigner = unique("small");
    users.ensure(smallSigner, "KEY_USER_FINANCE");
    treasury.grantMandate(bank, smallSigner, new BigDecimal("1000"), null, null);

    users.as(treasurer);
    UUID orderId = treasury.proposePayments(company, bank, D.plusDays(40), D.plusDays(31));
    Map<String, Object> order = treasury.order(orderId);
    assertThat(order.get("status")).isEqualTo("DRAFT");
    assertThat((BigDecimal) order.get("total")).isEqualByComparingTo("119000.00");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> lines = (List<Map<String, Object>>) order.get("lines");
    assertThat(lines).singleElement().satisfies(l -> {
      assertThat(l.get("rib")).isEqualTo(s.rib());
      assertThat(l.get("rib_warning")).as("recent RIB change flagged (WARN)").isNotNull();
    });

    // The treasurer prepares but cannot sign; a signatory without a sufficient mandate cannot sign.
    assertThatThrownBy(() -> treasury.sign(orderId)).hasMessage("ACCESS_DENIED");
    users.as(smallSigner);
    assertThatThrownBy(() -> treasury.sign(orderId)).hasMessage("TRS_NO_MANDATE");
    users.as(dg);
    assertThat(treasury.sign(orderId).get("status")).isEqualTo("SIGNED_1");
    assertThatThrownBy(() -> treasury.sign(orderId)).hasMessage("SOD_TRS_PAYMENT_DOUBLE_SIGNATURE");
    users.as(treasurer);
    assertThatThrownBy(() -> treasury.execute(orderId)).hasMessage("TRS_ORDER_NOT_APPROVED");
    users.as(daf);
    assertThat(treasury.sign(orderId).get("status")).isEqualTo("APPROVED");

    users.as(treasurer);
    String file = new String(treasury.execute(orderId), StandardCharsets.UTF_8);
    assertThat(file).contains(s.rib()).contains("119000.00");
    assertThat(ledger.openItems(company, s.id(), "SUPPLIER")).as("invoice lettered with the payment").isEmpty();
    assertThat(ledger.findBySource("PaymentOrderLine", lines.get(0).get("id").toString())).isPresent();

    // Statement: the transfer (reference in the label) and bank fees not yet booked.
    String number = (String) order.get("number");
    String csv = "Date;Libellé;Référence;Montant\n"
        + D.plusDays(32).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        + ";VIR EMIS " + number + ";FA-100;-119 000,00\n"
        + D.plusDays(33).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        + ";COMMISSION TENUE DE COMPTE;FR-03;-1 500,00\n";
    Map<String, Object> imported = treasury.importStatement(bank, "GENERIC_SIGNED", "releve-avril.csv",
        csv.getBytes(StandardCharsets.UTF_8));
    assertThat(imported).containsEntry("lines", 2).containsEntry("matched", 1);
    assertThatThrownBy(() -> treasury.importStatement(bank, "GENERIC_SIGNED", "copie.csv",
        csv.getBytes(StandardCharsets.UTF_8))).hasMessage("TRS_STATEMENT_ALREADY_IMPORTED");

    LocalDate monthStart = D.plusDays(32).withDayOfMonth(1);
    LocalDate monthEnd = monthStart.plusMonths(1).minusDays(1);
    ClosingCheck.Result before = treasury.check(company, monthStart, monthEnd);
    assertThat(before.passed()).isFalse();
    assertThat(before.blocking()).isTrue();

    // Exception handling: the fee line is booked (analytic required on class 6) and matched.
    UUID feeLine = jdbc.queryForObject("SELECT id FROM treasury.statement_line WHERE bank_account_id = ? "
        + "AND status = 'UNMATCHED'", UUID.class, bank);
    treasury.bookBankFees(feeLine, "ADM");
    assertThat(treasury.check(company, monthStart, monthEnd).passed()).isTrue();
    Map<String, Object> report = treasury.reconciliationReport(bank, monthEnd);
    assertThat(report.get("reconciled")).isEqualTo(true);
    assertThat((BigDecimal) report.get("bankBalance")).isEqualByComparingTo("-120500.00");

    // Traceability of bank validations (TRS-019).
    List<String> actions = jdbc.queryForList("SELECT action FROM platform.audit_log WHERE module = 'treasury' "
        + "AND entity_id = ? ORDER BY seq", String.class, number);
    assertThat(actions).containsSubsequence("CREATE", "SIGN", "SIGN", "EXECUTE");
    assertThat(inv.lines()).isNotEmpty();
  }

  @Test
  @Requirement(value = "TRS-013", partial = true)
  void oneLinePaysAnyNumberOfInvoicesOfTheSupplier() {
    UUID company = newCompany();
    Supplier s = supplier(company, true);
    users.as(unique("acc"), "ACCOUNTANT");
    for (int i = 0; i < 30; i++) {
      invoice(company, s.id(), "FA-LONG-REF-" + i, "1000.00");
    }
    users.as(unique("tresorier"), "TREASURER");
    UUID bank = treasury.createBankAccount(company, "BNA-02", "BNA Agence Corso", "00200123000099999998", "DZD", "512");
    UUID orderId = treasury.proposePayments(company, bank, D.plusDays(40), D.plusDays(31));
    Map<String, Object> order = treasury.order(orderId);
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> lines = (List<Map<String, Object>>) order.get("lines");
    assertThat(lines).singleElement().satisfies(l -> assertThat((String) l.get("reference"))
        .contains("FA-LONG-REF-0").contains("FA-LONG-REF-29"));
    assertThat((BigDecimal) order.get("total")).isEqualByComparingTo("35700.00");

    // double signature, then execution: one payment entry (order number as reference) letters the 30 invoices
    String dg = unique("dg");
    String daf = unique("daf");
    users.ensure(dg, "EXECUTIVE");
    users.ensure(daf, "KEY_USER_FINANCE");
    users.as(unique("ku-grant"), "KEY_USER_FINANCE");
    treasury.grantMandate(bank, dg, new BigDecimal("10000000"), null, null);
    treasury.grantMandate(bank, daf, new BigDecimal("10000000"), null, null);
    users.as(dg);
    treasury.sign(orderId);
    users.as(daf);
    treasury.sign(orderId);
    users.as(unique("tresorier"), "TREASURER");
    treasury.execute(orderId);
    assertThat(ledger.openItems(company, s.id(), "SUPPLIER")).as("every invoice lettered").isEmpty();
    assertThat(ledger.findBySource("PaymentOrderLine", lines.get(0).get("id").toString())).isPresent();
  }

  @Test
  @Requirement({"TRS-013", "TRS-017"})
  void unverifiedOrRecentlyChangedRibIsRefused() {
    UUID company = newCompany();
    Supplier unverified = supplier(company, false);
    users.as(unique("acc"), "ACCOUNTANT");
    invoice(company, unverified.id(), "FA-200", "5000.00");
    String treasurer = unique("tresorier");
    users.as(treasurer, "TREASURER");
    UUID bank = treasury.createBankAccount(company, "CPA-01", "CPA", "00400123000099999999", "DZD", "512");
    assertThatThrownBy(() -> treasury.proposePayments(company, bank, D.plusDays(60), D.plusDays(31)))
        .hasMessage("TRS_RIB_NOT_VERIFIED");

    UUID company2 = newCompany();
    Supplier recent = supplier(company2, true);
    users.as(unique("acc"), "ACCOUNTANT");
    invoice(company2, recent.id(), "FA-300", "5000.00");
    users.as(unique("admin"), "ERP_ADMIN");
    configuration.overrideForCompany("TRS_RIB_RECENT_CHANGE", company2, "BLOCK", null,
        "Politique anti-fraude renforcée");
    users.as(treasurer);
    UUID bank2 = treasury.createBankAccount(company2, "CPA-01", "CPA", "00400123000099999999", "DZD", "512");
    assertThatThrownBy(() -> treasury.proposePayments(company2, bank2, D.plusDays(60), D.plusDays(31)))
        .hasMessage("TRS_RIB_RECENT_CHANGE");
  }

  @Test
  @Requirement("TRS-016")
  void forecastCombinesDueDatesManualLinesAndActuals() {
    UUID company = newCompany();
    Supplier s = supplier(company, true);
    users.as(unique("acc"), "ACCOUNTANT");
    invoice(company, s.id(), "FA-400", "10000.00");
    users.as(unique("tresorier"), "TREASURER");
    treasury.addForecastLine(company, D.plusDays(35), new BigDecimal("-250000"), "PAYROLL", "Salaires avril");
    List<Map<String, Object>> weeks = treasury.forecast(company, D.plusDays(28), D.plusDays(42));
    BigDecimal payments = weeks.stream().map(w -> (BigDecimal) w.get("expectedPayments"))
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal manual = weeks.stream().map(w -> (BigDecimal) w.get("manual")).reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(payments).isEqualByComparingTo("-11900.00");
    assertThat(manual).isEqualByComparingTo("-250000");
  }
}
