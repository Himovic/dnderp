package dz.dnd.erp.platform.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ConfigurationIT extends PlatformIntegrationTest {

  @Autowired
  ConfigurationService config;
  @Autowired
  Parameters parameters;
  @Autowired
  ControlRules rules;

  @Test
  @Requirement("DSI-163")
  void parametersAreDatedAndCompanySpecific() {
    users.as(unique("admin"), "ERP_ADMIN");
    String key = unique("tax.vat.rate");
    UUID company = UUID.randomUUID();
    config.setParameter(key, null, "DECIMAL", "17", LocalDate.of(2020, 1, 1), "Taux normal");
    config.setParameter(key, null, "DECIMAL", "19", LocalDate.of(2026, 1, 1), "Taux normal LF 2026");
    config.setParameter(key, company, "DECIMAL", "9", LocalDate.of(2026, 1, 1), "Taux réduit société");
    assertThat(parameters.get(key, null, LocalDate.of(2025, 6, 1))).contains("17");
    assertThat(parameters.get(key, null, LocalDate.of(2026, 6, 1))).contains("19");
    assertThat(parameters.get(key, company, LocalDate.of(2026, 6, 1))).contains("9");
    assertThatThrownBy(() -> config.setParameter(key, null, "DECIMAL", "abc", null, null))
        .hasMessage("PARAMETER_INVALID_VALUE");
  }

  @Test
  @Requirement("DSI-163")
  void controlRulesBlockWarnOrPassAccordingToTheirMode() {
    users.as(unique("admin"), "ERP_ADMIN");
    ControlRule rule = config.listRules().stream().filter(r -> r.getCode().equals("PLATFORM_TEST_RULE")
        && r.getCompanyId() == null).findFirst().orElseThrow();
    config.updateRule(rule.getId(), "BLOCK", new BigDecimal("1"), "Initialisation du test");
    assertThatThrownBy(() -> rules.enforceMax("PLATFORM_TEST_RULE", null, new BigDecimal("1.5"), "1.5 %"))
        .isInstanceOf(BusinessException.class).hasMessage("PLATFORM_TEST_RULE");
    assertThat(rules.enforceMax("PLATFORM_TEST_RULE", null, new BigDecimal("0.8")).warning()).isFalse();
    config.updateRule(rule.getId(), "WARN", new BigDecimal("1"), "Assouplissement temporaire");
    assertThat(rules.enforceMax("PLATFORM_TEST_RULE", null, new BigDecimal("1.5")).warning()).isTrue();
    UUID company = UUID.randomUUID();
    config.overrideForCompany("PLATFORM_TEST_RULE", company, "BLOCK", new BigDecimal("2"), "Seuil société");
    assertThat(rules.enforceMax("PLATFORM_TEST_RULE", company, new BigDecimal("1.5")).warning()).isFalse();
    assertThatThrownBy(() -> rules.enforceMax("PLATFORM_TEST_RULE", company, new BigDecimal("2.5")))
        .hasMessage("PLATFORM_TEST_RULE");
    config.updateRule(rule.getId(), "OFF", new BigDecimal("1"), "Désactivation");
    assertThat(rules.enforceMax("PLATFORM_TEST_RULE", null, new BigDecimal("1.5")).warning()).isFalse();
    assertThatThrownBy(() -> config.updateRule(rule.getId(), "BLOCK", BigDecimal.ONE, " "))
        .hasMessage("REASON_REQUIRED");
  }
}
