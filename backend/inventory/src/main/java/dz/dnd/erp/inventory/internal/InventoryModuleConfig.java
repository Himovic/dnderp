package dz.dnd.erp.inventory.internal;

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
class InventoryModuleConfig {

  @Bean
  ModuleSchema inventorySchema() {
    return new ModuleSchema("inventory", 45);
  }

  @Bean
  PermissionCatalog inventoryPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {{"config", "Paramétrage stocks"}, {"movement", "Mouvements de stock"},
        {"lot", "Lots et statut qualité"}, {"reservation", "Réservations de stock"},
        {"transfer", "Transferts inter-sites"},
        {"count", "Inventaires"}, {"adjustment", "Ajustements d’inventaire"}, {"valuation", "Valorisation des stocks"},
        {"scrap", "Rebuts au-delà du seuil"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("inventory", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog inventoryConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("inventory.receiving-location", "STRING", "QUAI-01",
                "Emplacement de réception par défaut (code)"),
            new ParameterDefinition("inventory.min-remaining-days", "INTEGER", "0",
                "Durée de vie résiduelle minimale pour allouer un lot (jours)"),
            new ParameterDefinition("inventory.expiry-alert-days", "INTEGER", "7",
                "Alerte de péremption : lots expirant sous N jours"),
            new ParameterDefinition("inventory.default-stock-account", "STRING", "30",
                "Compte de stock par défaut (SCF)"),
            new ParameterDefinition("inventory.opening-counter-account", "STRING", "471",
                "Compte de contrepartie de la reprise du stock initial"),
            new ParameterDefinition("inventory.count.cycle-requires-all-lines", "BOOLEAN", "false",
                "Un inventaire tournant exige le comptage de toutes ses lignes"),
            new ParameterDefinition("inventory.closing.tolerance", "DECIMAL", "1",
                "Écart toléré stock / comptabilité à la clôture (DA)"),
            new ParameterDefinition("inventory.closing.stock-ledger-blocking", "BOOLEAN", "true",
                "L’écart stock / comptabilité bloque la clôture"),
            new ParameterDefinition("inventory.lot.number-pattern", "STRING", "",
                "Format imposé des numéros de lot (expression régulière, vide = libre)"),
            new ParameterDefinition("inventory.expiry.auto-block", "BOOLEAN", "true",
                "Blocage automatique des lots périmés"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("INV_FEFO_OVERRIDE", ControlRules.Mode.BLOCK, null,
                "P2Pr PCI 3 : sortie d’un lot alors qu’un lot à péremption plus proche est disponible (FEFO)"),
            new ControlRuleDefinition("INV_SCRAP_THRESHOLD", ControlRules.Mode.BLOCK, new BigDecimal("5000000"),
                "Q2R PCI 4 : rebut au-delà du seuil réservé à la Direction (DA)"),
            new ControlRuleDefinition("INV_ADJUSTMENT_VALUE", ControlRules.Mode.BLOCK, new BigDecimal("1000000"),
                "Écarts d’inventaire au-delà du seuil : validation par la Direction (DA)"),
            new ControlRuleDefinition("INV_LOT_EXPIRY_REQUIRED", ControlRules.Mode.BLOCK, null,
                "Lot d’un article géré en lot avec durée de vie sans date de péremption"),
            new ControlRuleDefinition("INV_LOT_EXPIRED_RECEIPT", ControlRules.Mode.BLOCK, null,
                "Réception d’un lot déjà périmé"),
            new ControlRuleDefinition("INV_LOT_EXPIRY_MISMATCH", ControlRules.Mode.BLOCK, null,
                "Lot déjà connu reçu avec une autre date de péremption"),
            new ControlRuleDefinition("INV_LOT_SHELF_LIFE", ControlRules.Mode.BLOCK, BigDecimal.ZERO,
                "Durée de vie résiduelle minimale à réception (% de la durée de vie, 0 = sans contrôle)"),
            new ControlRuleDefinition("INV_REVALUATION_VARIANCE", ControlRules.Mode.BLOCK, new BigDecimal("20"),
                "Réévaluation du CUMP au-delà de l’écart (%) : validation par la Direction"),
            new ControlRuleDefinition("INV_VALUATION_RECONCILED", ControlRules.Mode.BLOCK, null,
                "Valorisation du stock non rapprochée des comptes de stock : validation refusée"));
      }
    };
  }
}
