package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.Scope;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.Errors;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Segregation of duties: static analysis of permission sets (role assignment time) and dynamic
 * "different actor" checks (execution time).
 */
@Service
@Transactional
public class SodService implements SegregationOfDuties {

  static final String PERM_READ = "platform:sod:read";
  static final String PERM_ADMIN = "platform:sod:admin";
  static final String PERM_VALIDATE = "platform:sod:validate";

  /** A detected conflict between two permissions held by the same user. */
  public record Conflict(String ruleCode, String process, String description, String severity,
      List<String> rolesA, List<String> rolesB) {
    public Conflict {
      rolesA = List.copyOf(rolesA);
      rolesB = List.copyOf(rolesB);
    }

    public boolean blocking() {
      return "BLOCK".equals(severity);
    }
  }

  private final SodRuleRepository rules;
  private final SodExecutionRuleRepository executionRules;
  private final SodOverrideRepository overrides;
  private final UserAccountRepository accounts;
  private final AppRoleRepository roles;
  private final AccessControl access;
  private final AuditTrail audit;
  private final Actors actors;
  private final Notifications notifications;

  SodService(SodRuleRepository rules, SodExecutionRuleRepository executionRules, SodOverrideRepository overrides,
      UserAccountRepository accounts, AppRoleRepository roles, AccessControl access, AuditTrail audit,
      Actors actors, @Lazy Notifications notifications) {
    this.rules = rules;
    this.executionRules = executionRules;
    this.overrides = overrides;
    this.accounts = accounts;
    this.roles = roles;
    this.access = access;
    this.audit = audit;
    this.actors = actors;
    this.notifications = notifications;
  }

  /** Conflicts raised by holding all the given grants together. */
  @Transactional(readOnly = true)
  public List<Conflict> analyse(Collection<Grant> grants) {
    List<Conflict> conflicts = new ArrayList<>();
    for (SodRule rule : rules.findByActiveTrue()) {
      List<String> holdersA = holders(grants, rule.getPermissionA());
      List<String> holdersB = holders(grants, rule.getPermissionB());
      if (!holdersA.isEmpty() && !holdersB.isEmpty()) {
        conflicts.add(new Conflict(rule.getCode(), rule.getProcess(), rule.getDescription(), rule.getSeverity(),
            holdersA, holdersB));
      }
    }
    return conflicts;
  }

  private static List<String> holders(Collection<Grant> grants, String rulePermission) {
    return grants.stream()
        .filter(g -> g.patterns().stream().anyMatch(p -> PermissionPatterns.overlaps(p, rulePermission)))
        .map(Grant::roleCode).distinct().sorted().toList();
  }

  // ---- execution time ----

  @Override
  @Transactional(readOnly = true)
  public void assertDistinct(String ruleCode, String firstActor, String secondActor) {
    boolean active = executionRules.findById(ruleCode).map(SodExecutionRule::isActive).orElse(true);
    if (active && firstActor != null && firstActor.equalsIgnoreCase(secondActor)) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "SOD_" + ruleCode, firstActor);
    }
  }

  @Transactional(readOnly = true)
  public List<SodExecutionRule> executionRules() {
    access.require(PERM_READ);
    return executionRules.findAll(org.springframework.data.domain.Sort.by("code"));
  }

  public SodExecutionRule setExecutionRuleActive(String code, boolean active, String reason) {
    access.require(PERM_ADMIN);
    if (reason == null || reason.isBlank()) {
      throw new BusinessException("REASON_REQUIRED");
    }
    SodExecutionRule rule = executionRules.findById(code).orElseThrow(() -> Errors.notFound("SodExecutionRule", code));
    boolean before = rule.isActive();
    rule.setActive(active);
    audit.record("platform", "SodExecutionRule", code, "UPDATE", Map.of("active", before),
        Map.of("active", active), reason, null);
    notifications.notifyRole("SECURITY_ADMIN", "SECURITY", "Règle SoD d'exécution modifiée",
        code + " → " + (active ? "active" : "inactive") + " : " + reason, "/admin/sod");
    return rule;
  }

  // ---- matrix administration ----

  @Transactional(readOnly = true)
  public List<SodRule> listRules() {
    access.require(PERM_READ);
    return rules.findAllByOrderByCode();
  }

  public SodRule saveRule(String code, String process, String description, String permissionA,
      String permissionB, String severity, boolean active) {
    access.require(PERM_ADMIN);
    if (!PermissionPatterns.isValidPattern(permissionA) || !PermissionPatterns.isValidPattern(permissionB)) {
      throw new BusinessException("INVALID_PERMISSION_PATTERN", permissionA + " / " + permissionB);
    }
    SodRule rule = rules.findByCode(code).orElse(null);
    if (rule == null) {
      rule = rules.save(new SodRule(code, process, description, permissionA, permissionB, severity));
      audit.record("platform", "SodRule", code, "CREATE", null,
          Map.of("a", permissionA, "b", permissionB, "severity", severity));
    } else {
      Map<String, Object> before = Map.of("a", rule.getPermissionA(), "b", rule.getPermissionB(),
          "severity", rule.getSeverity(), "active", rule.isActive());
      rule.update(description, permissionA, permissionB, severity, active);
      audit.record("platform", "SodRule", code, "UPDATE", before,
          Map.of("a", permissionA, "b", permissionB, "severity", severity, "active", active));
    }
    return rule;
  }

  // ---- overrides ----

  public SodOverride requestOverride(String username, String roleCode, Scope scope, String justification,
      LocalDate validTo, List<String> ruleCodes) {
    access.require("platform:assignment:create");
    if (justification == null || justification.trim().length() < 10) {
      throw new BusinessException("SOD_OVERRIDE_JUSTIFICATION_REQUIRED");
    }
    UserAccount user = accounts.findByUsername(username).orElseThrow(() -> Errors.notFound("User", username));
    AppRole role = roles.findByCode(roleCode).orElseThrow(() -> Errors.notFound("Role", roleCode));
    SodOverride override = overrides.save(new SodOverride(user.getId(), role.getId(), scope,
        String.join(",", ruleCodes), justification, actors.current(), validTo));
    audit.record("platform", "SodOverride", override.getId().toString(), "REQUEST", null,
        Map.of("user", username, "role", roleCode, "rules", ruleCodes), justification, null);
    notifications.notifyRole("SECURITY_ADMIN", "SECURITY", "Demande de dérogation SoD",
        username + " / " + roleCode + " : " + justification, "/admin/sod");
    return override;
  }

  public SodOverride decideOverride(UUID id, boolean approve, String comment) {
    access.require(PERM_VALIDATE);
    SodOverride override = overrides.findById(id).orElseThrow(() -> Errors.notFound("SodOverride", id));
    if (override.getStatus() != SodOverride.Status.PENDING) {
      throw Errors.conflict("SOD_OVERRIDE_NOT_PENDING", id);
    }
    assertDistinct("SOD_OVERRIDE_APPROVAL", override.getRequestedBy(), actors.current());
    override.decide(approve, actors.current());
    audit.record("platform", "SodOverride", id.toString(), approve ? "APPROVE" : "REJECT", null,
        Map.of("status", override.getStatus().name()), comment, null);
    return override;
  }

  @Transactional(readOnly = true)
  public List<SodOverride> listOverrides() {
    access.require(PERM_READ);
    return overrides.findAllByOrderByCreatedAtDesc();
  }

  /** Approved, unexpired override covering the requested assignment, if any. */
  @Transactional(readOnly = true)
  public java.util.Optional<SodOverride> approvedOverride(UUID userId, UUID roleId, Scope scope) {
    LocalDate today = LocalDate.now();
    return overrides.findByUserIdAndStatus(userId, SodOverride.Status.APPROVED).stream()
        .filter(o -> o.matches(userId, roleId, scope))
        .filter(o -> o.getValidTo() == null || !today.isAfter(o.getValidTo()))
        .findFirst();
  }
}
