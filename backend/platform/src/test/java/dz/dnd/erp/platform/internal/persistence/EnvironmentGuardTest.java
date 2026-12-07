package dz.dnd.erp.platform.internal.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.testsupport.Requirement;
import java.util.List;
import org.junit.jupiter.api.Test;

class EnvironmentGuardTest {

  @Test
  @Requirement({"EXT-0428", "DSI-162"})
  void demonstrationDataIsRefusedInProductionAndAllowedInDevAndTest() {
    // DEV / TEST may load the fictitious data sets...
    assertThat(PersistenceConfig.checkSeedAllowed("DEV", List.of("classpath:seed"))).containsExactly("classpath:seed");
    assertThat(PersistenceConfig.checkSeedAllowed("TEST", List.of("classpath:seed"))).hasSize(1);
    // ...PROD starts only without them (start-up refused otherwise)
    assertThatThrownBy(() -> PersistenceConfig.checkSeedAllowed("prod", List.of("classpath:seed")))
        .isInstanceOf(IllegalStateException.class).hasMessageStartingWith("OPS_SEED_FORBIDDEN_IN_PROD");
    assertThat(PersistenceConfig.checkSeedAllowed("PROD", List.of())).isEmpty();
  }
}
