package dz.dnd.erp.platform.api;

import java.util.Set;

/**
 * Authorisation decisions for the current user: role × permission × perimeter, with validity dates.
 * Business modules call {@link #require} before every protected operation.
 */
public interface AccessControl {

  boolean has(String permission);

  boolean has(String permission, Scope scope);

  /** Throws {@code ACCESS_DENIED} (HTTP 403) when the permission is missing. */
  void require(String permission);

  void require(String permission, Scope scope);

  boolean hasRole(String roleCode);

  /** Users currently holding the role (valid account and assignment). */
  Set<String> usersWithRole(String roleCode);

  /** Roles currently held by a user (valid account and assignment). */
  Set<String> rolesOf(String username);

  /** True if the user holds the permission on the perimeter (used for off-request checks). */
  boolean userHas(String username, String permission, Scope scope);
}
