package dz.dnd.erp.finance.internal;

import dz.dnd.erp.platform.api.ConfigurationCatalog;
import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.api.PermissionDefinition;
import dz.dnd.erp.platform.persistence.ModuleSchema;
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
    };
  }
}
