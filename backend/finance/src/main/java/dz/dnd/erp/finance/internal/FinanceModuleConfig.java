package dz.dnd.erp.finance.internal;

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
class FinanceModuleConfig {

  @Bean
  ModuleSchema financeSchema() {
    return new ModuleSchema("finance", 20);
  }

  @Bean
  PermissionCatalog financePermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {{"config", "Paramétrage comptable"}, {"account", "Plan comptable"},
        {"journal", "Écritures"}, {"analytic", "Analytique"}, {"report", "États financiers"},
        {"closing", "Périodes et clôtures"}, {"lettering", "Lettrage"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("finance", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog financeConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("finance.lettering.tolerance", "DECIMAL", "0",
                "Écart maximal accepté au lettrage (DZD)"),
            new ParameterDefinition("finance.aging.buckets", "STRING", "30,60,90,120",
                "Tranches de la balance âgée (jours de retard)"),
            new ParameterDefinition("finance.analytic.default-axis", "STRING", "CC",
                "Axe analytique obligatoire des comptes marqués « analytique requise »"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("FIN_PAYMENT_TERM_EXCEEDED", ControlRules.Mode.BLOCK, new BigDecimal("365"),
                "Échéancier : délai de paiement maximal (jours) entre l’écriture et l’échéance"),
            new ControlRuleDefinition("CLOSING_FIN_NO_DRAFT_ENTRIES", ControlRules.Mode.BLOCK, null,
                "Clôture : aucune écriture en brouillon sur la période"),
            new ControlRuleDefinition("CLOSING_FIN_BALANCED", ControlRules.Mode.BLOCK, null,
                "Clôture : écritures validées équilibrées"),
            new ControlRuleDefinition("CLOSING_FIN_AUXILIARY_EQUALS_GENERAL", ControlRules.Mode.BLOCK, null,
                "Clôture : auxiliaires égaux au général (tiers renseigné)"),
            new ControlRuleDefinition("CLOSING_FIN_SUSPENSE_ACCOUNT_ZERO", ControlRules.Mode.BLOCK, null,
                "Clôture : compte d’attente 471 soldé"),
            new ControlRuleDefinition("CLOSING_FIN_ACCRUALS_REVIEWED", ControlRules.Mode.WARN, null,
                "Clôture : factures non parvenues revues (information)"),
            new ControlRuleDefinition("CLOSING_FIN_NUMBERING_CONTINUOUS", ControlRules.Mode.BLOCK, null,
                "Clôture : numérotation continue des écritures par journal et exercice"));
      }
    };
  }
}
