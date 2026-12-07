package dz.dnd.erp;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import dz.dnd.erp.testsupport.TestUsers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The roles flagged "MFA required" in the ERP role catalogue are exactly the roles for which the delivered Keycloak
 * realm asks a one-time code (composites of MFA_REQUIRED), and every demo user of such a role has an OTP credential:
 * otherwise the API would refuse the tokens of users whom Keycloak never asked for a second factor.
 */
@SpringBootTest
@Import({PostgresTestConfiguration.class, TestUsers.class})
class MfaRealmConsistencyIT {

  @Autowired
  JdbcTemplate jdbc;

  @Test
  @Requirement(value = {"EXT-0409", "EXT-0410"}, partial = true)
  void realmAndRoleCatalogueAgreeOnTheRolesRequiringASecondFactor() throws Exception {
    Path p = Path.of("").toAbsolutePath();
    while (p != null && !Files.exists(p.resolve("deploy/keycloak/dd-erp-realm.json"))) {
      p = p.getParent();
    }
    assertThat(p).as("repository root").isNotNull();
    JsonNode realm = new ObjectMapper().readTree(p.resolve("deploy/keycloak/dd-erp-realm.json").toFile());
    Set<String> realmMfa = new HashSet<>();
    for (JsonNode role : realm.path("roles").path("realm")) {
      for (JsonNode composite : role.path("composites").path("realm")) {
        if ("MFA_REQUIRED".equals(composite.asText())) {
          realmMfa.add(role.path("name").asText());
        }
      }
    }
    List<String> catalogue = jdbc.queryForList("SELECT code FROM platform.app_role WHERE mfa_required", String.class);
    assertThat(realmMfa).containsExactlyInAnyOrderElementsOf(catalogue);
    for (JsonNode user : realm.path("users")) {
      boolean mfaUser = false;
      for (JsonNode role : user.path("realmRoles")) {
        mfaUser |= realmMfa.contains(role.asText());
      }
      if (mfaUser) {
        boolean otp = false;
        for (JsonNode credential : user.path("credentials")) {
          otp |= "otp".equals(credential.path("type").asText());
        }
        assertThat(otp).as("OTP credential of " + user.path("username").asText()).isTrue();
      }
    }
  }
}
