package dz.dnd.erp.platform.internal.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * OIDC resource-server settings. The issuer is the public Keycloak URL (as seen by browsers) while
 * the JWK set may be fetched through the internal network.
 */
@ConfigurationProperties(prefix = "erp.security")
public record ErpSecurityProperties(
    String issuer,
    String jwkSetUri,
    String audience,
    String clientId,
    List<String> corsAllowedOrigins) {

  public ErpSecurityProperties {
    corsAllowedOrigins = corsAllowedOrigins == null ? List.of() : List.copyOf(corsAllowedOrigins);
  }
}
