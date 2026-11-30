package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.Scope;
import dz.dnd.erp.platform.internal.common.Errors;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Role assignments with SoD control at assignment time. */
@Service
@Transactional
public class AssignmentService {

  static final String PERM_CREATE = "platform:assignment:create";
  static final String PERM_UPDATE = "platform:assignment:update";

  /** Result of an assignment: the assignment and the non-blocking (ALERT) conflicts raised. */
  public record AssignmentResult(RoleAssignment assignment, List<SodService.Conflict> alerts) {
    public AssignmentResult {
      alerts = List.copyOf(alerts);
    }
  }

  private final UserAccountRepository accounts;
  private final AppRoleRepository roles;
  private final RoleAssignmentRepository assignments;
  private final AuthorizationService authorization;
  private final SodService sod;
  private final AccessControl access;
  private final AuditTrail audit;
  private final Notifications notifications;

  AssignmentService(UserAccountRepository accounts, AppRoleRepository roles, RoleAssignmentRepository assignments,
      AuthorizationService authorization, SodService sod, AccessControl access, AuditTrail audit,
      @Lazy Notifications notifications) {
    this.accounts = accounts;
    this.roles = roles;
    this.assignments = assignments;
    this.authorization = authorization;
    this.sod = sod;
    this.access = access;
    this.audit = audit;
    this.notifications = notifications;
  }

  /** Assigns a role (requires {@code platform:assignment:create}). */
  public AssignmentResult assign(String username, String roleCode, Scope scope, LocalDate validFrom,
      LocalDate validTo) {
    access.require(PERM_CREATE);
    AssignmentResult result = assignWithoutPermissionCheck(username, roleCode, scope, validFrom, validTo, null);
    authorization.evictCurrent();
    return result;
  }

  /** Simulates an assignment: returns the conflicts it would raise. */
  @Transactional(readOnly = true)
  public List<SodService.Conflict> simulate(String username, String roleCode, Scope scope) {
    access.require("platform:sod:read");
    UserAccount user = accounts.findByUsername(username).orElseThrow(() -> Errors.notFound("User", username));
    AppRole role = roles.findByCode(roleCode).orElseThrow(() -> Errors.notFound("Role", roleCode));
    return sod.analyse(grantsWith(user, role, scope));
  }

  /**
   * Assigns unless a blocking SoD conflict exists (returns empty in that case, without marking the
   * surrounding transaction for rollback). Used by just-in-time provisioning.
   */
  java.util.Optional<AssignmentResult> assignIfAllowed(String username, String roleCode, Scope scope,
      String reason) {
    UserAccount user = accounts.findByUsername(username).orElseThrow(() -> Errors.notFound("User", username));
    AppRole role = roles.findByCode(roleCode).orElseThrow(() -> Errors.notFound("Role", roleCode));
    boolean blocked = !role.isActive() || sod.analyse(grantsWith(user, role, scope)).stream()
        .anyMatch(SodService.Conflict::blocking);
    if (blocked && sod.approvedOverride(user.getId(), role.getId(), scope).isEmpty()) {
      return java.util.Optional.empty();
    }
    return java.util.Optional.of(assignWithoutPermissionCheck(username, roleCode, scope, null, null, reason));
  }

  /** Used by JIT provisioning (system actor). */
  AssignmentResult assignWithoutPermissionCheck(String username, String roleCode, Scope scope,
      LocalDate validFrom, LocalDate validTo, String reason) {
    UserAccount user = accounts.findByUsername(username).orElseThrow(() -> Errors.notFound("User", username));
    AppRole role = roles.findByCode(roleCode).orElseThrow(() -> Errors.notFound("Role", roleCode));
    if (!role.isActive()) {
      throw new BusinessException("ROLE_INACTIVE", roleCode);
    }
    List<SodService.Conflict> conflicts = sod.analyse(grantsWith(user, role, scope));
    List<SodService.Conflict> blocking = conflicts.stream().filter(SodService.Conflict::blocking).toList();
    UUID overrideId = null;
    if (!blocking.isEmpty()) {
      SodOverride override = sod.approvedOverride(user.getId(), role.getId(), scope).orElseThrow(() ->
          new BusinessException(HttpStatus.CONFLICT, "SOD_CONFLICT",
              blocking.stream().map(SodService.Conflict::ruleCode).collect(Collectors.joining(", "))));
      override.consume();
      overrideId = override.getId();
    }
    RoleAssignment assignment = assignments.save(new RoleAssignment(user.getId(), role.getId(), scope,
        validFrom, validTo, overrideId));
    List<SodService.Conflict> alerts = conflicts.stream().filter(c -> !c.blocking()).toList();
    audit.record("platform", "RoleAssignment", assignment.getId().toString(), "CREATE", null,
        Map.of("user", username, "role", roleCode, "scope", scope.type() + "/" + scope.value(),
            "validFrom", String.valueOf(assignment.getValidFrom()), "validTo", String.valueOf(validTo),
            "sodAlerts", alerts.stream().map(SodService.Conflict::ruleCode).toList(),
            "sodOverride", String.valueOf(overrideId)),
        reason, null);
    if (!alerts.isEmpty() || overrideId != null) {
      notifications.notifyRole("SECURITY_ADMIN", "SECURITY", "Affectation de rôle avec conflit SoD",
          username + " / " + roleCode + " : " + conflicts.stream().map(SodService.Conflict::ruleCode)
              .collect(Collectors.joining(", ")), "/admin/users/" + username);
    }
    return new AssignmentResult(assignment, alerts);
  }

  public RoleAssignment revoke(UUID assignmentId, String reason) {
    access.require(PERM_UPDATE);
    RoleAssignment assignment = assignments.findById(assignmentId)
        .orElseThrow(() -> Errors.notFound("RoleAssignment", assignmentId));
    revokeInternal(assignment, reason);
    authorization.evictCurrent();
    return assignment;
  }

  void revokeInternal(RoleAssignment assignment, String reason) {
    if (reason == null || reason.isBlank()) {
      throw new BusinessException("REASON_REQUIRED");
    }
    assignment.revoke(reason);
    audit.record("platform", "RoleAssignment", assignment.getId().toString(), "REVOKE",
        Map.of("revoked", false), Map.of("revoked", true), reason, null);
  }

  /** Grants the user would hold with the extra role. */
  List<Grant> grantsWith(UserAccount user, AppRole role, Scope scope) {
    List<Grant> grants = new ArrayList<>(authorization.grantsOf(user.getUsername(), LocalDate.now()));
    grants.add(new Grant(role.getCode(), role.getPatterns(), scope));
    return grants;
  }

  @Transactional(readOnly = true)
  public List<RoleAssignment> assignmentsOf(UUID userId) {
    access.require("platform:assignment:read");
    return assignments.findByUserIdAndRevokedFalse(userId);
  }
}
