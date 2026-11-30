package dz.dnd.erp.tax.internal;

import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.api.PermissionDefinition;
import dz.dnd.erp.platform.persistence.ModuleSchema;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TaxModuleConfig {

  @Bean
  ModuleSchema taxSchema() {
    return new ModuleSchema("tax", 25);
  }

  @Bean
  PermissionCatalog taxPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      list.addAll(PermissionCatalog.crud("tax", "config", "Tables fiscales"));
      list.addAll(PermissionCatalog.crud("tax", "declaration", "Déclarations fiscales"));
      return list;
    };
  }
}
