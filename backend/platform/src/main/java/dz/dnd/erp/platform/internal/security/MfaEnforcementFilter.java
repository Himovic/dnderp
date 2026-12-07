package dz.dnd.erp.platform.internal.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import dz.dnd.erp.platform.internal.iam.MfaPolicy;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Applies the MFA policy to every API call authenticated by an SSO token and records the login history. API keys
 * (technical accounts, subject {@code api:*}) are outside the policy: they have no interactive login.
 */
class MfaEnforcementFilter extends OncePerRequestFilter {

  private static final Logger LOG = LoggerFactory.getLogger(MfaEnforcementFilter.class);

  private final MfaPolicy policy;
  private final LoginHistory history;
  private final MessageSource messages;
  private final String clientId;
  private final ObjectMapper json = new ObjectMapper();

  MfaEnforcementFilter(MfaPolicy policy, LoginHistory history, MessageSource messages, String clientId) {
    this.policy = policy;
    this.history = history;
    this.messages = messages;
    this.clientId = clientId;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !request.getRequestURI().startsWith("/api/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (!(auth instanceof JwtAuthenticationToken token) || isApiKey(token.getToken())) {
      chain.doFilter(request, response);
      return;
    }
    Jwt jwt = token.getToken();
    String username = jwt.hasClaim("preferred_username") ? jwt.getClaimAsString("preferred_username")
        : jwt.getSubject();
    Set<String> roles = KeycloakRoleConverter.roles(jwt, clientId);
    List<String> amr = amr(jwt);
    String acr = jwt.getClaimAsString("acr");
    MfaPolicy.Verdict verdict = policy.evaluate(username, roles, amr, acr);
    boolean mfa = verdict == MfaPolicy.Verdict.SATISFIED || policy.satisfied(amr, acr);
    String sid = jwt.hasClaim("sid") ? jwt.getClaimAsString("sid") : jwt.getClaimAsString("session_state");
    Instant authTime = jwt.getClaimAsInstant("auth_time");
    String azp = jwt.getClaimAsString("azp");
    String ip = request.getRemoteAddr();
    String agent = request.getHeader("User-Agent");
    try {
      history.record(verdict == MfaPolicy.Verdict.REFUSED ? "MFA_REFUSED" : "LOGIN", username, sid, authTime, amr,
          acr, mfa, azp, ip, agent);
    } catch (RuntimeException e) {
      LOG.warn("Login history not recorded for {}: {}", username, e.getMessage());
    }
    if (verdict == MfaPolicy.Verdict.REFUSED) {
      refuse(request, response);
      return;
    }
    if (verdict == MfaPolicy.Verdict.WARNED) {
      LOG.warn("Call by {} without second factor tolerated (rule {} in WARN)", username, MfaPolicy.RULE);
    }
    chain.doFilter(request, response);
  }

  private void refuse(HttpServletRequest request, HttpServletResponse response) throws IOException {
    Locale locale = request.getHeader("Accept-Language") == null ? Locale.FRENCH : request.getLocale();
    Map<String, Object> problem = new LinkedHashMap<>();
    problem.put("type", "about:blank");
    problem.put("title", HttpStatus.FORBIDDEN.getReasonPhrase());
    problem.put("status", HttpStatus.FORBIDDEN.value());
    problem.put("detail", messages.getMessage("error.MFA_REQUIRED", null, "MFA_REQUIRED", locale));
    problem.put("instance", request.getRequestURI());
    problem.put("code", "MFA_REQUIRED");
    response.setStatus(HttpStatus.FORBIDDEN.value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.setCharacterEncoding("UTF-8");
    json.writeValue(response.getOutputStream(), problem);
  }

  private static boolean isApiKey(Jwt jwt) {
    return jwt.getSubject() != null && jwt.getSubject().startsWith("api:");
  }

  private static List<String> amr(Jwt jwt) {
    Object value = jwt.getClaims().get("amr");
    if (value instanceof java.util.Collection<?> list) {
      return list.stream().map(String::valueOf).toList();
    }
    return value == null ? List.of() : List.of(String.valueOf(value));
  }
}
