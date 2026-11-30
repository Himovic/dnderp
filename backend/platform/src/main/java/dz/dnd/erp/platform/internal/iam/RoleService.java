package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.internal.common.Errors;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Unlimited, parameterisable roles. */
@Service
@Transactional
public class RoleService {

  private final AppRoleRepository roles;
  private final PermissionRepository permissions;
  private final AccessControl access;
  private final AuditTrail audit;

  RoleService(AppRoleRepository roles, PermissionRepository permissions, AccessControl access, AuditTrail audit) {
    this.roles = roles;
    this.permissions = permissions;
    this.access = access;
    this.audit = audit;
  }

  public record RoleCommand(String code, String labelFr, String labelAr, String labelEn, Boolean mfaRequired,
      Boolean active, Set<String> patterns) {
  }

  @Transactional(readOnly = true)
  public List<AppRole> list() {
    access.require("platform:role:read");
    return roles.findAllByOrderByCode();
  }

  @Transactional(readOnly = true)
  public List<Permission> catalogue() {
    access.require("platform:role:read");
    return permissions.findAllByOrderByCode();
  }

  public AppRole create(RoleCommand cmd) {
    access.require("platform:role:create");
    if (cmd.code() == null || !cmd.code().matches("[A-Z][A-Z0-9_]{1,79}")) {
      throw new BusinessException("INVALID_CODE", cmd.code());
    }
    if (roles.findByCode(cmd.code()).isPresent()) {
      throw Errors.conflict("DUPLICATE_CODE", cmd.code());
    }
    AppRole role = new AppRole(cmd.code(), cmd.labelFr(), cmd.labelAr(), cmd.labelEn());
    apply(role, cmd);
    roles.save(role);
    audit.record("platform", "AppRole", role.getCode(), "CREATE", null, snapshot(role));
    return role;
  }

  public AppRole update(String code, RoleCommand cmd) {
    access.require("platform:role:update");
    AppRole role = roles.findByCode(code).orElseThrow(() -> Errors.notFound("Role", code));
    Map<String, Object> before = snapshot(role);
    apply(role, cmd);
    audit.record("platform", "AppRole", role.getCode(), "UPDATE", before, snapshot(role));
    return role;
  }

  private static void apply(AppRole role, RoleCommand cmd) {
    Set<String> patterns = cmd.patterns() == null ? Set.of() : cmd.patterns();
    for (String p : patterns) {
      if (!PermissionPatterns.isValidPattern(p)) {
        throw new BusinessException("INVALID_PERMISSION_PATTERN", p);
      }
    }
    role.update(cmd.labelFr(), cmd.labelAr(), cmd.labelEn(), Boolean.TRUE.equals(cmd.mfaRequired()),
        cmd.active() == null || cmd.active(), patterns);
  }

  private static Map<String, Object> snapshot(AppRole r) {
    return Map.of("labelFr", String.valueOf(r.getLabelFr()), "patterns", new java.util.TreeSet<>(r.getPatterns()),
        "active", r.isActive(), "mfaRequired", r.isMfaRequired());
  }
}
