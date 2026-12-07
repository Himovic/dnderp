package dz.dnd.erp.bi;

import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.TestUsers;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Shared Spring context (one PostgreSQL container) for the BI integration tests. */
@SpringBootTest(classes = BiTestApplication.class)
@Import({PostgresTestConfiguration.class, TestUsers.class})
abstract class BiIntegrationTest {

  @Autowired
  protected TestUsers users;

  @AfterEach
  void logout() {
    users.clear();
  }
}
