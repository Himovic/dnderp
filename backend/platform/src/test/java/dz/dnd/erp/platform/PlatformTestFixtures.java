package dz.dnd.erp.platform;

import dz.dnd.erp.platform.api.ImportHandler;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Test-only beans (an import handler storing rows in memory). */
@TestConfiguration(proxyBeanMethods = false)
public class PlatformTestFixtures {

  /** In-memory store used by the "test-item" import handler. */
  public static final Map<String, String> STORE = new ConcurrentHashMap<>();

  @Bean
  dz.dnd.erp.platform.api.ConfigurationCatalog testConfigurationCatalog() {
    return new dz.dnd.erp.platform.api.ConfigurationCatalog() {
      @Override
      public List<ControlRuleDefinition> controlRules() {
        return List.of(new ControlRuleDefinition("PLATFORM_TEST_RULE", dz.dnd.erp.platform.api.ControlRules.Mode.BLOCK,
            java.math.BigDecimal.ONE, "Règle de test (tolérance 1 %)"));
      }
    };
  }

  @Bean
  ImportHandler testItemImportHandler() {
    return new ImportHandler() {
      @Override
      public String objectType() {
        return "test-item";
      }

      @Override
      public String requiredPermission() {
        return "platform:import:create";
      }

      @Override
      public List<Column> columns() {
        return List.of(new Column("code", true, "Natural key"), new Column("weight_kg", true, "Decimal weight"));
      }

      @Override
      public RowOutcome process(Map<String, String> row, Context context) {
        String weight = row.get("weight_kg");
        try {
          if (new java.math.BigDecimal(weight.replace(',', '.')).signum() <= 0) {
            throw new RowRejected("weight_kg", "Le poids doit être positif");
          }
        } catch (NumberFormatException e) {
          throw new RowRejected("weight_kg", "Nombre invalide : " + weight);
        }
        if (context.simulation()) {
          return STORE.containsKey(row.get("code")) ? RowOutcome.UNCHANGED : RowOutcome.CREATED;
        }
        String previous = STORE.put(row.get("code"), weight);
        return previous == null ? RowOutcome.CREATED
            : previous.equals(weight) ? RowOutcome.UNCHANGED : RowOutcome.UPDATED;
      }
    };
  }
}
