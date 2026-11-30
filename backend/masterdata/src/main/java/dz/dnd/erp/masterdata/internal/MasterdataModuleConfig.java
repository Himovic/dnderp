package dz.dnd.erp.masterdata.internal;

import dz.dnd.erp.platform.persistence.ModuleSchema;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class MasterdataModuleConfig {

  @Bean
  ModuleSchema masterdataSchema() {
    return new ModuleSchema("masterdata", 10);
  }
}
