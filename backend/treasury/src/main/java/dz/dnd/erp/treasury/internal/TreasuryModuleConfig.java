package dz.dnd.erp.treasury.internal;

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
class TreasuryModuleConfig {

  @Bean
  ModuleSchema treasurySchema() {
    return new ModuleSchema("treasury", 30);
  }

  @Bean
  PermissionCatalog treasuryPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {{"config", "Paramétrage trésorerie"}, {"account", "Comptes bancaires"},
        {"mandate", "Pouvoirs de signature"}, {"statement", "Relevés bancaires"},
        {"reconciliation", "Rapprochement bancaire"}, {"payment", "Ordres de virement"},
        {"instrument", "Chèques et effets"}, {"cash", "Caisses"}, {"forecast", "Prévisions de trésorerie"},
        {"receipt", "Encaissements"}, {"transfer", "Virements de salaires"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("treasury", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog treasuryConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("treasury.reconciliation.days", "INTEGER", "3",
                "Tolérance en jours du rapprochement automatique (date opération ± N jours)"),
            new ParameterDefinition("treasury.rib.recent-change-days", "INTEGER", "30",
                "Un RIB modifié depuis moins de N jours déclenche le contrôle TRS_RIB_RECENT_CHANGE"),
            new ParameterDefinition("treasury.payable-accounts", "STRING", "401,404",
                "Comptes fournisseurs payables proposés au règlement (préfixes)"),
            new ParameterDefinition("treasury.closing.reconciliation-blocking", "BOOLEAN", "true",
                "Les opérations bancaires non rapprochées bloquent la clôture de la période"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(new ControlRuleDefinition("TRS_RIB_RECENT_CHANGE", ControlRules.Mode.WARN, null,
            "Paiement vers un RIB récemment modifié (anti-fraude)"));
      }
    };
  }
}
