package dz.dnd.erp.importtransit.internal;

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
class ImportModuleConfig {

  @Bean
  ModuleSchema importtransitSchema() {
    return new ModuleSchema("importtransit", 41);
  }

  @Bean
  PermissionCatalog importtransitPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      String[][] resources = {{"config", "Paramétrage import"}, {"file", "Dossiers d’importation"},
        {"customs", "Dédouanement"}, {"cost", "Frais d’approche"}};
      for (String[] r : resources) {
        list.addAll(PermissionCatalog.crud("importtransit", r[0], r[1]));
      }
      return list;
    };
  }

  @Bean
  ConfigurationCatalog importtransitConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("importtransit.required-documents", "STRING",
                "COMMERCIAL_INVOICE,BILL_OF_LADING,ORIGIN_CERTIFICATE,HEALTH_CERTIFICATE",
                "Documents obligatoires avant dédouanement"),
            new ParameterDefinition("importtransit.domiciliation-required", "BOOLEAN", "true",
                "Domiciliation bancaire obligatoire avant dédouanement"),
            new ParameterDefinition("importtransit.customs-account", "STRING", "447",
                "Compte de contrepartie des droits, taxes et TVA à l’importation"),
            new ParameterDefinition("importtransit.provider-account", "STRING", "401",
                "Compte de contrepartie des frais facturés par un prestataire (transitaire, transporteur)"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(new ControlRuleDefinition("IMP_DOCUMENTS_MISSING", ControlRules.Mode.BLOCK, null,
            "Dédouanement sans les documents obligatoires (facture, connaissement, certificats)"));
      }
    };
  }
}
