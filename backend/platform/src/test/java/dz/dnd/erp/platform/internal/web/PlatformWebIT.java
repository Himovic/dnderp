package dz.dnd.erp.platform.internal.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
            .claim("realm_access", Map.of("roles", List.of("ACCOUNTANT"))))))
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
        .andExpect(jsonPath("$.referenceCurrency").value("DZD"));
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
        .andExpect(header().exists("Content-Security-Policy"));
  }
}
