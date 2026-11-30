package dz.dnd.erp.platform.internal.security;

import dz.dnd.erp.platform.api.CurrentUser;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import java.util.Optional;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
class JwtCurrentUserProvider implements CurrentUserProvider {

  private final ErpSecurityProperties props;

  JwtCurrentUserProvider(ErpSecurityProperties props) {
    this.props = props;
  }

  @Override
  public Optional<CurrentUser> current() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth instanceof JwtAuthenticationToken token) {
      Jwt jwt = token.getToken();
      String username = firstNonBlank(jwt.getClaimAsString("preferred_username"), jwt.getSubject());
      String name = firstNonBlank(jwt.getClaimAsString("name"), username);
      return Optional.of(new CurrentUser(
          jwt.getSubject(),
          username,
          name,
          jwt.getClaimAsString("email"),
          KeycloakRoleConverter.roles(jwt, props.clientId()),
          firstNonBlank(jwt.getClaimAsString("locale"), LocaleContextHolder.getLocale().getLanguage())));
    }
    return Optional.empty();
  }

  private static String firstNonBlank(String a, String b) {
    return a != null && !a.isBlank() ? a : b;
  }
}
