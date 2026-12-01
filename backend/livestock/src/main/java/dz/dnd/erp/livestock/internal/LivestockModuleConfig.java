package dz.dnd.erp.livestock.internal;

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
class LivestockModuleConfig {

  @Bean
  ModuleSchema livestockSchema() {
    return new ModuleSchema("livestock", 57);
  }

  @Bean
  PermissionCatalog livestockPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {
          {"config", "Paramétrage bétail (parcs)"},
          {"animal", "Animaux"},
          {"purchase", "Achats de vif"},
          {"inspection", "Inspections vétérinaires"},
          {"slaughter", "Abattage"},
          {"sale", "Ventes de vif"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("livestock", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog livestockConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("livestock.account", "STRING", "37", "Compte de stock du cheptel (bétail vif)"),
            new ParameterDefinition("livestock.carcass-stock-account", "STRING", "31", "Compte de stock des carcasses"),
            new ParameterDefinition("livestock.loss-account", "STRING", "658", "Compte des pertes (mortalité)"),
            new ParameterDefinition("livestock.revenue-account", "STRING", "700", "Compte des ventes de vif"),
            new ParameterDefinition("livestock.cost-account", "STRING", "600", "Compte du coût du vif vendu"),
            new ParameterDefinition("livestock.sale-vat", "STRING", "TVA9", "Code TVA des ventes de vif"),
            new ParameterDefinition("livestock.ante-mortem-hours", "INTEGER", "24",
                "Délai de validité de l’inspection ante-mortem avant abattage (heures)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(new ControlRuleDefinition("LIV_ANTE_MORTEM_REQUIRED", ControlRules.Mode.BLOCK, null,
            "Abattage d’un animal sans inspection ante-mortem apte récente ou en délai d’attente"));
      }
    };
  }
}
