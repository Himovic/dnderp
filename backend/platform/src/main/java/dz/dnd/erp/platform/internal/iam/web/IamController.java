package dz.dnd.erp.platform.internal.iam.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Scope;
import dz.dnd.erp.platform.api.ScopeType;
import dz.dnd.erp.platform.internal.common.Pages;
import dz.dnd.erp.platform.internal.iam.AppRole;
import dz.dnd.erp.platform.internal.iam.AssignmentService;
import dz.dnd.erp.platform.internal.iam.AuthorizationService;
import dz.dnd.erp.platform.internal.iam.Permission;
import dz.dnd.erp.platform.internal.iam.RoleAssignment;
import dz.dnd.erp.platform.internal.iam.RoleService;
import dz.dnd.erp.platform.internal.iam.RoleService.RoleCommand;
import dz.dnd.erp.platform.internal.iam.SodService;
import dz.dnd.erp.platform.internal.iam.UserAccount;
import dz.dnd.erp.platform.internal.iam.UserService;
import dz.dnd.erp.platform.internal.iam.UserService.UserCommand;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "Platform - Users, roles and assignments")
class IamController {

  record UserDto(UUID id, String username, String displayName, String email, String managerUsername,
      LocalDate validFrom, LocalDate validTo, boolean active, String locale, Instant lastLoginAt) {
    static UserDto of(UserAccount u) {
      return new UserDto(u.getId(), u.getUsername(), u.getDisplayName(), u.getEmail(), u.getManagerUsername(),
          u.getValidFrom(), u.getValidTo(), u.isActive(), u.getLocale(), u.getLastLoginAt());
    }
  }

  record RoleDto(UUID id, String code, String labelFr, String labelAr, String labelEn, boolean systemRole,
      boolean mfaRequired, boolean active, Set<String> patterns) {
    static RoleDto of(AppRole r) {
      return new RoleDto(r.getId(), r.getCode(), r.getLabelFr(), r.getLabelAr(), r.getLabelEn(), r.isSystemRole(),
          r.isMfaRequired(), r.isActive(), new java.util.TreeSet<>(r.getPatterns()));
    }
  }

  record AssignmentDto(UUID id, String roleCode, ScopeType scopeType, String scopeValue, LocalDate validFrom,
      LocalDate validTo, UUID sodOverrideId) {
  }

  record AssignCommand(String roleCode, ScopeType scopeType, String scopeValue, LocalDate validFrom,
      LocalDate validTo) {
  }

  record AssignResponse(AssignmentDto assignment, List<SodService.Conflict> sodAlerts) {
  }

  record ReasonCommand(String reason) {
  }

  record PermissionDto(String code, String module, String description) {
  }

  record MyPermissions(String username, Set<String> roles, Set<String> patterns) {
  }

  private final UserService users;
  private final RoleService roles;
  private final AssignmentService assignments;
  private final AuthorizationService authorization;

  IamController(UserService users, RoleService roles, AssignmentService assignments,
      AuthorizationService authorization) {
    this.users = users;
    this.roles = roles;
    this.assignments = assignments;
    this.authorization = authorization;
  }

  @GetMapping("/me/permissions")
  @Operation(summary = "Roles and permission patterns of the current user (menus, buttons)")
  MyPermissions myPermissions() {
    return new MyPermissions(null, Set.of(), authorization.currentPatterns());
  }

  @GetMapping("/users")
  PageResponse<UserDto> users(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return PageResponse.of(users.search(q, Pages.of(page, size, Sort.by("username"))), UserDto::of);
  }

  @GetMapping("/users/{username}")
  UserDto user(@PathVariable String username) {
    return UserDto.of(users.get(username));
  }

  @PostMapping("/users")
  @ResponseStatus(HttpStatus.CREATED)
  UserDto createUser(@RequestBody UserCommand cmd) {
    return UserDto.of(users.create(cmd));
  }

  @PutMapping("/users/{username}")
  UserDto updateUser(@PathVariable String username, @RequestBody UserCommand cmd) {
    return UserDto.of(users.update(username, cmd));
  }

  @PostMapping("/users/{username}/deactivate")
  UserDto deactivate(@PathVariable String username, @RequestBody ReasonCommand cmd) {
    return UserDto.of(users.deactivate(username, cmd.reason()));
  }

  @GetMapping("/users/{username}/assignments")
  List<AssignmentDto> assignmentsOf(@PathVariable String username) {
    UserAccount user = users.get(username);
    Map<UUID, String> codes = roles.list().stream().collect(Collectors.toMap(AppRole::getId, AppRole::getCode));
    return assignments.assignmentsOf(user.getId()).stream()
        .map(a -> toDto(a, codes::get)).toList();
  }

  @PostMapping("/users/{username}/assignments")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Assign a role on a perimeter (SoD checked; blocking conflicts need an approved override)")
  AssignResponse assign(@PathVariable String username, @RequestBody AssignCommand cmd) {
    var result = assignments.assign(username, cmd.roleCode(), new Scope(cmd.scopeType(), cmd.scopeValue()),
        cmd.validFrom(), cmd.validTo());
    return new AssignResponse(toDto(result.assignment(), id -> cmd.roleCode()), result.alerts());
  }

  @GetMapping("/users/{username}/assignments/simulate")
  @Operation(summary = "SoD conflicts that assigning the role would raise")
  List<SodService.Conflict> simulate(@PathVariable String username, @RequestParam String roleCode,
      @RequestParam(defaultValue = "GLOBAL") ScopeType scopeType, @RequestParam(defaultValue = "*") String scopeValue) {
    return assignments.simulate(username, roleCode, new Scope(scopeType, scopeValue));
  }

  @DeleteMapping("/assignments/{id}")
  void revoke(@PathVariable UUID id, @RequestParam String reason) {
    assignments.revoke(id, reason);
  }

  @GetMapping("/roles")
  List<RoleDto> roles() {
    return roles.list().stream().map(RoleDto::of).toList();
  }

  @PostMapping("/roles")
  @ResponseStatus(HttpStatus.CREATED)
  RoleDto createRole(@RequestBody RoleCommand cmd) {
    return RoleDto.of(roles.create(cmd));
  }

  @PutMapping("/roles/{code}")
  RoleDto updateRole(@PathVariable String code, @RequestBody RoleCommand cmd) {
    return RoleDto.of(roles.update(code, cmd));
  }

  @GetMapping("/permissions")
  List<PermissionDto> permissions() {
    return roles.catalogue().stream()
        .map((Permission p) -> new PermissionDto(p.getCode(), p.getModule(), p.getDescription())).toList();
  }

  private static AssignmentDto toDto(RoleAssignment a, Function<UUID, String> roleCode) {
    return new AssignmentDto(a.getId(), roleCode.apply(a.getRoleId()), a.scope().type(), a.scope().value(),
        a.getValidFrom(), a.getValidTo(), a.getSodOverrideId());
  }
}
