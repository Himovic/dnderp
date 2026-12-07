package dz.dnd.erp.platform.internal.security;

import dz.dnd.erp.platform.api.ApiKeyResolver;
import dz.dnd.erp.platform.internal.iam.MfaPolicy;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Stateless OAuth2 resource server. Every API call carries a Keycloak access token; there is no
 * server-side session or cookie, hence CSRF protection is not applicable to the API.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(ErpSecurityProperties.class)
class SecurityConfig {

  private static final String[] PUBLIC_ENDPOINTS = {
    "/actuator/health/**", "/actuator/info", "/actuator/prometheus",
    "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
    "/api/v1/platform/public/**"
  };

  @Bean
  SecurityFilterChain apiSecurity(HttpSecurity http, ErpSecurityProperties props,
      ObjectProvider<ApiKeyResolver> apiKeys, MfaPolicy mfa, LoginHistory logins, MessageSource messages)
      throws Exception {
    JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();
    jwtConverter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter(props.clientId()));
    jwtConverter.setPrincipalClaimName("preferred_username");

    http
        .csrf(csrf -> csrf.disable())
        .cors(Customizer.withDefaults())
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .headers(h -> h
            .contentSecurityPolicy(csp -> csp.policyDirectives(
                "default-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'self'; form-action 'self'"))
            .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
            .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000))
            .permissionsPolicyHeader(p -> p.policy("camera=(), geolocation=(), microphone=()"))
            .crossOriginOpenerPolicy(c -> c.policy(CrossOriginOpenerPolicy.SAME_ORIGIN))
            .frameOptions(f -> f.deny()))
        .authorizeHttpRequests(auth -> auth
            .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
            .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
            .anyRequest().authenticated())
        .addFilterBefore(new ApiKeyAuthenticationFilter(apiKeys, props.clientId()),
            BearerTokenAuthenticationFilter.class)
        .addFilterAfter(new MfaEnforcementFilter(mfa, logins, messages, props.clientId()),
            BearerTokenAuthenticationFilter.class)
        .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(jwtConverter)));
    return http.build();
  }

  @Bean
  JwtDecoder jwtDecoder(ErpSecurityProperties props) {
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(props.jwkSetUri()).build();
    OAuth2TokenValidator<Jwt> issuer = JwtValidators.createDefaultWithIssuer(props.issuer());
    decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(issuer, audienceValidator(props)));
    return decoder;
  }

  private static OAuth2TokenValidator<Jwt> audienceValidator(ErpSecurityProperties props) {
    return jwt -> {
      String expected = props.audience();
      if (expected == null || expected.isBlank()
          || (jwt.getAudience() != null && jwt.getAudience().contains(expected))) {
        return OAuth2TokenValidatorResult.success();
      }
      return OAuth2TokenValidatorResult.failure(
          new OAuth2Error("invalid_token", "Token audience does not include " + expected, null));
    };
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource(ErpSecurityProperties props) {
    CorsConfiguration cors = new CorsConfiguration();
    cors.setAllowedOrigins(props.corsAllowedOrigins());
    cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept-Language", "X-Company-Id",
        "X-Site-Id", "X-Request-Id", "If-Match", "X-Api-Key", "Idempotency-Key"));
    cors.setExposedHeaders(List.of("ETag", "X-Total-Count", "Location"));
    cors.setMaxAge(3600L);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", cors);
    return source;
  }
}
