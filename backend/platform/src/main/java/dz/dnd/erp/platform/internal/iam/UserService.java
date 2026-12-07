package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.CurrentUser;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.Scope;
import dz.dnd.erp.platform.internal.common.Errors;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** ERP user accounts and just-in-time provisioning from the SSO identity. */
@Service
@Transactional
public class UserService {

  private static final Logger LOG = LoggerFactory.getLogger(UserService.class);

  private final UserAccountRepository accounts;
  private final AppRoleRepository roles;
  private final RoleAssignmentRepository assignments;
  private final AssignmentService assignmentService;
  private final AccessControl access;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final AuthorizationService authorization;
  private final JdbcTemplate jdbc;

  UserService(UserAccountRepository accounts, AppRoleRepository roles, RoleAssignmentRepository assignments,
      AssignmentService assignmentService, AccessControl access, AuditTrail audit,
      @Lazy Notifications notifications, AuthorizationService authorization, JdbcTemplate jdbc) {
    this.accounts = accounts;
    this.roles = roles;
    this.assignments = assignments;
    this.assignmentService = assignmentService;
    this.access = access;
    this.audit = audit;
    this.notifications = notifications;
    this.authorization = authorization;
    this.jdbc = jdbc;
  }

  public record UserCommand(String username, String displayName, String email, String managerUsername,
      LocalDate validFrom, LocalDate validTo, Boolean active, String locale) {
  }

  /**
   * First login: creates the account and imports the Keycloak realm roles that exist in the ERP,
   * each one through the SoD control (a conflicting role is not imported and security is notified).
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void provision(CurrentUser user) {
    Optional<UserAccount> existing = accounts.findByUsername(user.username());
    if (existing.isEmpty()) {
      // Parallel first requests of a new user: the first one provisions (account and roles), the others
      // wait for its commit and then see the account.
      jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtext(?))", "provision:" + user.username());
      existing = accounts.findByUsername(user.username());
    }
    if (existing.isPresent()) {
      UserAccount account = existing.get();
      Instant now = Instant.now();
      Instant stale = now.minus(Duration.ofMinutes(15));
      if (account.getLastLoginAt() == null || account.getLastLoginAt().isBefore(stale)) {
        // Conditional update outside the entity version: parallel requests of the same user must not fail
        // with an optimistic locking conflict on a technical timestamp (the first one wins, the others no-op).
        jdbc.update("UPDATE platform.user_account SET subject = ?, last_login_at = ? WHERE id = ? AND "
            + "(last_login_at IS NULL OR last_login_at < ?)", user.subject(), Timestamp.from(now), account.getId(),
            Timestamp.from(stale));
      }
      return;
    }
    UserAccount account = new UserAccount(user.username(), user.displayName(), user.email());
    account.loggedIn(user.subject(), Instant.now());
    accounts.saveAndFlush(account);
    audit.record("platform", "UserAccount", account.getId().toString(), "PROVISION", null,
        Map.of("username", user.username(), "tokenRoles", user.roles()), "First SSO login", null);
    for (String roleCode : user.roles()) {
      if (roles.findByCode(roleCode).isEmpty()) {
        continue;
      }
      if (assignmentService.assignIfAllowed(user.username(), roleCode, Scope.GLOBAL,
          "Imported from SSO at first login").isEmpty()) {
        LOG.warn("Role {} not imported for {}: SoD conflict", roleCode, user.username());
        notifications.notifyRole("SECURITY_ADMIN", "SECURITY", "Rôle SSO non importé",
            user.username() + " / " + roleCode + " : SOD_CONFLICT", "/admin/users/" + user.username());
      }
    }
  }

  @Transactional(readOnly = true)
  public Page<UserAccount> search(String q, Pageable pageable) {
    access.require("platform:user:read");
    return accounts.search(q == null ? "" : q, pageable);
  }

  @Transactional(readOnly = true)
  public UserAccount get(String username) {
    access.require("platform:user:read");
    return accounts.findByUsername(username).orElseThrow(() -> Errors.notFound("User", username));
  }

  public UserAccount create(UserCommand cmd) {
    access.require("platform:user:create");
    if (accounts.findByUsername(cmd.username()).isPresent()) {
      throw Errors.conflict("DUPLICATE_CODE", cmd.username());
    }
    UserAccount account = new UserAccount(cmd.username(), cmd.displayName(), cmd.email());
    account.update(cmd.displayName(), cmd.email(), cmd.managerUsername(), cmd.validFrom(), cmd.validTo(),
        cmd.active() == null || cmd.active(), cmd.locale());
    accounts.save(account);
    audit.record("platform", "UserAccount", account.getId().toString(), "CREATE", null, snapshot(account),
        null, null);
    return account;
  }

  public UserAccount update(String username, UserCommand cmd) {
    access.require("platform:user:update");
    UserAccount account = accounts.findByUsername(username).orElseThrow(() -> Errors.notFound("User", username));
    Map<String, Object> before = snapshot(account);
    account.update(cmd.displayName(), cmd.email(), cmd.managerUsername(), cmd.validFrom(), cmd.validTo(),
        cmd.active() == null || cmd.active(), cmd.locale());
    audit.record("platform", "UserAccount", account.getId().toString(), "UPDATE", before, snapshot(account),
        null, null);
    authorization.evictCurrent();
    return account;
  }

  /** Disables the account and revokes every assignment (only the IT security function may do it). */
  public UserAccount deactivate(String username, String reason) {
    access.require("platform:user:admin");
    UserAccount account = accounts.findByUsername(username).orElseThrow(() -> Errors.notFound("User", username));
    Map<String, Object> before = snapshot(account);
    account.deactivate(LocalDate.now());
    for (RoleAssignment a : assignments.findByUserIdAndRevokedFalse(account.getId())) {
      assignmentService.revokeInternal(a, reason);
    }
    audit.record("platform", "UserAccount", account.getId().toString(), "DEACTIVATE", before, snapshot(account),
        reason, null);
    authorization.evictCurrent();
    return account;
  }

  private static Map<String, Object> snapshot(UserAccount u) {
    return Map.of("displayName", String.valueOf(u.getDisplayName()), "email", String.valueOf(u.getEmail()),
        "manager", String.valueOf(u.getManagerUsername()), "validFrom", String.valueOf(u.getValidFrom()),
        "validTo", String.valueOf(u.getValidTo()), "active", u.isActive());
  }
}
