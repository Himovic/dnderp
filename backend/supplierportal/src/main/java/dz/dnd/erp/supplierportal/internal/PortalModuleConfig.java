package dz.dnd.erp.supplierportal.internal;

import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.api.PermissionDefinition;
import dz.dnd.erp.platform.persistence.ModuleSchema;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class PortalModuleConfig {

  @Bean
  ModuleSchema supplierportalSchema() {
    return new ModuleSchema("supplierportal", 42);
  }

  @Bean
  PermissionCatalog supplierportalPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      list.addAll(PermissionCatalog.crud("supplierportal", "account", "Accès fournisseurs au portail"));
      list.addAll(PermissionCatalog.crud("supplierportal", "portal", "Portail fournisseur (libre-service)"));
      list.addAll(PermissionCatalog.crud("supplierportal", "submission", "Factures déposées par les fournisseurs"));
      return list;
    };
  }
}
