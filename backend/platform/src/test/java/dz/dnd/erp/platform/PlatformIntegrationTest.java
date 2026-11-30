package dz.dnd.erp.platform;

import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.TestUsers;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Shared Spring context (one PostgreSQL container) for platform integration tests. */
@SpringBootTest
@Import({PostgresTestConfiguration.class, TestUsers.class, PlatformTestFixtures.class})
public abstract class PlatformIntegrationTest {

  @Autowired
  protected TestUsers users;

  @AfterEach
  void logout() {
    users.clear();
  }

  /** Unique name per test to keep tests independent in the shared database. */
  protected static String unique(String prefix) {
    return prefix + "-" + java.util.UUID.randomUUID().toString().substring(0, 8);
  }
}
