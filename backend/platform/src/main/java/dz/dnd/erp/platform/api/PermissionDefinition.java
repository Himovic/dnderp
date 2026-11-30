package dz.dnd.erp.platform.api;

/** A permission code {@code module:resource:action} (action: read, create, update, validate, admin). */
public record PermissionDefinition(String code, String description) {

  public PermissionDefinition {
    if (code == null || !code.matches("[a-z0-9]+:[a-z0-9]+:(read|create|update|validate|admin)")) {
      throw new IllegalArgumentException("Invalid permission code: " + code);
    }
  }

  public String module() {
    return code.substring(0, code.indexOf(':'));
  }
}
