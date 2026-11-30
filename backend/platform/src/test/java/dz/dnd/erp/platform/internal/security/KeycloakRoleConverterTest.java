package dz.dnd.erp.platform.internal.security;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.testsupport.Requirement;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class KeycloakRoleConverterTest {

  @Test
  @Requirement(value = {"DSI-160", "EXT-0416"}, partial = true)
  void mapsRealmAndClientRolesToAuthorities() {
    Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256")
        .subject("u1").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60))
        .claim("realm_access", Map.of("roles", List.of("ACCOUNTANT", "AUDITOR", "offline_access",
            "uma_authorization", "default-roles-dd-erp")))
        .claim("resource_access", Map.of(
            "dd-erp-api", Map.of("roles", List.of("API_READER")),
            "other-client", Map.of("roles", List.of("IGNORED"))))
        .build();

    var authorities = new KeycloakRoleConverter("dd-erp-api").convert(jwt).stream()
        .map(GrantedAuthority::getAuthority).toList();

    assertThat(authorities)
        .containsExactlyInAnyOrder("ROLE_ACCOUNTANT", "ROLE_AUDITOR", "ROLE_API_READER");
  }

  @Test
  void toleratesTokensWithoutRoles() {
    Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("u1").build();
    assertThat(new KeycloakRoleConverter("dd-erp-api").convert(jwt)).isEmpty();
  }
}
