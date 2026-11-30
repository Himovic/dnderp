package dz.dnd.erp.platform.api;

import java.math.BigDecimal;
import java.util.List;

/**
 * SPI: default parameters and control rules declared by a module. Missing entries are created at
 * start-up; existing values (possibly changed by administrators) are never overwritten.
 */
public interface ConfigurationCatalog {

  record ParameterDefinition(String key, String type, String defaultValue, String description) {
  }

  record ControlRuleDefinition(String code, ControlRules.Mode defaultMode, BigDecimal defaultThreshold,
      String description) {
  }

  default List<ParameterDefinition> parameters() {
    return List.of();
  }

  default List<ControlRuleDefinition> controlRules() {
    return List.of();
  }
}
