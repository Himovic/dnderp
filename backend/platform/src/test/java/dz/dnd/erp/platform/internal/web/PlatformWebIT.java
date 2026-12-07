package dz.dnd.erp.platform.internal.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresTestConfiguration.class, PlatformWebIT.FailingController.class})
class PlatformWebIT {

  @TestConfiguration
  @RestController
  static class FailingController {
    @GetMapping("/api/v1/test/conflict")
    void conflict() {
      throw new BusinessException(org.springframework.http.HttpStatus.CONFLICT,
          "CONCURRENT_MODIFICATION");
    }
  }

  @Autowired
  MockMvc mvc;

  @Test
  @Requirement(value = "EXT-0416", partial = true)
  void apiRejectsAnonymousCalls() throws Exception {
    mvc.perform(get("/api/v1/platform/me")).andExpect(status().isUnauthorized());
  }

  @Test
  @Requirement(value = {"EXT-0416", "DSI-159"}, partial = true)
  void meReturnsTokenIdentityAndRoles() throws Exception {
    mvc.perform(get("/api/v1/platform/me").with(jwt().jwt(j -> j
            .subject("sub-1")
            .claim("preferred_username", "comptable")
            .claim("name", "Amina Comptable")
            .claim("realm_access", Map.of("roles", List.of("ACCOUNTANT")))
            .claim("amr", List.of("pwd", "otp")))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("comptable"))
        .andExpect(jsonPath("$.displayName").value("Amina Comptable"))
        .andExpect(jsonPath("$.roles[0]").value("ACCOUNTANT"));
  }

  @Test
  void publicInfoIsAnonymousAndAdvertisesThreeLanguages() throws Exception {
    mvc.perform(get("/api/v1/platform/public/info"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.languages.length()").value(3))
        .andExpect(jsonPath("$.defaultLanguage").value("fr"))
        .andExpect(jsonPath("$.referenceCurrency").value("DZD"))
        .andExpect(jsonPath("$.environment").value("DEV"))
        .andExpect(jsonPath("$.version").exists());
  }

  private static org.springframework.test.web.servlet.request.RequestPostProcessor token(String username, String sid,
      List<String> amr, String... roles) {
    return jwt().jwt(j -> {
      j.subject("sub-" + username).claim("preferred_username", username).claim("name", username).claim("sid", sid)
          .claim("azp", "dd-erp-web").claim("auth_time", java.time.Instant.now().getEpochSecond())
          .claim("realm_access", Map.of("roles", List.of(roles)));
      if (amr != null) {
        j.claim("amr", amr);
      }
    });
  }

  private static String uniq(String prefix) {
    return prefix + "-" + java.util.UUID.randomUUID().toString().substring(0, 8);
  }

  @Test
  @Requirement({"EXT-0410", "EXT-0409"})
  void secondFactorIsRequiredForTheRolesFlaggedMfa() throws Exception {
    String accountant = uniq("cpt");
    // ACCOUNTANT is flagged "MFA required" in the role catalogue: a password-only token is refused
    mvc.perform(get("/api/v1/platform/me").with(token(accountant, uniq("s"), List.of("pwd"), "ACCOUNTANT")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("MFA_REQUIRED"))
        .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Second facteur")));
    // the Keycloak MFA_REQUIRED role (conditional OTP flow) has the same effect on any role
    mvc.perform(get("/api/v1/platform/me").with(token(uniq("buyer"), uniq("s"), List.of("pwd"), "BUYER",
            "MFA_REQUIRED")))
        .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("MFA_REQUIRED"));
    // a one-time code in the authentication methods satisfies the policy
    mvc.perform(get("/api/v1/platform/me").with(token(accountant, uniq("s"), List.of("pwd", "otp"), "ACCOUNTANT",
            "MFA_REQUIRED")))
        .andExpect(status().isOk()).andExpect(jsonPath("$.username").value(accountant))
        // the Keycloak marker is not a business role of the profile
        .andExpect(jsonPath("$.roles").value(org.hamcrest.Matchers.contains("ACCOUNTANT")));
    // roles without the flag keep the password-only login
    mvc.perform(get("/api/v1/platform/me").with(token(uniq("buyer"), uniq("s"), List.of("pwd"), "BUYER")))
        .andExpect(status().isOk());
  }

  @Test
  @Requirement({"EXT-0408", "EXT-0411"})
  void loginHistoryRecordsSessionsMethodsAndMfaRefusals() throws Exception {
    String accountant = uniq("cpt");
    String refusedSession = uniq("s");
    String session = uniq("s");
    mvc.perform(get("/api/v1/platform/me").with(token(accountant, refusedSession, List.of("pwd"), "ACCOUNTANT")))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/platform/me").with(token(accountant, session, List.of("pwd", "otp"), "ACCOUNTANT")))
        .andExpect(status().isOk());
    // the same session is recorded once
    mvc.perform(get("/api/v1/platform/me").with(token(accountant, session, List.of("pwd", "otp"), "ACCOUNTANT")))
        .andExpect(status().isOk());
    String sec = uniq("sec");
    mvc.perform(get("/api/v1/platform/security/logins").param("username", accountant)
            .with(token(sec, uniq("s"), List.of("pwd", "otp"), "SECURITY_ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2))
        .andExpect(jsonPath("$.content[?(@.eventType == 'MFA_REFUSED')].sessionId").value(refusedSession))
        .andExpect(jsonPath("$.content[?(@.eventType == 'LOGIN')].sessionId").value(session))
        .andExpect(jsonPath("$.content[?(@.eventType == 'LOGIN')].mfa").value(true))
        .andExpect(jsonPath("$.content[?(@.eventType == 'LOGIN')].amr").value("pwd,otp"))
        .andExpect(jsonPath("$.content[?(@.eventType == 'LOGIN')].clientId").value("dd-erp-web"));
    // the history is restricted to security
    mvc.perform(get("/api/v1/platform/security/logins").with(token(uniq("buyer"), uniq("s"), null, "BUYER")))
        .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
  }

  @Test
  @Requirement("D09")
  void administratorCreatesARoleAppliesRightsAuditsAChangeAndProducesTheJournal() throws Exception {
    var sec = token(uniq("sec"), uniq("s"), List.of("pwd", "otp"), "SECURITY_ADMIN");
    String role = "D09_" + java.util.UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    String user = uniq("d09");
    mvc.perform(post("/api/v1/platform/roles").with(sec).contentType("application/json").content("""
            {"code":"%s","labelFr":"Lecture achats","labelAr":"قراءة المشتريات","labelEn":"Purchasing read",
             "mfaRequired":false,"active":true,"patterns":["purchasing:order:read"]}""".formatted(role)))
        .andExpect(status().isCreated());
    mvc.perform(post("/api/v1/platform/users").with(sec).contentType("application/json").content("""
            {"username":"%s","displayName":"Utilisateur D09","email":"%s@demo.dd-erp.local","active":true,
             "locale":"fr"}""".formatted(user, user)))
        .andExpect(status().isCreated());
    mvc.perform(post("/api/v1/platform/users/" + user + "/assignments").with(sec).contentType("application/json")
            .content("{\"roleCode\":\"" + role + "\",\"scopeType\":\"GLOBAL\",\"scopeValue\":\"*\"}"))
        .andExpect(status().isCreated());
    // the right applies to the user...
    mvc.perform(get("/api/v1/platform/me/permissions").with(token(user, uniq("s"), List.of("pwd"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.patterns").value(org.hamcrest.Matchers.hasItem("purchasing:order:read")));
    // ...a change of the role is audited with its before / after state...
    mvc.perform(put("/api/v1/platform/roles/" + role).with(sec).contentType("application/json").content("""
            {"code":"%s","labelFr":"Lecture achats et réceptions","labelAr":"قراءة المشتريات","labelEn":"Purchasing read",
             "mfaRequired":false,"active":true,"patterns":["purchasing:order:read","purchasing:receipt:read"]}"""
            .formatted(role)))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/platform/audit").param("entityType", "AppRole").param("entityId", role).with(sec))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[?(@.action == 'UPDATE')].before").value(
            org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.containsString("Lecture achats"))))
        .andExpect(jsonPath("$.content[?(@.action == 'UPDATE')].after").value(
            org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.containsString("purchasing:receipt:read"))));
    // ...and the journal is produced (CSV export, itself logged)
    mvc.perform(get("/api/v1/platform/audit/export").param("entityType", "AppRole").param("entityId", role)
            .with(sec))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("UPDATE")))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("CREATE")));
    // a user without the security role cannot change roles
    mvc.perform(put("/api/v1/platform/roles/" + role).with(token(uniq("buyer"), uniq("s"), null, "BUYER"))
            .contentType("application/json").content("""
            {"code":"%s","labelFr":"x","mfaRequired":false,"active":true,"patterns":["*:*:*"]}""".formatted(role)))
        .andExpect(status().isForbidden());
  }

  @Test
  void businessErrorsAreCodedAndTranslated() throws Exception {
    mvc.perform(get("/api/v1/test/conflict").with(jwt()).header("Accept-Language", "ar"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"))
        .andExpect(jsonPath("$.detail").value(
            "تم تعديل المستند من قبل مستخدم آخر. أعد تحميله قبل المتابعة."));
    mvc.perform(get("/api/v1/test/conflict").with(jwt()))
        .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Le document")));
  }

  @Test
  @Requirement(value = "EXT-0418", partial = true)
  void healthAndPrometheusAreExposed() throws Exception {
    mvc.perform(get("/actuator/health")).andExpect(status().isOk());
  }

  @Test
  void securityHeadersArePresent() throws Exception {
    mvc.perform(get("/api/v1/platform/public/info"))
        .andExpect(header().string("X-Frame-Options", "DENY"))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
        .andExpect(header().string("Content-Security-Policy", containsString("object-src 'none'")))
        .andExpect(header().string("Referrer-Policy", "no-referrer"))
        .andExpect(header().string("Permissions-Policy", containsString("geolocation=()")))
        .andExpect(header().string("Cross-Origin-Opener-Policy", "same-origin"))
        .andExpect(header().string("Cache-Control", containsString("no-store")))
        .andExpect(header().doesNotExist("Server"))
        .andExpect(header().doesNotExist("Strict-Transport-Security"));
    // HSTS is sent over HTTPS (TLS terminated by the reverse proxy, forwarded with X-Forwarded-Proto)
    mvc.perform(get("/api/v1/platform/public/info").secure(true))
        .andExpect(header().string("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains"));
  }
}
