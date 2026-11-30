package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.api.PermissionDefinition;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class PlatformPermissions implements PermissionCatalog {

  @Override
  public List<PermissionDefinition> permissions() {
    List<PermissionDefinition> list = new ArrayList<>();
    String[][] resources = {
      {"organization", "Sociétés, sites, calendriers"}, {"user", "Utilisateurs"}, {"role", "Rôles"},
      {"assignment", "Affectations de rôles"}, {"sod", "Séparation des tâches"},
      {"accessreview", "Revue des droits"}, {"audit", "Journal d'audit"}, {"workflow", "Circuits de validation"},
      {"numbering", "Numérotation"}, {"parameter", "Paramètres et règles de contrôle"},
      {"dms", "GED"}, {"import", "Imports"}, {"export", "Exports"}, {"notification", "Notifications"},
      {"helpdesk", "Support ERP"}, {"console", "Console technique"}, {"transport", "Transport de paramétrage"},
      {"config", "Paramétrage général"}};
    for (String[] r : resources) {
      list.addAll(PermissionCatalog.crud("platform", r[0], r[1]));
    }
    return list;
  }
}
