package dz.dnd.erp.platform.internal.security;

import dz.dnd.erp.platform.api.ApiKeyResolver;
import dz.dnd.erp.platform.api.ApiKeyResolver.ApiPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates the API clients ({@code X-Api-Key}): the resolved technical account becomes an authentication of the
 * same shape as a Keycloak token (username, client roles), so permissions, SoD and audit apply unchanged. An invalid,
 * revoked or expired key is refused (401), an exceeded rate limit too (429); every call is logged by the resolver.
 */
class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

  static final String HEADER = "X-Api-Key";

  private final ObjectProvider<ApiKeyResolver> resolvers;
  private final String clientId;

  ApiKeyAuthenticationFilter(ObjectProvider<ApiKeyResolver> resolvers, String clientId) {
    this.resolvers = resolvers;
    this.clientId = clientId;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String key = request.getHeader(HEADER);
    if (key == null || key.isBlank()) {
      chain.doFilter(request, response);
      return;
    }
    ApiKeyResolver resolver = resolvers.getIfAvailable();
    Optional<ApiPrincipal> principal = resolver == null ? Optional.empty() : resolver.resolve(key.trim());
    if (principal.isEmpty()) {
      problem(response, HttpServletResponse.SC_UNAUTHORIZED, "API_KEY_INVALID",
          "Clé API invalide, révoquée ou expirée");
      return;
    }
    ApiPrincipal p = principal.get();
    if (!resolver.allow(p)) {
      problem(response, 429, "API_RATE_LIMITED", "Limite d'appels par minute atteinte");
      resolver.record(p, request.getMethod(), request.getRequestURI(), 429, 0);
      return;
    }
    Instant now = Instant.now();
    Jwt jwt = Jwt.withTokenValue("api-key").header("alg", "none").subject("api:" + p.clientId())
        .claim("preferred_username", p.username()).claim("name", p.username())
        .claim("resource_access", Map.of(clientId == null ? "api" : clientId, Map.of("roles", List.copyOf(p.roles()))))
        .claim("api_client", p.clientId()).issuedAt(now).expiresAt(now.plusSeconds(60)).build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
        p.roles().stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList(), p.username()));
    long start = System.nanoTime();
    try {
      chain.doFilter(request, response);
    } finally {
      resolver.record(p, request.getMethod(), request.getRequestURI(), response.getStatus(),
          (System.nanoTime() - start) / 1_000_000);
      SecurityContextHolder.clearContext();
    }
  }

  private static void problem(HttpServletResponse response, int status, String code, String detail)
      throws IOException {
    response.setStatus(status);
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.getWriter().write("{\"status\":" + status + ",\"code\":\"" + code + "\",\"detail\":\"" + detail + "\"}");
  }
}
