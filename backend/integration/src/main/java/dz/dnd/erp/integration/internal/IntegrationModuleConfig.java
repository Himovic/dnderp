package dz.dnd.erp.integration.internal;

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
class IntegrationModuleConfig {

  @Bean
  ModuleSchema integrationSchema() {
    return new ModuleSchema("integration", 67);
  }

  @Bean
  PermissionCatalog integrationPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      list.addAll(PermissionCatalog.crud("integration", "interface", "Fiches interface"));
      list.addAll(PermissionCatalog.crud("integration", "message", "Journal des messages d'interface"));
      list.addAll(PermissionCatalog.crud("integration", "apiclient", "Clients API"));
      list.add(new PermissionDefinition("integration:monitoring:read", "Supervision technique"));
      return list;
    };
  }

  @Bean
  ConfigurationCatalog integrationConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("integration.api.max-validity-days", "INTEGER", "365",
                "Durée de validité maximale d'une clé API (jours)"),
            new ParameterDefinition("integration.api.forbidden-roles", "STRING", "ERP_ADMIN,SECURITY_ADMIN",
                "Rôles interdits aux clients API (liste séparée par des virgules)"),
            new ParameterDefinition("integration.api.default-rate-limit", "INTEGER", "600",
                "Appels par minute autorisés par défaut à un client API"),
            new ParameterDefinition("integration.stuck-minutes", "INTEGER", "10",
                "Délai au-delà duquel un message en cours de traitement est considéré bloqué (minutes)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(
            new ControlRuleDefinition("INT_DISCARD_REASON_REQUIRED", ControlRules.Mode.BLOCK, null,
                "Abandon d'un message d'interface sans motif (10 caractères minimum)"),
            new ControlRuleDefinition("INT_FIX_REASON_REQUIRED", ControlRules.Mode.BLOCK, null,
                "Correction du contenu d'un message sans motif (10 caractères minimum)"),
            new ControlRuleDefinition("INT_ERROR_RATE", ControlRules.Mode.WARN, new BigDecimal("5"),
                "Taux d'erreur d'une interface au-delà du seuil (%)"));
      }
    };
  }
}
