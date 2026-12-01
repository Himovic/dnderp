package dz.dnd.erp.planning.internal;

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
class PlanningModuleConfig {

  @Bean
  ModuleSchema planningSchema() {
    return new ModuleSchema("planning", 56);
  }

  @Bean
  PermissionCatalog planningPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      list.addAll(PermissionCatalog.crud("planning", "forecast", "Prévisions de ventes"));
      list.addAll(PermissionCatalog.crud("planning", "mrp", "Calcul des besoins (CBN)"));
      list.addAll(PermissionCatalog.crud("planning", "schedule", "Ordonnancement"));
      return list;
    };
  }

  @Bean
  ConfigurationCatalog planningConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(new ParameterDefinition("planning.forecast-max-age-days", "INTEGER", "45",
            "PCI 0 : ancienneté maximale d’une prévision utilisée par le CBN (jours)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("PLN_FORECAST_STALE", ControlRules.Mode.WARN, null,
                "PCI 0 : prévisions périmées utilisées par le CBN"),
            new ControlRuleDefinition("PLN_CAPACITY_EXCEEDED", ControlRules.Mode.BLOCK, null,
                "PCI 1 : plan validé au-delà de la capacité des postes sans dérogation motivée"));
      }
    };
  }
}
