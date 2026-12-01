package dz.dnd.erp.production.internal;

import dz.dnd.erp.platform.api.ConfigurationCatalog;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.api.PermissionDefinition;
import dz.dnd.erp.platform.persistence.ModuleSchema;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ProductionModuleConfig {

  @Bean
  ModuleSchema productionSchema() {
    return new ModuleSchema("production", 55);
  }

  @Bean
  PermissionCatalog productionPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {
          {"config", "Paramétrage production"},
          {"bom", "Nomenclatures"},
          {"routing", "Gammes et postes"},
          {"order", "Ordres de fabrication"},
          {"subcontract", "Ordres de sous-traitance"},
          {"scale", "Balances connectées et pesées"},
          {"consumption", "Consommations"},
          {"declaration", "Déclarations de production"},
          {"costing", "Clôture et coûts de production"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("production", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog productionConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("production.wip-account", "STRING", "33", "Compte d’encours de production"),
            new ParameterDefinition("production.variance-account", "STRING", "603", "Compte des écarts de production"),
            new ParameterDefinition("production.stock-accounts", "STRING",
                "PRODUIT:355,SOUSPRODUIT:358,MATIERE:31,DEFAULT:355", "Compte de stock des produits par catégorie"),
            new ParameterDefinition("production.subcontract-accrual-account", "STRING", "408",
                "Compte des prestations de sous-traitance à recevoir (factures non parvenues)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("PRD_MISSING_COMPONENTS", ControlRules.Mode.BLOCK, null,
                "PCI 2 : lancement d’un OF avec des composants critiques manquants"),
            new ControlRuleDefinition("PRD_UNDECLARED_LOSS", ControlRules.Mode.BLOCK, new BigDecimal("2"),
                "PCI 4 : perte non déclarée (entrée − sorties − rebuts) au-delà du seuil (% du poids entré)"),
            new ControlRuleDefinition("PRD_SCALE_CALIBRATION_OVERDUE", ControlRules.Mode.BLOCK, null,
                "PCI 3 : pesée refusée sur une balance dont l’étalonnage est échu"),
            new ControlRuleDefinition("PRD_SCALE_READING_REQUIRED", ControlRules.Mode.OFF, null,
                "PCI 3 : poids saisi à la main refusé, pesée sur balance connectée obligatoire"));
      }
    };
  }
}
