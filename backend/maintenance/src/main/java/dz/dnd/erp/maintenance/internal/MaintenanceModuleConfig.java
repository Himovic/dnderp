package dz.dnd.erp.maintenance.internal;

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
class MaintenanceModuleConfig {

  @Bean
  ModuleSchema maintenanceSchema() {
    return new ModuleSchema("maintenance", 62);
  }

  @Bean
  PermissionCatalog maintenancePermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {
          {"config", "Paramétrage maintenance"},
          {"equipment", "Équipements et arborescence"},
          {"counter", "Compteurs et relevés"},
          {"plan", "Plans de maintenance préventive"},
          {"request", "Demandes d’intervention"},
          {"workorder", "Ordres de travail"},
          {"diagnosis", "Diagnostics"},
          {"permit", "Permis de travail et consignation"},
          {"issue", "Sorties de pièces de rechange"},
          {"sparepart", "Pièces de rechange (points de commande)"},
          {"contractorreport", "Bons d’intervention des prestataires"},
          {"acceptance", "Recette et remise en service"},
          {"closing", "Clôture et valorisation des OT"},
          {"costing", "Analyse des coûts et indicateurs"},
          {"contract", "Contrats prestataires"},
          {"stop", "Arrêts programmés des équipements"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("maintenance", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog maintenanceConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("maintenance.labour-rate", "STRING", "1200", "Taux horaire de main-d’œuvre (DA)"),
            new ParameterDefinition("maintenance.expense-account", "STRING", "615",
                "Compte de charge des pièces de rechange consommées"),
            new ParameterDefinition("maintenance.preventive-horizon-days", "INTEGER", "7",
                "Horizon de génération des OT préventifs calendaires (jours)"),
            new ParameterDefinition("maintenance.technician-hours-per-day", "STRING", "8",
                "Capacité journalière d’un technicien (heures)"),
            new ParameterDefinition("maintenance.contract-kinds", "STRING",
                "MAINTENANCE,REGULATORY_INSPECTION,ON_CALL,CALIBRATION,CLEANING",
                "Types de contrats prestataires (liste séparée par des virgules)"),
            new ParameterDefinition("maintenance.stop-causes", "STRING",
                "PREVENTIVE,REGULATORY_INSPECTION,CLEANING,PROJECT,SEASONAL,UTILITIES",
                "Causes des arrêts programmés (liste séparée par des virgules)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("MNT_PERMIT_REQUIRED", ControlRules.Mode.BLOCK, null,
                "PCI 2 : démarrage d’un OT sur équipement critique sans permis de travail ni consignation"),
            new ControlRuleDefinition("MNT_REPORT_INCOMPLETE", ControlRules.Mode.BLOCK, null,
                "PCI 4 : heures réelles, compte rendu et pièces consommées obligatoires"),
            new ControlRuleDefinition("MNT_VALUATION_INCOMPLETE", ControlRules.Mode.BLOCK, null,
                "PCI 6 : clôture d’un OT dont des prestations externes ne sont pas validées"),
            new ControlRuleDefinition("MNT_SUBCONTRACT_THRESHOLD", ControlRules.Mode.BLOCK, new BigDecimal("500000"),
                "PCI 1 : prestation externe au-delà du seuil d’engagement → demande d’achat"),
            new ControlRuleDefinition("MNT_CONTRACT_CEILING", ControlRules.Mode.BLOCK, null,
                "Prestation sous contrat au-delà du plafond du contrat prestataire"));
      }
    };
  }
}
