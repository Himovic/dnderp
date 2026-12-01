package dz.dnd.erp.crm.internal;

import dz.dnd.erp.platform.api.ConfigurationCatalog;
import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.api.PermissionDefinition;
import dz.dnd.erp.platform.persistence.ModuleSchema;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class CrmModuleConfig {

  @Bean
  ModuleSchema crmSchema() {
    return new ModuleSchema("crm", 51);
  }

  @Bean
  PermissionCatalog crmPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      list.addAll(PermissionCatalog.crud("crm", "config", "Paramétrage CRM"));
      list.addAll(PermissionCatalog.crud("crm", "opportunity", "Opportunités"));
      list.addAll(PermissionCatalog.crud("crm", "activity", "Activités commerciales"));
      return list;
    };
  }

  @Bean
  ConfigurationCatalog crmConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(new ParameterDefinition("crm.stage-probabilities", "STRING",
            "LEAD:10,QUALIFIED:30,PROPOSAL:50,NEGOTIATION:75,WON:100,LOST:0",
            "Probabilité par défaut de chaque étape du pipeline (%)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of();
      }
    };
  }
}
