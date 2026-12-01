package dz.dnd.erp.logistics.internal;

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
class LogisticsModuleConfig {

  @Bean
  ModuleSchema logisticsSchema() {
    return new ModuleSchema("logistics", 52);
  }

  @Bean
  PermissionCatalog logisticsPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      list.addAll(PermissionCatalog.crud("logistics", "config", "Paramétrage transport (flotte, chauffeurs)"));
      list.addAll(PermissionCatalog.crud("logistics", "trip", "Tournées de livraison"));
      list.addAll(PermissionCatalog.crud("logistics", "delivery", "Livraisons et émargements"));
      return list;
    };
  }

  @Bean
  ConfigurationCatalog logisticsConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of();
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(new ControlRuleDefinition("LOG_TEMPERATURE_EXCURSION", ControlRules.Mode.BLOCK, null,
            "Clôture d’une tournée avec rupture de la chaîne du froid non acquittée par la qualité"));
      }
    };
  }
}
