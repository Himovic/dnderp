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
    ProtocolMapperRepresentation amr = new ProtocolMapperRepresentation();
    amr.setName("amr");
    amr.setProtocol("openid-connect");
    amr.setProtocolMapper("oidc-amr-mapper");
    amr.setConfig(Map.of("access.token.claim", "true", "id.token.claim", "true"));
    it.setProtocolMappers(List.of(audience, amr));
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
    String token = passwordGrant("comptable", "DemoErp2026!", totp(DEMO_OTP_SECRET, 0));

    mvc.perform(get("/api/v1/platform/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("comptable"))
        .andExpect(jsonPath("$.roles").value(org.hamcrest.Matchers.hasItem("ACCOUNTANT")));
  }

  @Test
  @Requirement(value = "EXT-0416", partial = true)
  void tamperedTokenIsRejected() throws Exception {
    String token = passwordGrant("auditeur", "DemoErp2026!", null);
    String tampered = token.substring(0, token.length() - 4) + "AAAA";
    mvc.perform(get("/api/v1/platform/me").header("Authorization", "Bearer " + tampered))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @Requirement({"EXT-0409", "EXT-0410"})
  void sensitiveRolesNeedAOneTimeCodeAtLoginAndTheApiChecksIt() throws Exception {
    // ACCOUNTANT is a composite of MFA_REQUIRED: the password alone does not open a session, nor a wrong code
    // (another accountant: quick successive failures lock the account for a minute)
    assertThat(tokenResponse("chef-comptable", "DemoErp2026!", null).getStatusCode().is4xxClientError()).isTrue();
    Thread.sleep(1100);
    assertThat(tokenResponse("chef-comptable", "DemoErp2026!", "000000").getStatusCode().is4xxClientError())
        .isTrue();
    // the current one-time code opens the session, and the token proves it (amr) to the API
    String token = passwordGrant("comptable", "DemoErp2026!", totp(DEMO_OTP_SECRET, 0));
    assertThat(claims(token).get("amr")).asList().contains("pwd", "otp");
    mvc.perform(get("/api/v1/platform/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk());
    // a role without the flag keeps a password-only login, accepted by the API
    String auditor = passwordGrant("auditeur", "DemoErp2026!", null);
    assertThat(claims(auditor).get("amr")).asList().containsExactly("pwd");
    mvc.perform(get("/api/v1/platform/me").header("Authorization", "Bearer " + auditor))
        .andExpect(status().isOk());
  }

  @Test
  @Requirement("EXT-0406")
  void deliveredRealmConfiguresSsoSessionsLockoutAndTheMfaFlow() {
    RealmRepresentation realm = KEYCLOAK.getKeycloakAdminClient().realm(REALM).toRepresentation();
    assertThat(realm.isBruteForceProtected()).isTrue();
    assertThat(realm.getFailureFactor()).isEqualTo(5);
    assertThat(realm.getSsoSessionIdleTimeout()).isEqualTo(1800);
    assertThat(realm.getSsoSessionMaxLifespan()).isEqualTo(36000);
    assertThat(realm.getAccessTokenLifespan()).isEqualTo(300);
    assertThat(realm.getPasswordPolicy()).contains("length(12)").contains("passwordHistory(5)");
    assertThat(realm.getOtpPolicyType()).isEqualTo("totp");
    assertThat(realm.getBrowserFlow()).isEqualTo("dd-erp browser");
    assertThat(realm.isEventsEnabled()).isTrue();
    var web = KEYCLOAK.getKeycloakAdminClient().realm(REALM).clients().findByClientId("dd-erp-web").get(0);
    assertThat(web.isPublicClient()).isTrue();
    assertThat(web.isDirectAccessGrantsEnabled()).isFalse();
    assertThat(web.getAttributes().get("pkce.code.challenge.method")).isEqualTo("S256");
    assertThat(web.getProtocolMappers()).extracting(ProtocolMapperRepresentation::getProtocolMapper)
        .contains("oidc-audience-mapper", "oidc-amr-mapper");
    var admin = KEYCLOAK.getKeycloakAdminClient().realm(REALM).roles().get("ERP_ADMIN").toRepresentation();
    assertThat(admin.isComposite()).isTrue();
  }

  @Test
  void realmDeliversEveryAnnexGRole() {
    var roles = KEYCLOAK.getKeycloakAdminClient().realm(REALM).roles().list().stream()
        .map(r -> r.getName()).toList();
    assertThat(roles).contains("ERP_ADMIN", "SECURITY_ADMIN", "MANAGEMENT_CONTROLLER", "AUDITOR",
        "EXECUTIVE", "STOREKEEPER", "QUALITY_MANAGER", "HR_MANAGER");
  }

  static final String DEMO_OTP_SECRET = "DemoErpOtpSecret2026";

  @SuppressWarnings("unchecked")
  private static String passwordGrant(String username, String password, String otp) {
    var response = tokenResponse(username, password, otp);
    assertThat(response.getStatusCode().is2xxSuccessful()).as(String.valueOf(response.getBody())).isTrue();
    Map<String, Object> body = response.getBody();
    assertThat(body).containsKey("access_token");
    return (String) body.get("access_token");
  }

  @SuppressWarnings({"unchecked", "rawtypes"})
  private static org.springframework.http.ResponseEntity<Map<String, Object>> tokenResponse(String username,
      String password, String otp) {
    var form = new LinkedMultiValueMap<String, String>();
    form.add("grant_type", "password");
    form.add("client_id", TEST_CLIENT);
    form.add("username", username);
    form.add("password", password);
    form.add("scope", "openid");
    if (otp != null) {
      form.add("totp", otp);
    }
    return (org.springframework.http.ResponseEntity) RestClient.create().post()
        .uri(KEYCLOAK.getAuthServerUrl() + "/realms/" + REALM + "/protocol/openid-connect/token")
        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
        .body(form)
        .retrieve()
        .onStatus(status -> true, (req, res) -> { })
        .toEntity(Map.class);
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> claims(String jwt) throws Exception {
    String payload = new String(java.util.Base64.getUrlDecoder().decode(jwt.split("\\.")[1]),
        java.nio.charset.StandardCharsets.UTF_8);
    return new ObjectMapper().readValue(payload, Map.class);
  }

  /** RFC 6238 one-time code (HMAC-SHA1, 6 digits, 30 s) of the demo secret, as an authenticator app computes it. */
  static String totp(String secret, int stepOffset) throws Exception {
    long counter = java.time.Instant.now().getEpochSecond() / 30 + stepOffset;
    javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA1");
    mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8),
        "HmacSHA1"));
    byte[] hash = mac.doFinal(java.nio.ByteBuffer.allocate(8).putLong(counter).array());
    int offset = hash[hash.length - 1] & 0x0f;
    int binary = ((hash[offset] & 0x7f) << 24) | ((hash[offset + 1] & 0xff) << 16) | ((hash[offset + 2] & 0xff) << 8)
        | (hash[offset + 3] & 0xff);
    return String.format("%06d", binary % 1_000_000);
  }
}
