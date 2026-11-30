package dz.dnd.erp.consolidation;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.consolidation.internal.ConsolidationService;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.finance.internal.ledger.FinanceSetupService;
import dz.dnd.erp.masterdata.internal.partner.Partner;
import dz.dnd.erp.masterdata.internal.partner.PartnerService;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import dz.dnd.erp.testsupport.TestUsers;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootTest(classes = ConsolidationTestApplication.class)
@Import({PostgresTestConfiguration.class, TestUsers.class})
@EntityScan("dz.dnd.erp")
@EnableJpaRepositories("dz.dnd.erp")
class ConsolidationIT {

  static final LocalDate FROM = LocalDate.of(2026, 1, 1);
  static final LocalDate TO = LocalDate.of(2026, 12, 31);
  static final LocalDate D = LocalDate.of(2026, 6, 10);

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
  ConsolidationService consolidation;

  @BeforeEach
  void rates() {
    users.as(unique("ku-fin"), "KEY_USER_FINANCE");
    setup.setExchangeRate("EUR", TO, "CLOSING", new BigDecimal("150"));
    setup.setExchangeRate("EUR", TO, "AVERAGE", new BigDecimal("145"));
    users.clear();
  }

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
    setup.addAnalyticValue(company, "CC", "COM", "Commercial", null);
    users.clear();
    return company;
  }

  UUID partner(UUID company, String role) {
    users.as(unique("ku-fin"), "KEY_USER_FINANCE");
    String n = String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L));
    String digits = ("000000000000000" + n).substring(n.length());
    Partner p = partners.create(company, unique("T"), new Partner.Attributes("Filiale " + n, "SARL", Set.of(role),
        "16/00-" + digits.substring(8) + "B19", digits, null, null, null, 30, null, null, null), null, null).partner();
    users.clear();
    return p.getId();
  }

  record Group(UUID perimeter, UUID parent, UUID sub, UUID subAsCustomer, UUID parentAsSupplier) {
  }

  /** Parent (100 %) sells 100 000 DZD HT to a 60 % subsidiary; the subsidiary books {@code subNet}. */
  Group group(String subNet) {
    UUID parent = newCompany();
    UUID sub = newCompany();
    UUID subAsCustomer = partner(parent, "CUSTOMER");
    UUID parentAsSupplier = partner(sub, "SUPPLIER");
    users.as(unique("acc"), "ACCOUNTANT");
    ledger.post(new Ledger.PostingRequest(parent, "CUSTOMER_INVOICE", D, "FC-IC-1", "Vente intra-groupe",
        subAsCustomer, D.plusDays(30), Map.of("net", new BigDecimal("100000"), "vat", new BigDecimal("19000"),
            "gross", new BigDecimal("119000")), Map.of("revenueAccount", "701"), Map.of("CC", "COM"), "sales",
        "Invoice", unique("FC")));
    BigDecimal net = new BigDecimal(subNet);
    BigDecimal vat = net.multiply(new BigDecimal("0.19"));
    ledger.post(new Ledger.PostingRequest(sub, "SUPPLIER_INVOICE", D, "FC-IC-1", "Achat intra-groupe",
        parentAsSupplier, D.plusDays(30), Map.of("net", net, "vat", vat, "gross", net.add(vat)),
        Map.of("expenseAccount", "601"), Map.of("CC", "COM"), "purchasing", "Invoice", unique("FF")));

    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    UUID perimeter = consolidation.createPerimeter(unique("GRP"), "Groupe test", "EUR");
    consolidation.saveMember(perimeter, parent, "FULL", new BigDecimal("100"), "DZD");
    consolidation.saveMember(perimeter, sub, "FULL", new BigDecimal("60"), "DZD");
    consolidation.mapIntercompanyPartner(perimeter, parent, subAsCustomer, sub);
    consolidation.mapIntercompanyPartner(perimeter, sub, parentAsSupplier, parent);
    for (String prefix : new String[] {"411", "401", "70", "60"}) {
      consolidation.addEliminationRule(perimeter, prefix, "Réciproques " + prefix);
    }
    return new Group(perimeter, parent, sub, subAsCustomer, parentAsSupplier);
  }

  @SuppressWarnings("unchecked")
  static BigDecimal total(Map<String, Object> run, String account) {
    Map<String, Map<String, BigDecimal>> accounts = (Map<String, Map<String, BigDecimal>>) run.get("accounts");
    return accounts.getOrDefault(account, Map.of("TOTAL", BigDecimal.ZERO)).get("TOTAL");
  }

  @Test
  @Requirement(value = "FIN-006", partial = true)
  void intercompanyIsEliminatedAndBalancesAreConvertedToEuro() {
    Group g = group("100000");
    Map<String, Object> run = consolidation.run(g.perimeter(), FROM, TO);
    assertThat(run.get("balanced")).isEqualTo(true);
    assertThat(run.get("icWarning")).isEqualTo(false);
    assertThat((BigDecimal) run.get("ic_mismatch")).isEqualByComparingTo("0");
    for (String account : new String[] {"411", "401", "701", "601"}) {
      assertThat(total(run, account)).as(account).isEqualByComparingTo("0");
    }
    // VAT is not eliminated: converted at the closing rate (19 000 / 150).
    assertThat(total(run, "4457")).isEqualByComparingTo("-126.67");
    assertThat(total(run, "4456")).isEqualByComparingTo("126.67");
    // 40 % minority share of the subsidiary's result (expense 100 000 / 145 = 689.66).
    assertThat(total(run, "MINORITY")).isEqualByComparingTo("275.86");
    String csv = new String(consolidation.export((UUID) run.get("id")), StandardCharsets.UTF_8);
    assertThat(csv).startsWith("compte_groupe;").contains("\n4457;");
    assertThat(consolidation.runs(g.perimeter())).hasSize(1);
  }

  @Test
  @Requirement(value = "FIN-006", partial = true)
  void reciprocalMismatchIsReported() {
    Group g = group("99000");
    Map<String, Object> run = consolidation.run(g.perimeter(), FROM, TO);
    assertThat(run.get("icWarning")).isEqualTo(true);
    assertThat(((BigDecimal) run.get("ic_mismatch")).abs()).isGreaterThan(BigDecimal.ONE);
    assertThat(run.get("balanced")).isEqualTo(true);
  }
}
