package dz.dnd.erp.platform.internal.persistence;

import dz.dnd.erp.platform.api.CurrentUser;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.persistence.ModuleSchema;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.orm.jpa.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(auditorAwareRef = "erpAuditorAware")
@Import(PersistenceConfig.MigrationOrdering.class)
class PersistenceConfig {

  static final String MIGRATOR_BEAN = "moduleFlywayMigrator";

  @Bean
  ModuleSchema platformSchema() {
    return new ModuleSchema("platform", 0);
  }

  @Bean(MIGRATOR_BEAN)
  ModuleFlywayMigrator moduleFlywayMigrator(DataSource dataSource, List<ModuleSchema> schemas,
      @org.springframework.beans.factory.annotation.Value("${erp.seed.locations:}") List<String> seedLocations,
      @org.springframework.beans.factory.annotation.Value("${erp.environment:DEV}") String environment) {
    List<String> seeds = seedLocations.stream().filter(l -> l != null && !l.isBlank()).toList();
    return new ModuleFlywayMigrator(dataSource, schemas, checkSeedAllowed(environment, seeds));
  }

  /** Demonstration data never reaches production (EXT-0428): start-up is refused. */
  static List<String> checkSeedAllowed(String environment, List<String> seeds) {
    if (!seeds.isEmpty() && "PROD".equalsIgnoreCase(environment == null ? "" : environment.trim())) {
      throw new IllegalStateException("OPS_SEED_FORBIDDEN_IN_PROD: erp.seed.locations must be empty in PROD "
          + seeds);
    }
    return seeds;
  }

  @Bean
  AuditorAware<String> erpAuditorAware(CurrentUserProvider users) {
    return () -> Optional.of(users.current().map(CurrentUser::username).orElse("system"));
  }

  /** Ensures migrations run before the JPA EntityManagerFactory is created. */
  static class MigrationOrdering extends EntityManagerFactoryDependsOnPostProcessor {
    MigrationOrdering() {
      super(MIGRATOR_BEAN);
    }
  }
}
