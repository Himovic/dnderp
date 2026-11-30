package dz.dnd.erp.budget.internal;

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
class BudgetModuleConfig {

  @Bean
  ModuleSchema budgetSchema() {
    return new ModuleSchema("budget", 36);
  }

  @Bean
  PermissionCatalog budgetPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {{"config", "Paramétrage budgétaire"}, {"version", "Versions budgétaires"},
        {"override", "Dépassements budgétaires"}, {"report", "Suivi budgétaire"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("budget", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog budgetConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("budget.control.horizon", "STRING", "YEAR",
                "Horizon du contrôle budgétaire : YEAR (budget annuel) ou YTD (cumul à fin de mois)"),
            new ParameterDefinition("budget.control.require-line", "BOOLEAN", "true",
                "Un engagement sans ligne budgétaire est traité comme un dépassement"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(new ControlRuleDefinition("BUDGET_EXCEEDED", ControlRules.Mode.BLOCK, null,
            "Engagement au-delà du disponible budgétaire (sauf dépassement autorisé)"));
      }
    };
  }
}
