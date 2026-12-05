package dz.dnd.erp.hr.internal;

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
class HrModuleConfig {

  @Bean
  ModuleSchema hrSchema() {
    return new ModuleSchema("hr", 63);
  }

  @Bean
  PermissionCatalog hrPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {
          {"config", "Paramétrage RH"},
          {"organisation", "Organisation, postes et grilles"},
          {"offer", "Demandes d’embauche et promesses"},
          {"employee", "Dossiers salariés"},
          {"document", "Documents RH"},
          {"leave", "Congés"},
          {"absence", "Absences"},
          {"training", "Formations"},
          {"skill", "Compétences et habilitations"},
          {"evaluation", "Évaluations annuelles"},
          {"exit", "Sorties et soldes de tout compte"},
          {"report", "Reporting RH"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("hr", r[0], r[1]));
      }
      list.addAll(PermissionCatalog.crud("payroll", "enrolment", "Entrée en paie"));
      return list;
    };
  }

  @Bean
  ConfigurationCatalog hrConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("hr.onboarding-documents", "STRING", "DIPLOMA,MEDICAL_FITNESS,CNAS_AFFILIATION",
                "Pièces obligatoires du dossier d’embauche (types de documents)"),
            new ParameterDefinition("hr.leave-days-per-month", "STRING", "2.5", "Jours de congé acquis par mois"),
            new ParameterDefinition("hr.leave-carry-max", "STRING", "30", "Report maximal de congés en fin d’année"),
            new ParameterDefinition("hr.weekend-days", "STRING", "FRIDAY,SATURDAY", "Jours de repos hebdomadaire"),
            new ParameterDefinition("hr.training-budget", "STRING", "0", "Budget annuel de formation (0 = illimité)"),
            new ParameterDefinition("hr.severance-months-per-year", "STRING", "1",
                "Indemnité de licenciement : mois de salaire par année d’ancienneté"),
            new ParameterDefinition("hr.authorization-alert-days", "INTEGER", "60",
                "Alerte d’échéance des habilitations (jours)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("HR_POSITION_NOT_BUDGETED", ControlRules.Mode.BLOCK, null,
                "PCI 0 : recrutement sans poste vacant au plan d’effectif"),
            new ControlRuleDefinition("HR_SALARY_OUT_OF_GRID", ControlRules.Mode.BLOCK, null,
                "PCI 0 : salaire hors grille sans dérogation motivée de la DRH"),
            new ControlRuleDefinition("HR_ONBOARDING_INCOMPLETE", ControlRules.Mode.BLOCK, null,
                "PCI 1 : entrée en paie avec un dossier administratif incomplet"),
            new ControlRuleDefinition("HR_LEAVE_BALANCE_INSUFFICIENT", ControlRules.Mode.BLOCK, null,
                "Congé annuel au-delà du solde disponible"),
            new ControlRuleDefinition("HR_ATTENDANCE_REQUIRED", ControlRules.Mode.BLOCK, null,
                "PCI 3 : paiement d’une formation sans feuille de présence"),
            new ControlRuleDefinition("HR_TRAINING_BUDGET", ControlRules.Mode.BLOCK, null,
                "PCI 3 : formation au-delà du budget annuel"),
            new ControlRuleDefinition("HR_CALIBRATION_REQUIRED", ControlRules.Mode.BLOCK, null,
                "PCI 4 : évaluations non calibrées par la DRH"),
            new ControlRuleDefinition("HR_RAISE_ENVELOPE", ControlRules.Mode.BLOCK, null,
                "PCI 4 : augmentations proposées au-delà de l’enveloppe validée"),
            new ControlRuleDefinition("HR_EXIT_INCOMPLETE", ControlRules.Mode.BLOCK, null,
                "PCI 5 : sortie sans décharge signée ni révocation des accès"));
      }
    };
  }
}
