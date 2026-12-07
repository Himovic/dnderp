package dz.dnd.erp.bi.internal;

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
class BiModuleConfig {

  @Bean
  ModuleSchema biSchema() {
    return new ModuleSchema("bi", 66);
  }

  @Bean
  PermissionCatalog biPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {
          {"kpi", "Paramétrage des indicateurs"},
          {"snapshot", "Historisation des indicateurs"},
          {"alert", "Alertes sur indicateurs"},
          {"export", "Exports contrôlés des indicateurs"},
          {"dashboard", "Tableaux de bord (administration)"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("bi", r[0], r[1]));
      }
      String[][] reads = {
          {"dg", "Tableau de bord direction générale"}, {"finance", "Tableau de bord finance"},
          {"sales", "Tableau de bord commercial"}, {"purchasing", "Tableau de bord achats"},
          {"wms", "Tableau de bord stocks et entrepôt"}, {"production", "Tableau de bord production"},
          {"quality", "Tableau de bord qualité"}, {"maintenance", "Tableau de bord maintenance"},
          {"hr", "Tableau de bord RH"}, {"dsi", "Tableau de bord DSI"},
          {"feed", "Connecteur BI (Power BI…)"}};
      for (String[] r : reads) {
        list.add(new PermissionDefinition("bi:" + r[0] + ":read", r[1]));
      }
      list.add(new PermissionDefinition("bi:confidential:admin", "Indicateurs confidentiels (paie…)"));
      list.add(new PermissionDefinition("bi:kpi:validate", "Validation du paramétrage des indicateurs"));
      list.add(new PermissionDefinition("bi:snapshot:validate", "Gel de l'historique mensuel des indicateurs"));
      return list;
    };
  }

  @Bean
  ConfigurationCatalog biConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of();
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("BI_ALERT_COMMENT_REQUIRED", ControlRules.Mode.BLOCK, null,
                "Acquittement d'une alerte KPI sans analyse (10 caractères minimum)"),
            new ControlRuleDefinition("BI_EXPORT_PURPOSE_REQUIRED", ControlRules.Mode.BLOCK, null,
                "Export d'un indicateur confidentiel sans motif"),
            new ControlRuleDefinition("BI_KPI_SLOW", ControlRules.Mode.WARN, new BigDecimal("2000"),
                "Durée de calcul d'un indicateur au-delà du seuil (ms)"));
      }
    };
  }
}
