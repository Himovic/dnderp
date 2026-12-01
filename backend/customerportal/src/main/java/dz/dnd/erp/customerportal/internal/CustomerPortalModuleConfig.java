package dz.dnd.erp.customerportal.internal;

import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.api.PermissionDefinition;
import dz.dnd.erp.platform.persistence.ModuleSchema;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class CustomerPortalModuleConfig {

  @Bean
  ModuleSchema customerPortalSchema() {
    return new ModuleSchema("customerportal", 54);
  }

  @Bean
  PermissionCatalog customerPortalPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      list.addAll(PermissionCatalog.crud("customerportal", "account", "Comptes du portail client"));
      list.addAll(PermissionCatalog.crud("customerportal", "portal", "Portail client (accès externe)"));
      return list;
    };
  }
}
