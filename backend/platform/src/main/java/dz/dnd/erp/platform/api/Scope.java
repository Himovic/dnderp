package dz.dnd.erp.platform.api;

/** A perimeter value, e.g. {@code SITE / CORSO}. {@code GLOBAL / *} covers every perimeter. */
public record Scope(ScopeType type, String value) {

  public static final Scope GLOBAL = new Scope(ScopeType.GLOBAL, "*");

  public Scope {
    if (type == null) {
      type = ScopeType.GLOBAL;
    }
    value = value == null || value.isBlank() ? "*" : value;
  }

  public static Scope of(ScopeType type, Object value) {
    return new Scope(type, value == null ? "*" : value.toString());
  }

  /** True if an assignment on {@code this} perimeter grants access to {@code requested}. */
  public boolean covers(Scope requested) {
    if (type == ScopeType.GLOBAL) {
      return true;
    }
    return requested != null && type == requested.type()
        && ("*".equals(value) || value.equalsIgnoreCase(requested.value()));
  }
}
