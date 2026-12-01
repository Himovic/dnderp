package dz.dnd.erp.pos.internal;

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
class PosModuleConfig {

  @Bean
  ModuleSchema posSchema() {
    return new ModuleSchema("pos", 53);
  }

  @Bean
  PermissionCatalog posPermissions() {
    return () -> {
      List<PermissionDefinition> list = new ArrayList<>();
      list.addAll(PermissionCatalog.crud("pos", "config", "Paramétrage des caisses"));
      list.addAll(PermissionCatalog.crud("pos", "register", "Caisses des magasins"));
      list.addAll(PermissionCatalog.crud("pos", "session", "Sessions de caisse"));
      list.addAll(PermissionCatalog.crud("pos", "ticket", "Tickets de caisse"));
      return list;
    };
  }

  @Bean
  ConfigurationCatalog posConfiguration() {
    return new ConfigurationCatalog() {
      @Override
      public List<ParameterDefinition> parameters() {
        return List.of(
            new ParameterDefinition("pos.cash-account", "STRING", "531", "Compte de caisse par défaut"),
            new ParameterDefinition("pos.variance-loss-account", "STRING", "658", "Compte des manquants de caisse"),
            new ParameterDefinition("pos.variance-gain-account", "STRING", "758", "Compte des excédents de caisse"));
      }

      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(new ControlRuleDefinition("POS_CASH_VARIANCE", ControlRules.Mode.BLOCK, new BigDecimal("1000"),
            "Écart de caisse au-delà du seuil : justification obligatoire à la validation (DA)"));
      }
    };
  }
}
