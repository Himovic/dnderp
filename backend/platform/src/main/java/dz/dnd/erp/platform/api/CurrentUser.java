package dz.dnd.erp.platform.api;

import java.util.Set;

/** The authenticated user as seen by business modules (identity comes from Keycloak/OIDC). */
public record CurrentUser(
    String subject,
    String username,
    String displayName,
    String email,
    Set<String> roles,
    String locale) {

  public CurrentUser {
    roles = roles == null ? Set.of() : Set.copyOf(roles);
  }

  public boolean hasRole(String role) {
    return roles.contains(role);
  }
}
