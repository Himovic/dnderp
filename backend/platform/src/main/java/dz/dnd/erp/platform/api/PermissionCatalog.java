package dz.dnd.erp.platform.api;

import java.util.List;

/** SPI: every module publishes the permissions it checks; they are synchronised at start-up. */
public interface PermissionCatalog {

  List<PermissionDefinition> permissions();

  static List<PermissionDefinition> crud(String module, String resource, String label) {
    return List.of(
        new PermissionDefinition(module + ":" + resource + ":read", label + " — lecture"),
        new PermissionDefinition(module + ":" + resource + ":create", label + " — création"),
        new PermissionDefinition(module + ":" + resource + ":update", label + " — modification"),
        new PermissionDefinition(module + ":" + resource + ":validate", label + " — validation"),
        new PermissionDefinition(module + ":" + resource + ":admin", label + " — administration"));
  }
}
