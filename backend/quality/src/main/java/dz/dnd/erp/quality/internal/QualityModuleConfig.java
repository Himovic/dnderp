package dz.dnd.erp.quality.internal;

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
class QualityModuleConfig {

  @Bean
  ModuleSchema qualitySchema() {
    return new ModuleSchema("quality", 60);
  }

  @Bean
  PermissionCatalog qualityPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {
          {"config", "Paramétrage qualité"},
          {"instrument", "Instruments de mesure et étalonnage"},
          {"plan", "Plans de contrôle"},
          {"inspection", "Lots d’inspection et décisions d’usage"},
          {"sample", "Prélèvements"},
          {"result", "Résultats d’analyse"},
          {"derogation", "Dérogations"},
          {"nonconformity", "Non-conformités"},
          {"capa", "Actions correctives et préventives"},
          {"audit", "Audits"},
          {"haccp", "HACCP (CCP et surveillance)"},
          {"document", "Documents qualité"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("quality", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog qualityConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("quality.capa-effectiveness-months", "INTEGER", "3",
                "Délai (mois) avant la vérification d’efficacité d’une CAPA (PCI 6)"),
            new ParameterDefinition("quality.nc-cost-center", "STRING", "",
                "Centre de coût par défaut des rebuts décidés sur non-conformité (vide : choisi à la validation)"),
            new ParameterDefinition("quality.haccp-alert-factor", "STRING", "1.5",
                "Retard de surveillance d’un CCP (× fréquence) déclenchant une alerte"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("QUA_INSTRUMENT_CALIBRATION_OVERDUE", ControlRules.Mode.BLOCK, null,
                "PCI 0 : résultat refusé avec un instrument dont l’étalonnage est échu"),
            new ControlRuleDefinition("QUA_INSPECTION_NOT_ACCEPTED", ControlRules.Mode.BLOCK, null,
                "PCI 2 : libération d’un lot dont une inspection n’est pas acceptée"),
            new ControlRuleDefinition("QUA_NC_SCRAP_EXECUTIVE", ControlRules.Mode.BLOCK, new BigDecimal("5000000"),
                "PCI 4 : rebut sur non-conformité au-delà du seuil (DA) soumis à la Direction générale"),
            new ControlRuleDefinition("QUA_NC_CAPA_REQUIRED", ControlRules.Mode.BLOCK, null,
                "Clôture d’une non-conformité majeure ou critique sans CAPA"),
            new ControlRuleDefinition("QUA_HACCP_DEVIATION", ControlRules.Mode.WARN, null,
                "HACCP : valeur hors limite critique (non-conformité et alerte qualité)"));
      }
    };
  }
}
