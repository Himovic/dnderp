package dz.dnd.erp.expenses.internal;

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
class ExpensesModuleConfig {

  @Bean
  ModuleSchema expensesSchema() {
    return new ModuleSchema("expenses", 65);
  }

  @Bean
  PermissionCatalog expensesPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {
          {"config", "Paramétrage des notes de frais"},
          {"report", "Notes de frais"},
          {"control", "Contrôle comptable des notes de frais"},
          {"payment", "Remboursement des notes de frais"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("expenses", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog expensesConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("expenses.limits", "STRING", "MEAL:2500,HOTEL:12000,OTHER:5000",
                "Plafonds par catégorie et par ligne (DA)"),
            new ParameterDefinition("expenses.km-rate", "STRING", "20", "Indemnité kilométrique (DA/km)"),
            new ParameterDefinition("expenses.receipt-threshold", "STRING", "1000",
                "Montant au-delà duquel le justificatif est obligatoire (DA)"),
            new ParameterDefinition("expenses.accounts", "STRING",
                "MEAL:625,HOTEL:625,TRANSPORT:625,MILEAGE:625,OTHER:625", "Comptes de charge par catégorie"),
            new ParameterDefinition("expenses.bank-account", "STRING", "512", "Compte bancaire des remboursements"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("EXP_RECEIPT_REQUIRED", ControlRules.Mode.BLOCK, null,
                "Justificatif obligatoire au-delà du seuil"),
            new ControlRuleDefinition("EXP_POLICY_EXCEEDED", ControlRules.Mode.BLOCK, null,
                "Dépense au-delà du barème sans justification"));
      }
    };
  }
}
