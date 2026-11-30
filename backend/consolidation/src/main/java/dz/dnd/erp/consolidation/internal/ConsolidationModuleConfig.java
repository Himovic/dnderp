package dz.dnd.erp.consolidation.internal;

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
class ConsolidationModuleConfig {

  @Bean
  ModuleSchema consolidationSchema() {
    return new ModuleSchema("consolidation", 37);
  }

  @Bean
  PermissionCatalog consolidationPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      list.addAll(PermissionCatalog.crud("consolidation", "perimeter", "Périmètre de consolidation"));
      list.addAll(PermissionCatalog.crud("consolidation", "run", "Liasses consolidées"));
      return list;
    };
  }

  @Bean
  ConfigurationCatalog consolidationConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("consolidation.translation-account", "STRING", "CTA",
                "Compte groupe des écarts de conversion et des écarts intra-groupe"),
            new ParameterDefinition("consolidation.minority-account", "STRING", "MINORITY",
                "Compte groupe des intérêts minoritaires"),
            new ParameterDefinition("consolidation.minority-offset-account", "STRING", "MINORITY_SHARE",
                "Compte groupe de contrepartie (part des minoritaires dans les capitaux propres et le résultat)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(new ControlRuleDefinition("CONSO_IC_MISMATCH", ControlRules.Mode.WARN, BigDecimal.ONE,
            "Écart entre soldes réciproques intra-groupe supérieur au seuil"));
      }
    };
  }
}
