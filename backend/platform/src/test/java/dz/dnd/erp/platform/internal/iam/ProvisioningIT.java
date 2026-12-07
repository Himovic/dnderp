package dz.dnd.erp.platform.internal.iam;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.platform.api.CurrentUser;
import dz.dnd.erp.testsupport.Requirement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class ProvisioningIT extends PlatformIntegrationTest {

  @Autowired
  UserService users;
  @Autowired
  JdbcTemplate jdbc;

  @Test
  @Requirement(value = "EXT-0400", partial = true)
  void parallelRequestsOfAReturningUserNeverConflictOnTheLastLogin() throws Exception {
    String username = "parallel-" + UUID.randomUUID().toString().substring(0, 8);
    CurrentUser user = new CurrentUser("sub-" + username, username, username, null, Set.of("AUDITOR"), "fr");
    users.provision(user);
    Instant old = Instant.now().minus(Duration.ofHours(2));
    jdbc.update("UPDATE platform.user_account SET last_login_at = ? WHERE username = ?", Timestamp.from(old), username);
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Future<?>> calls = new ArrayList<>();
      for (int i = 0; i < 16; i++) {
        calls.add(pool.submit(() -> users.provision(user)));
      }
      for (Future<?> call : calls) {
        call.get();
      }
    } finally {
      pool.shutdown();
    }
    Timestamp last = jdbc.queryForObject("SELECT last_login_at FROM platform.user_account WHERE username = ?",
        Timestamp.class, username);
    assertThat(last.toInstant()).isAfter(old.plus(Duration.ofHours(1)));
  }
}
