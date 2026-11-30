package dz.dnd.erp.platform.internal.iam;

/**
 * Permission patterns {@code module:resource:action} where any segment may be {@code *}.
 */
public final class PermissionPatterns {

  private PermissionPatterns() {
  }

  /** True if {@code pattern} grants the concrete {@code permission}. */
  public static boolean matches(String pattern, String permission) {
    String[] p = pattern.split(":", -1);
    String[] c = permission.split(":", -1);
    if (p.length != 3 || c.length != 3) {
      return false;
    }
    for (int i = 0; i < 3; i++) {
      if (!"*".equals(p[i]) && !p[i].equals(c[i])) {
        return false;
      }
    }
    return true;
  }

  /** True if two patterns can grant at least one common permission (used by the SoD engine). */
  public static boolean overlaps(String a, String b) {
    String[] x = a.split(":", -1);
    String[] y = b.split(":", -1);
    if (x.length != 3 || y.length != 3) {
      return false;
    }
    for (int i = 0; i < 3; i++) {
      if (!"*".equals(x[i]) && !"*".equals(y[i]) && !x[i].equals(y[i])) {
        return false;
      }
    }
    return true;
  }

  public static boolean isValidPattern(String pattern) {
    return pattern != null
        && pattern.matches("(\\*|[a-z0-9]+):(\\*|[a-z0-9]+):(\\*|read|create|update|validate|admin)");
  }
}
