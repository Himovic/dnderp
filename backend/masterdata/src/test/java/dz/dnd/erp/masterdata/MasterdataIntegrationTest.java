package dz.dnd.erp.masterdata;

import dz.dnd.erp.platform.internal.organization.Company;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.TestUsers;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootTest(classes = MasterdataTestApplication.class)
@Import({PostgresTestConfiguration.class, TestUsers.class})
@EntityScan("dz.dnd.erp")
@EnableJpaRepositories("dz.dnd.erp")
public abstract class MasterdataIntegrationTest {

  @Autowired
  protected TestUsers users;
  @Autowired
  protected OrganizationService organization;

  @AfterEach
  void logout() {
    users.clear();
  }

  protected static String unique(String prefix) {
    return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
  }

  /** A fresh company (multi-company isolation between tests). */
  protected UUID newCompany() {
    users.as(unique("admin"), "ERP_ADMIN");
    Company c = organization.createCompany(new OrganizationService.CompanyCommand(unique("CO"), "Société test",
        null, null, null, null, true));
    users.clear();
    return c.getId();
  }
}
