package dz.dnd.erp.payroll.internal;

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
class PayrollModuleConfig {

  @Bean
  ModuleSchema payrollSchema() {
    return new ModuleSchema("payroll", 64);
  }

  @Bean
  PermissionCatalog payrollPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {
          {"config", "Paramétrage paie (rubriques, barème IRG)"},
          {"element", "Éléments variables de paie"},
          {"run", "Calcul et validation de la paie"},
          {"payslip", "Bulletins de paie"},
          {"payment", "Virement des salaires"},
          {"self", "Mes bulletins (libre-service)"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("payroll", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog payrollConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("payroll.cnas-employee-rate", "STRING", "9", "Taux CNAS part salariale (%)"),
            new ParameterDefinition("payroll.cnas-employer-rate", "STRING", "26", "Taux CNAS part patronale (%)"),
            new ParameterDefinition("payroll.cnas-ceiling", "STRING", "0", "Plafond de l’assiette CNAS (0 = aucun)"),
            new ParameterDefinition("payroll.irg-exemption", "STRING", "30000", "Salaire imposable exonéré d’IRG (DA)"),
            new ParameterDefinition("payroll.irg-allowance-rate", "STRING", "40", "Abattement IRG (%)"),
            new ParameterDefinition("payroll.irg-allowance-min", "STRING", "1000", "Abattement IRG minimal (DA)"),
            new ParameterDefinition("payroll.irg-allowance-max", "STRING", "1500", "Abattement IRG maximal (DA)"),
            new ParameterDefinition("payroll.days-per-month", "STRING", "22", "Jours ouvrés de référence par mois"),
            new ParameterDefinition("payroll.hours-per-month", "STRING", "173.33", "Heures de référence par mois"),
            new ParameterDefinition("payroll.overtime-rate", "STRING", "1.5", "Majoration des heures supplémentaires"),
            new ParameterDefinition("payroll.bank-account", "STRING", "512", "Compte bancaire des virements de "
                + "salaires"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("PAY_MASS_VARIATION", ControlRules.Mode.BLOCK, BigDecimal.TEN,
                "PCI 2 : variation de la masse salariale M/M-1 au-delà du seuil (%) sans justification"),
            new ControlRuleDefinition("PAY_OVERTIME_CAP", ControlRules.Mode.BLOCK, new BigDecimal("32"),
                "PCI 2 : heures supplémentaires mensuelles au-delà du plafond"));
      }
    };
  }
}
