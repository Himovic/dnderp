package dz.dnd.erp.tax;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.finance.internal.ledger.FinanceSetupService;
import dz.dnd.erp.masterdata.internal.partner.Partner;
import dz.dnd.erp.masterdata.internal.partner.PartnerService;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.tax.internal.TaxService;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import dz.dnd.erp.testsupport.TestUsers;
import java.math.BigDecimal;
import java.time.LocalDate;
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

@SpringBootTest(classes = TaxTestApplication.class)
@Import({PostgresTestConfiguration.class, TestUsers.class})
@EntityScan("dz.dnd.erp")
@EnableJpaRepositories("dz.dnd.erp")
class TaxIT {

  static final LocalDate D = LocalDate.of(2026, 4, 15);

  @Autowired
  TestUsers users;
  @Autowired
  OrganizationService organization;
  @Autowired
  FinanceSetupService setup;
  @Autowired
  Ledger ledger;
  @Autowired
  TaxService taxes;
  @Autowired
  TaxEngine engine;
  @Autowired
  JdbcTemplate jdbc;
  @Autowired
  PartnerService partners;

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

  UUID partner(UUID company, String role) {
    users.as(unique("ku-fin"), "KEY_USER_FINANCE");
    String n = String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L));
    String digits = ("000000000000000" + n).substring(n.length());
    Partner p = partners.create(company, unique("T"), new Partner.Attributes("Tiers " + n, "SARL", Set.of(role),
        "16/00-" + digits.substring(8) + "B19", digits, null, null, null, 30, null, null, null), null, null).partner();
    users.as(unique("acc"), "ACCOUNTANT");
    return p.getId();
  }

  @Test
  @Requirement({"EXT-0025", "EXT-0027"})
  void ratesAndBracketsAreDatedParametersWithHistory() {
    assertThat(engine.vatOnNet("VAT19", new BigDecimal("1000"), D)).satisfies(v -> {
      assertThat(v.vat()).isEqualByComparingTo("190.00");
      assertThat(v.gross()).isEqualByComparingTo("1190.00");
    });
    assertThat(engine.vatOnNet("VAT9", new BigDecimal("1000"), D).vat()).isEqualByComparingTo("90.00");
    // Progressive IRG: (480000-240000)*23% + (600000-480000)*27%
    assertThat(engine.compute("IRG_SALARY", new BigDecimal("600000"), D)).isEqualByComparingTo("87600.00");
    assertThat(engine.cashStampDuty(new BigDecimal("50000"), D)).isEqualByComparingTo("750.00");
    assertThatThrownBy(() -> engine.rate("IRG_SALARY", D)).hasMessage("TAX_NOT_FLAT");

    // A new rate from a finance law: no code change, the previous rate stays for past dates.
    String code = "TX" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    users.as(unique("ku-fin"), "KEY_USER_FINANCE");
    taxes.defineTax(code, "OTHER", "Taxe test", "رسم تجريبي", "447", true, null);
    taxes.addRate(code, LocalDate.of(2025, 1, 1), new BigDecimal("2"), null, null, null, false, "LF 2025");
    taxes.addRate(code, LocalDate.of(2026, 7, 1), new BigDecimal("3"), null, null, null, false, "LF 2026 complémentaire");
    assertThat(engine.compute(code, new BigDecimal("1000"), D)).isEqualByComparingTo("20.00");
    assertThat(engine.compute(code, new BigDecimal("1000"), LocalDate.of(2026, 8, 1))).isEqualByComparingTo("30.00");
    assertThatThrownBy(() -> engine.compute(code, BigDecimal.ONE, LocalDate.of(2024, 1, 1)))
        .hasMessage("TAX_RATE_MISSING");
    taxes.defineTax(code, "OTHER", "Taxe test", "رسم تجريبي", "447", false, "Abrogée");
    assertThatThrownBy(() -> engine.compute(code, BigDecimal.ONE, D)).hasMessage("TAX_INACTIVE");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM platform.audit_log WHERE module = 'tax' AND entity_id LIKE ?",
        Long.class, code + "%")).isGreaterThanOrEqualTo(4);
    assertThatThrownBy(() -> {
      users.as(unique("acheteur"), "BUYER");
      taxes.addRate("VAT19", D, BigDecimal.TEN, null, null, null, false, null);
    }).hasMessage("ACCESS_DENIED");
  }

  @Test
  @Requirement("EXT-0026")
  void g50IsPreparedFromTheLedgerAndVatIsSettled() {
    UUID company = newCompany();
    UUID customer = partner(company, "CUSTOMER");
    UUID supplier = partner(company, "SUPPLIER");
    TaxEngine.VatSplit sale = engine.vatOnNet("VAT19", new BigDecimal("200000"), D);
    ledger.post(new Ledger.PostingRequest(company, "CUSTOMER_INVOICE", D, "FC-1", "Vente", customer, D.plusDays(30),
        Map.of("gross", sale.gross().add(new BigDecimal("100")), "net", sale.net(), "vat", sale.vat(),
            "stamp", new BigDecimal("100")), Map.of("revenueAccount", "701"), Map.of("CC", "ADM"), "sales", "Invoice",
        unique("FC")));
    TaxEngine.VatSplit purchase = engine.vatOnNet("VAT9", new BigDecimal("100000"), D);
    ledger.post(new Ledger.PostingRequest(company, "SUPPLIER_INVOICE", D, "FF-1", "Achat", supplier, D.plusDays(30),
        Map.of("gross", purchase.gross(), "net", purchase.net(), "vat", purchase.vat()),
        Map.of("expenseAccount", "601"), Map.of("CC", "ADM"), "purchasing", "Invoice", unique("FF")));

    Map<String, Object> g50 = taxes.prepareG50(company, D.withDayOfMonth(1));
    assertThat((BigDecimal) g50.get("vatCollected")).isEqualByComparingTo("38000.00");
    assertThat((BigDecimal) g50.get("vatDeductible")).isEqualByComparingTo("9000.00");
    assertThat((BigDecimal) g50.get("vatPayable")).isEqualByComparingTo("29000.00");
    assertThat((BigDecimal) g50.get("stampDuty")).isEqualByComparingTo("100.00");

    Ledger.PostedEntry settlement = taxes.settleVat(company, D.withDayOfMonth(1));
    assertThat(settlement.lines()).anySatisfy(l -> {
      assertThat(l.account()).startsWith("4455");
      assertThat(l.credit()).isEqualByComparingTo("29000.00");
    });
    assertThat(ledger.balance(company, "4457", D.withDayOfMonth(1), D.withDayOfMonth(30))).isEqualByComparingTo("0");

    // Credit month: no settlement, the credit is carried forward.
    UUID other = newCompany();
    UUID otherSupplier = partner(other, "SUPPLIER");
    ledger.post(new Ledger.PostingRequest(other, "SUPPLIER_INVOICE", D, "FF-2", "Achat", otherSupplier, D.plusDays(30),
        Map.of("gross", purchase.gross(), "net", purchase.net(), "vat", purchase.vat()),
        Map.of("expenseAccount", "601"), Map.of("CC", "ADM"), "purchasing", "Invoice", unique("FF")));
    assertThatThrownBy(() -> taxes.settleVat(other, D.withDayOfMonth(1))).hasMessage("TAX_VAT_CREDIT_NOT_SETTLED");
  }
}
