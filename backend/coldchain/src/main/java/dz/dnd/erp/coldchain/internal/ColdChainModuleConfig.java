package dz.dnd.erp.coldchain.internal;

import dz.dnd.erp.platform.api.ConfigurationCatalog;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.api.PermissionDefinition;
import dz.dnd.erp.platform.persistence.ModuleSchema;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ColdChainModuleConfig {

  @Bean
  ModuleSchema coldchainSchema() {
    return new ModuleSchema("coldchain", 61);
  }

  @Bean
  PermissionCatalog coldchainPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {
          {"config", "Paramétrage chaîne du froid"},
          {"sensor", "Capteurs de température"},
          {"reading", "Relevés de température"},
          {"excursion", "Excursions de température"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("coldchain", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog coldchainConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(new ParameterDefinition("coldchain.excursion-tolerance-minutes", "INTEGER", "30",
            "Durée hors plage tolérée avant confirmation d’une excursion (minutes)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(new ControlRuleDefinition("COLD_EXCURSION_AUTO_BLOCK", ControlRules.Mode.BLOCK, null,
            "Excursion confirmée : blocage automatique des lots stockés sous le capteur (BLOCK) ou alerte seule"));
      }
    };
  }
}
