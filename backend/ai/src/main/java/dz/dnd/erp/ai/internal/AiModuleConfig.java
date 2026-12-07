package dz.dnd.erp.ai.internal;

import dz.dnd.erp.platform.api.ConfigurationCatalog;
import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.persistence.ModuleSchema;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class AiModuleConfig {

  @Bean
  ModuleSchema aiSchema() {
    return new ModuleSchema("ai", 68);
  }

  @Bean
  PermissionCatalog aiPermissions() {
    return () -> PermissionCatalog.crud("ai", "suggestion", "Propositions de l'assistant IA");
  }

  @Bean
  ConfigurationCatalog aiConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("ai.history-months", "INTEGER", "36",
                "Profondeur de l'historique mensuel transmis au service IA (mois)"),
            new ParameterDefinition("ai.forecast-season", "INTEGER", "12",
                "Saisonnalité des prévisions (périodes ; 0 = sans saisonnalité)"),
            new ParameterDefinition("ai.anomaly-threshold", "DECIMAL", "3.5",
                "Seuil du score robuste au-delà duquel une valeur est signalée comme anomalie"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of();
      }
    };
  }
}
