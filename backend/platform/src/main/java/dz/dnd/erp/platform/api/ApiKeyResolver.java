package dz.dnd.erp.platform.api;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * SPI of the API clients (technical accounts authenticated by an {@code X-Api-Key} header instead of a Keycloak token).
 * The platform security filter turns a resolved key into the same authentication as a user token: permissions,
 * scopes, SoD and audit apply unchanged to the technical account.
 */
public interface ApiKeyResolver {

  /** Technical account behind a key: username used for audit and permissions, roles, company. */
  record ApiPrincipal(String clientId, String username, Set<String> roles, UUID companyId) {

    public ApiPrincipal {
      roles = roles == null ? Set.of() : Set.copyOf(roles);
    }
  }

  /** The active, unexpired client of a key; empty for an unknown, pending, revoked or expired key. */
  Optional<ApiPrincipal> resolve(String apiKey);

  /** Rate limit: false when the client exceeded its calls per minute. */
  boolean allow(ApiPrincipal principal);

  /** Call log of the client (EXT-0417). */
  void record(ApiPrincipal principal, String method, String path, int status, long durationMs);
}
