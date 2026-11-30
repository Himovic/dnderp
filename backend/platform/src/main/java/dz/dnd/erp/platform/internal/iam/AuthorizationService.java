package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUser;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.Scope;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * RBAC engine: effective grants = valid assignments of a valid account. Grants are cached for the
 * duration of an HTTP request.
 */
@Service
@Transactional(readOnly = true)
public class AuthorizationService implements AccessControl {

  private static final String CACHE_ATTR = AuthorizationService.class.getName() + ".grants";

  private final CurrentUserProvider users;
  private final UserAccountRepository accounts;
  private final RoleAssignmentRepository assignments;
  private final AppRoleRepository roles;

  AuthorizationService(CurrentUserProvider users, UserAccountRepository accounts,
      RoleAssignmentRepository assignments, AppRoleRepository roles) {
    this.users = users;
    this.accounts = accounts;
    this.assignments = assignments;
    this.roles = roles;
  }

  /** Effective grants of a user on a date (empty for unknown or inactive accounts). */
  public List<Grant> grantsOf(String username, LocalDate date) {
    Optional<UserAccount> account = accounts.findByUsername(username);
    if (account.isEmpty() || !account.get().isValidOn(date)) {
      return List.of();
    }
    Map<UUID, AppRole> roleById = roles.findAll().stream()
        .collect(Collectors.toMap(AppRole::getId, Function.identity()));
    List<Grant> grants = new ArrayList<>();
    for (RoleAssignment a : assignments.findByUserIdAndRevokedFalse(account.get().getId())) {
      AppRole role = roleById.get(a.getRoleId());
      if (role != null && role.isActive() && a.isValidOn(date)) {
        grants.add(new Grant(role.getCode(), role.getPatterns(), a.scope()));
      }
    }
    return grants;
  }

  @SuppressWarnings("unchecked")
  private List<Grant> currentGrants() {
    Optional<CurrentUser> user = users.current();
    if (user.isEmpty()) {
      return List.of();
    }
    String key = CACHE_ATTR + "." + user.get().username();
    RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
    if (attrs != null) {
      Object cached = attrs.getAttribute(key, RequestAttributes.SCOPE_REQUEST);
      if (cached != null) {
        return (List<Grant>) cached;
      }
    }
    List<Grant> grants = grantsOf(user.get().username(), LocalDate.now());
    if (attrs != null) {
      attrs.setAttribute(key, grants, RequestAttributes.SCOPE_REQUEST);
    }
    return grants;
  }

  /** Invalidates the request cache after an assignment change. */
  public void evictCurrent() {
    RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
    if (attrs != null) {
      for (String name : attrs.getAttributeNames(RequestAttributes.SCOPE_REQUEST)) {
        if (name.startsWith(CACHE_ATTR)) {
          attrs.removeAttribute(name, RequestAttributes.SCOPE_REQUEST);
        }
      }
    }
  }

  @Override
  public boolean has(String permission) {
    return currentGrants().stream().anyMatch(g -> g.grants(permission));
  }

  @Override
  public boolean has(String permission, Scope scope) {
    return currentGrants().stream().anyMatch(g -> g.grants(permission) && g.scope().covers(scope));
  }

  @Override
  public void require(String permission) {
    if (!has(permission)) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", permission);
    }
  }

  @Override
  public void require(String permission, Scope scope) {
    if (!has(permission, scope)) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", permission + " @ " + scope.type()
          + "/" + scope.value());
    }
  }

  @Override
  public boolean hasRole(String roleCode) {
    return currentGrants().stream().anyMatch(g -> g.roleCode().equals(roleCode));
  }

  /** Perimeters on which the current user holds the permission (for list filtering). */
  public Set<Scope> scopesFor(String permission) {
    return currentGrants().stream().filter(g -> g.grants(permission)).map(Grant::scope)
        .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  /** Patterns held by the current user (UI menus). */
  public Set<String> currentPatterns() {
    return currentGrants().stream().flatMap(g -> g.patterns().stream())
        .collect(Collectors.toCollection(java.util.TreeSet::new));
  }

  @Override
  public Set<String> usersWithRole(String roleCode) {
    LocalDate today = LocalDate.now();
    return roles.findByCode(roleCode).map(role -> assignments.findByRoleIdAndRevokedFalse(role.getId()).stream()
        .filter(a -> a.isValidOn(today))
        .map(a -> accounts.findById(a.getUserId()).orElse(null))
        .filter(u -> u != null && u.isValidOn(today))
        .map(UserAccount::getUsername)
        .collect(Collectors.toCollection(java.util.TreeSet::new)))
        .map(s -> (Set<String>) s).orElse(Set.of());
  }

  @Override
  public Set<String> rolesOf(String username) {
    return grantsOf(username, LocalDate.now()).stream().map(Grant::roleCode)
        .collect(Collectors.toCollection(java.util.TreeSet::new));
  }

  @Override
  public boolean userHas(String username, String permission, Scope scope) {
    return grantsOf(username, LocalDate.now()).stream()
        .anyMatch(g -> g.grants(permission) && g.scope().covers(scope));
  }
}
