package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.Scope;
import java.util.Set;

/** An effective grant: role permissions on a perimeter. */
public record Grant(String roleCode, Set<String> patterns, Scope scope) {

  public Grant {
    patterns = Set.copyOf(patterns);
  }

  public boolean grants(String permission) {
    return patterns.stream().anyMatch(p -> PermissionPatterns.matches(p, permission));
  }
}
