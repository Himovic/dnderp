package dz.dnd.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import dasniko.testcontainers.keycloak.KeycloakContainer;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.ProtocolMapperRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * End-to-end SSO check: the delivered realm (deploy/keycloak/dd-erp-realm.json) is imported in a real
 * Keycloak, a demo user authenticates, and the ERP API accepts the signed token and maps its roles.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class KeycloakSsoIT {

  static final String REALM = "dd-erp";
  static final String TEST_CLIENT = "dd-erp-it";
  static final KeycloakContainer KEYCLOAK = new KeycloakContainer("keycloak/keycloak:26.4");

  @BeforeAll
  static void startKeycloak() throws Exception {
    KEYCLOAK.start();
    ObjectMapper json = new ObjectMapper()
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    RealmRepresentation realm = json.readValue(
        Files.readString(Path.of("../../deploy/keycloak/dd-erp-realm.json")), RealmRepresentation.class);
    // Password grant is never enabled on delivered clients; add a test-only client.
    ClientRepresentation it = new ClientRepresentation();
    it.setClientId(TEST_CLIENT);
    it.setPublicClient(true);
    it.setDirectAccessGrantsEnabled(true);
    it.setStandardFlowEnabled(false);
    ProtocolMapperRepresentation audience = new ProtocolMapperRepresentation();
    audience.setName("aud");
    audience.setProtocol("openid-connect");
    audience.setProtocolMapper("oidc-audience-mapper");
    audience.setConfig(Map.of("included.client.audience", "dd-erp-api", "access.token.claim", "true"));
    it.setProtocolMappers(List.of(audience));
    realm.getClients().add(it);
    KEYCLOAK.getKeycloakAdminClient().realms().create(realm);
  }

  @AfterAll
  static void stopKeycloak() {
    KEYCLOAK.stop();
  }

  @DynamicPropertySource
  static void oidc(DynamicPropertyRegistry registry) {
    if (!KEYCLOAK.isRunning()) {
      KEYCLOAK.start();
    }
    String issuer = KEYCLOAK.getAuthServerUrl() + "/realms/" + REALM;
    registry.add("erp.security.issuer", () -> issuer);
    registry.add("erp.security.jwk-set-uri", () -> issuer + "/protocol/openid-connect/certs");
  }

  @Autowired
  MockMvc mvc;

  @Test
  @Requirement(value = {"EXT-0416", "DSI-159", "DSI-160"}, partial = true)
  void demoUserLogsInThroughKeycloakAndApiMapsAnnexGRole() throws Exception {
    String token = passwordGrant("comptable", "DemoErp2026!");

    mvc.perform(get("/api/v1/platform/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("comptable"))
        .andExpect(jsonPath("$.roles").value(org.hamcrest.Matchers.hasItem("ACCOUNTANT")));
  }

  @Test
  @Requirement(value = "EXT-0416", partial = true)
  void tamperedTokenIsRejected() throws Exception {
    String token = passwordGrant("auditeur", "DemoErp2026!");
    String tampered = token.substring(0, token.length() - 4) + "AAAA";
    mvc.perform(get("/api/v1/platform/me").header("Authorization", "Bearer " + tampered))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void realmDeliversEveryAnnexGRole() {
    var roles = KEYCLOAK.getKeycloakAdminClient().realm(REALM).roles().list().stream()
        .map(r -> r.getName()).toList();
    assertThat(roles).contains("ERP_ADMIN", "SECURITY_ADMIN", "MANAGEMENT_CONTROLLER", "AUDITOR",
        "EXECUTIVE", "STOREKEEPER", "QUALITY_MANAGER", "HR_MANAGER");
  }

  @SuppressWarnings("unchecked")
  private static String passwordGrant(String username, String password) {
    var form = new LinkedMultiValueMap<String, String>();
    form.add("grant_type", "password");
    form.add("client_id", TEST_CLIENT);
    form.add("username", username);
    form.add("password", password);
    form.add("scope", "openid");
    Map<String, Object> response = RestClient.create().post()
        .uri(KEYCLOAK.getAuthServerUrl() + "/realms/" + REALM + "/protocol/openid-connect/token")
        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
        .body(form)
        .retrieve()
        .body(Map.class);
    assertThat(response).containsKey("access_token");
    return (String) response.get("access_token");
  }
}
