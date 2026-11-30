package dz.dnd.erp.assets.internal;

import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.api.PermissionDefinition;
import dz.dnd.erp.platform.persistence.ModuleSchema;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class AssetsModuleConfig {

  @Bean
  ModuleSchema assetsSchema() {
    return new ModuleSchema("assets", 35);
  }

  @Bean
  PermissionCatalog assetsPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {{"config", "Paramétrage immobilisations"}, {"asset", "Fiches immobilisations"},
        {"depreciation", "Dotations aux amortissements"}, {"disposal", "Sorties d’immobilisations"},
        {"inventory", "Inventaire physique des immobilisations"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("assets", r[0], r[1]));
      }
      return list;
    };
  }
}
