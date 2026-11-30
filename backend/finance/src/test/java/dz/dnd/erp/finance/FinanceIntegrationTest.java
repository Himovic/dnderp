package dz.dnd.erp.finance;

import dz.dnd.erp.finance.internal.ledger.FinanceSetupService;
import dz.dnd.erp.masterdata.internal.partner.Partner;
import dz.dnd.erp.masterdata.internal.partner.PartnerService;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.TestUsers;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootTest(classes = FinanceTestApplication.class)
@Import({PostgresTestConfiguration.class, TestUsers.class})
@EntityScan("dz.dnd.erp")
@EnableJpaRepositories("dz.dnd.erp")
public abstract class FinanceIntegrationTest {

  @Autowired
  protected TestUsers users;
  @Autowired
  protected OrganizationService organization;
  @Autowired
  protected FinanceSetupService setup;
  @Autowired
  protected PartnerService partners;

  @AfterEach
  void logout() {
    users.clear();
  }

  protected static String unique(String prefix) {
    return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
  }

  /** A company with the SCF chart, default journals and the 2026 fiscal year. */
  protected UUID newCompany() {
    users.as(unique("admin"), "ERP_ADMIN");
    UUID company = organization.createCompany(new OrganizationService.CompanyCommand(unique("CO"), "Société test",
        null, null, null, null, true)).getId();
    users.as(unique("chief-acc"), "ACCOUNTANT");
    setup.initialiseCompany(company, 2026);
    setup.addAnalyticValue(company, "CC", "PROD", "Production", null);
    setup.addAnalyticValue(company, "CC", "ADM", "Administration", null);
    users.clear();
    return company;
  }

  protected UUID partner(UUID company, String role) {
    users.as(unique("ku-fin"), "KEY_USER_FINANCE");
    String n = String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L));
    String digits = ("000000000000000" + n).substring(n.length());
    Partner p = partners.create(company, unique("T"), new Partner.Attributes("Tiers " + n, "SARL", Set.of(role),
        "16/00-" + digits.substring(8) + "B19", digits, null, null, null, 30, null, null, null), null, null).partner();
    users.clear();
    return p.getId();
  }
}
