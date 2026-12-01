package dz.dnd.erp.warehouse.internal;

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
class WarehouseModuleConfig {

  @Bean
  ModuleSchema warehouseSchema() {
    return new ModuleSchema("warehouse", 46);
  }

  @Bean
  PermissionCatalog warehousePermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {{"config", "Paramétrage entrepôt"}, {"putaway", "Règles de rangement"},
        {"task", "Tâches d’entrepôt"}, {"picking", "Préparation de commandes"}, {"shipping", "Contrôle et expédition"},
        {"label", "Étiquettes logistiques GS1"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("warehouse", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog warehouseConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("warehouse.gs1-company-prefix", "STRING", "6130000",
                "Préfixe entreprise GS1 (SSCC) — 613 = GS1 Algérie"),
            new ParameterDefinition("warehouse.sscc-extension", "STRING", "3", "Chiffre d’extension SSCC"),
            new ParameterDefinition("warehouse.goods-issue-account", "STRING", "600",
                "Compte de charge des sorties expédiées (coût des marchandises)"),
            new ParameterDefinition("warehouse.weight-tolerance-pct", "DECIMAL", "0.5",
                "Écart de poids toléré au contrôle final (%)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("WMS_WRONG_LOT", ControlRules.Mode.BLOCK, null,
                "Préparation : lot scanné différent du lot alloué (FEFO)"),
            new ControlRuleDefinition("WMS_CONTROL_MISMATCH", ControlRules.Mode.BLOCK, null,
                "Contrôle final : quantité ou poids différent de la préparation"),
            new ControlRuleDefinition("WMS_TEMPERATURE_CLASS", ControlRules.Mode.BLOCK, null,
                "Rangement dans une zone de température incompatible avec l’article"));
      }
    };
  }
}
