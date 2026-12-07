package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.Parameters;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Multi-factor policy (EXT-0409, EXT-0410). A user must have authenticated with a second factor when one of the roles
 * of the token or of the ERP assignments is flagged {@code mfa_required} (role screen) or when the token carries the
 * Keycloak role {@code MFA_REQUIRED}. The second factor is proven by the {@code amr} claim (methods of parameter
 * {@code security.mfa.methods}) or by an {@code acr} value of parameter {@code security.mfa.acr-values}. Control rule
 * {@code SEC_MFA_REQUIRED}: BLOCK refuses the call, WARN lets it through and traces it, OFF disables the policy.
 */
@Component
public class MfaPolicy {

  public static final String RULE = "SEC_MFA_REQUIRED";
  static final String KEYCLOAK_ROLE = "MFA_REQUIRED";
  private static final long CACHE_MILLIS = 60_000;

  /** Outcome of the policy for one authenticated call. */
  public enum Verdict { NOT_REQUIRED, SATISFIED, WARNED, REFUSED }

  private final AppRoleRepository roles;
  private final AuthorizationService authorization;
  private final Parameters parameters;
  private final ControlRules rules;
  private volatile Set<String> mfaRoles = Set.of();
  private volatile long loadedAt;

  MfaPolicy(AppRoleRepository roles, AuthorizationService authorization, Parameters parameters, ControlRules rules) {
    this.roles = roles;
    this.authorization = authorization;
    this.parameters = parameters;
    this.rules = rules;
  }

  /** True when the user (token roles and ERP grants) must use a second factor. */
  public boolean required(String username, Collection<String> tokenRoles) {
    if (tokenRoles.contains(KEYCLOAK_ROLE)) {
      return true;
    }
    Set<String> flagged = mfaRoles();
    if (tokenRoles.stream().anyMatch(flagged::contains)) {
      return true;
    }
    return authorization.grantsOf(username, LocalDate.now()).stream().anyMatch(g -> flagged.contains(g.roleCode()));
  }

  /** True when the authentication methods prove a second factor. */
  public boolean satisfied(Collection<String> amr, String acr) {
    Set<String> methods = list(parameters.string("security.mfa.methods", null, "otp,hwk,swk,mfa,sms"));
    Set<String> acrValues = list(parameters.string("security.mfa.acr-values", null, "mfa"));
    boolean byAmr = amr != null && amr.stream().map(m -> m.toLowerCase(Locale.ROOT)).anyMatch(methods::contains);
    return byAmr || (acr != null && acrValues.contains(acr.toLowerCase(Locale.ROOT)));
  }

  /** Applies the policy to one call. */
  public Verdict evaluate(String username, Collection<String> tokenRoles, Collection<String> amr, String acr) {
    ControlRules.Mode mode = rules.rule(RULE, null).map(ControlRules.Rule::mode).orElse(ControlRules.Mode.BLOCK);
    if (mode == ControlRules.Mode.OFF || !required(username, tokenRoles)) {
      return Verdict.NOT_REQUIRED;
    }
    if (satisfied(amr, acr)) {
      return Verdict.SATISFIED;
    }
    return mode == ControlRules.Mode.WARN ? Verdict.WARNED : Verdict.REFUSED;
  }

  /** Forgets the cached role flags (after a role change). */
  public void refresh() {
    loadedAt = 0;
  }

  private Set<String> mfaRoles() {
    long now = Instant.now().toEpochMilli();
    if (now - loadedAt > CACHE_MILLIS) {
      Set<String> codes = new HashSet<>();
      for (AppRole role : roles.findAll()) {
        if (role.isMfaRequired() && role.isActive()) {
          codes.add(role.getCode());
        }
      }
      mfaRoles = Set.copyOf(codes);
      loadedAt = now;
    }
    return mfaRoles;
  }

  private static Set<String> list(String csv) {
    return Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty())
        .map(s -> s.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
  }
}
