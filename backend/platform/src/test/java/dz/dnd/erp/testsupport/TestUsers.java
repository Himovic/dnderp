package dz.dnd.erp.testsupport;

import dz.dnd.erp.platform.api.CurrentUser;
import dz.dnd.erp.platform.internal.iam.UserService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Test helper: authenticates as a user (as if the SSO token carried the given realm roles) and runs
 * the same just-in-time provisioning as the API, so the ERP assignments exist.
 */
@TestComponent
public class TestUsers {

  private final UserService users;

  public TestUsers(UserService users) {
    this.users = users;
  }

  /** Authenticates as {@code username}; on first use the roles are imported (through SoD control). */
  public void as(String username, String... roles) {
    Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject("sub-" + username)
        .claim("preferred_username", username).claim("name", username)
        .claim("realm_access", Map.of("roles", List.of(roles))).build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
        java.util.Arrays.stream(roles).map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList(), username));
    users.provision(new CurrentUser("sub-" + username, username, username, null, Set.of(roles), "fr"));
  }

  /** Creates the account (with the given SSO roles) without changing the current authentication. */
  public void ensure(String username, String... roles) {
    users.provision(new CurrentUser("sub-" + username, username, username, null, Set.of(roles), "fr"));
  }

  public void clear() {
    SecurityContextHolder.clearContext();
  }
}
