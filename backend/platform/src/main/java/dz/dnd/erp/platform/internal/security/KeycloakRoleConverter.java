package dz.dnd.erp.platform.internal.security;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Maps Keycloak realm roles ({@code realm_access.roles}) and client roles
 * ({@code resource_access.<client>.roles}) to {@code ROLE_*} authorities.
 */
public class KeycloakRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

  private final String clientId;

  public KeycloakRoleConverter(String clientId) {
    this.clientId = clientId;
  }

  @Override
  public Collection<GrantedAuthority> convert(Jwt jwt) {
    Set<GrantedAuthority> authorities = new LinkedHashSet<>();
    for (String role : roles(jwt, clientId)) {
      authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
    }
    return authorities;
  }

  /** Extracts role names (without prefix) from a Keycloak token. */
  public static Set<String> roles(Jwt jwt, String clientId) {
    Set<String> roles = new LinkedHashSet<>();
    addRoles(roles, jwt.getClaimAsMap("realm_access"));
    Map<String, Object> resourceAccess = jwt.getClaimAsMap("resource_access");
    if (resourceAccess != null && clientId != null
        && resourceAccess.get(clientId) instanceof Map<?, ?> client) {
      addRoles(roles, client);
    }
    return roles;
  }

  private static void addRoles(Set<String> target, Map<?, ?> container) {
    if (container != null && container.get("roles") instanceof Collection<?> list) {
      for (Object role : list) {
        if (role != null && !isTechnicalRole(role.toString())) {
          target.add(role.toString());
        }
      }
    }
  }

  /** Keycloak built-in roles carry no business meaning and are never mapped. */
  static boolean isTechnicalRole(String role) {
    return role.startsWith("default-roles-") || "offline_access".equals(role)
        || "uma_authorization".equals(role);
  }
}
