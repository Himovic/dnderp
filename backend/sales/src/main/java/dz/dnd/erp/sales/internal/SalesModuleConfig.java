package dz.dnd.erp.sales.internal;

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
class SalesModuleConfig {

  @Bean
  ModuleSchema salesSchema() {
    return new ModuleSchema("sales", 50);
  }

  @Bean
  PermissionCatalog salesPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {{"config", "Paramétrage commercial"}, {"pricelist", "Tarifs, remises et promotions"},
        {"quote", "Devis"}, {"order", "Commandes clients"}, {"discount", "Remises hors barème"},
        {"credit", "Encours et déblocage crédit"}, {"delivery", "Bons de livraison"}, {"invoice", "Factures clients"},
        {"creditnote", "Avoirs clients"}, {"collection", "Recouvrement et relances"},
        {"analysis", "Analyses des ventes"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("sales", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog salesConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("sales.default-cost-center", "STRING", "", "Centre de coût par défaut des ventes"),
            new ParameterDefinition("sales.default-vat", "STRING", "TVA19", "Code TVA par défaut des ventes"),
            new ParameterDefinition("sales.shipping-dock", "STRING", "QUAI-01", "Quai d’expédition (code emplacement)"),
            new ParameterDefinition("sales.revenue-accounts", "STRING",
                "PRODUIT:701,SOUSPRODUIT:703,EMBALLAGE:708,DEFAULT:700",
                "Compte de ventes par catégorie comptable d’article"),
            new ParameterDefinition("sales.credit.overdue-tolerance-days", "INTEGER", "0",
                "PCI 1 : retard toléré sur les échéances avant blocage (jours)"),
            new ParameterDefinition("sales.credit.zero-limit-blocks", "BOOLEAN", "false",
                "PCI 1 : un plafond de crédit nul bloque toute commande"),
            new ParameterDefinition("sales.pod.document-required", "BOOLEAN", "true",
                "PCI 4 : le scan du BL émargé est obligatoire"),
            new ParameterDefinition("sales.invoice.all-deliveries-signed", "BOOLEAN", "false",
                "PCI 4 : refuser la facture tant qu’un BL de la commande n’est pas émargé"),
            new ParameterDefinition("sales.dunning.preventive-days", "INTEGER", "3",
                "PCI 6 : relance préventive N jours avant l’échéance"),
            new ParameterDefinition("sales.dunning.levels", "STRING", "1,15,30",
                "PCI 6 : niveaux de relance curative (jours de retard)"),
            new ParameterDefinition("sales.analysis.low-margin-pct", "DECIMAL", "8",
                "Analyse des ventes : taux de marge sous lequel une ligne est signalée (%)"),
            new ParameterDefinition("sales.analysis.reconciliation-tolerance", "DECIMAL", "1",
                "Analyse des ventes : écart toléré avec le chiffre d’affaires comptabilisé (DZD)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("O2C_PCI_0_PRICE_OVERRIDE", ControlRules.Mode.BLOCK, null,
                "PCI 0 : prix saisi différent du tarif en vigueur"),
            new ControlRuleDefinition("O2C_PCI_0_DISCOUNT_ABOVE_GRID", ControlRules.Mode.BLOCK, null,
                "PCI 0 : remise hors barème soumise à la Direction commerciale"),
            new ControlRuleDefinition("O2C_PCI_1_CREDIT_LIMIT", ControlRules.Mode.BLOCK, null,
                "PCI 1 : encours supérieur au plafond de crédit (blocage de la commande)"),
            new ControlRuleDefinition("O2C_PCI_1_OVERDUE", ControlRules.Mode.BLOCK, null,
                "PCI 1 : factures échues impayées (blocage de la commande)"),
            new ControlRuleDefinition("O2C_PCI_4_POD_REQUIRED", ControlRules.Mode.BLOCK, null,
                "PCI 4 : facturation sans BL émargé"),
            new ControlRuleDefinition("O2C_PCI_5_CUSTOMER_ID", ControlRules.Mode.BLOCK, null,
                "PCI 5 : RC et NIF du client obligatoires sur la facture"),
            new ControlRuleDefinition("SAL_ANALYSIS_RECONCILED", ControlRules.Mode.BLOCK, null,
                "Une analyse des ventes non rapprochée de la comptabilité ne peut pas être figée"));
      }
    };
  }
}
