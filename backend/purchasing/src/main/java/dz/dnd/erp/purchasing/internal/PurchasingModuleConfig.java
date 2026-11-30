package dz.dnd.erp.purchasing.internal;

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
class PurchasingModuleConfig {

  @Bean
  ModuleSchema purchasingSchema() {
    return new ModuleSchema("purchasing", 40);
  }

  @Bean
  PermissionCatalog purchasingPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {{"config", "Paramétrage achats"}, {"requisition", "Demandes d’achat"},
        {"rfq", "Consultations"}, {"contract", "Contrats fournisseurs"}, {"order", "Bons de commande"},
        {"receipt", "Réceptions"}, {"invoice", "Factures fournisseurs"}, {"evaluation", "Évaluation fournisseurs"},
        {"budget", "Visa budgétaire achats"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("purchasing", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog purchasingConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("purchasing.requisition.specifications-required", "BOOLEAN", "true",
                "PCI 0 : spécifications obligatoires sur chaque ligne de DA"),
            new ParameterDefinition("purchasing.budget-control", "BOOLEAN", "true",
                "PCI 1 : engagement budgétaire à l’approbation de la DA"),
            new ParameterDefinition("purchasing.quotes.min", "STRING", "0:1,100000:3",
                "PCI 2 : nombre minimal de devis par tranche de montant (montant:devis)"),
            new ParameterDefinition("purchasing.po.tolerance-pct", "DECIMAL", "5",
                "PCI 3 : dépassement toléré du BC par rapport à la DA approuvée (%)"),
            new ParameterDefinition("purchasing.receipt.max-delay-hours", "INTEGER", "24",
                "PCI 4 : délai maximal de saisie du BR après la livraison (heures)"),
            new ParameterDefinition("purchasing.receipt.quality-types", "STRING", "CARCASS,RAW_MATERIAL,CUT,LIVESTOCK",
                "Types d’articles réceptionnés en quarantaine qualité"),
            new ParameterDefinition("purchasing.receipt.over-tolerance-pct", "DECIMAL", "0",
                "Surlivraison acceptée par rapport à la quantité commandée (%)"),
            new ParameterDefinition("purchasing.price-variance-account", "STRING", "608",
                "Compte des écarts de prix sur achats"),
            new ParameterDefinition("purchasing.default-vat", "STRING", "TVA19", "Code TVA par défaut des achats"),
            new ParameterDefinition("purchasing.evaluation.weights", "STRING", "30,20,30,10,10",
                "Pondérations : délais, quantités, qualité, factures, note manuelle"),
            new ParameterDefinition("purchasing.evaluation.grades", "STRING", "A:85,B:70,C:50,D:0",
                "Classes de fournisseurs selon la note"),
            new ParameterDefinition("purchasing.alerts.invoice-due-days", "INTEGER", "7",
                "Alerte sur les factures échéant sous N jours sans BAP"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("PCI_P2P_2_MIN_QUOTES", ControlRules.Mode.BLOCK, null,
                "PCI 2 : nombre minimal de devis non atteint"),
            new ControlRuleDefinition("PCI_P2P_3_PO_EXCEEDS_REQUISITION", ControlRules.Mode.BLOCK, null,
                "PCI 3 : BC supérieur à la DA approuvée au-delà de la tolérance"),
            new ControlRuleDefinition("PCI_P2P_4_LATE_RECEIPT", ControlRules.Mode.WARN, null,
                "PCI 4 : BR saisi au-delà du délai"),
            new ControlRuleDefinition("PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED", ControlRules.Mode.BLOCK, BigDecimal.ONE,
                "PCI 5 : écart de prix BC / facture supérieur au seuil (%)"),
            new ControlRuleDefinition("PCI_P2P_5_QTY_NOT_RECEIVED", ControlRules.Mode.BLOCK, null,
                "PCI 5 : quantité facturée supérieure à la quantité reçue et acceptée"));
      }
    };
  }
}
