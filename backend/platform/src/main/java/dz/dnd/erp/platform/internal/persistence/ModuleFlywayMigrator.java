package dz.dnd.erp.platform.internal.persistence;

import dz.dnd.erp.platform.persistence.ModuleSchema;
import java.util.Comparator;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;

/**
 * Applies every module's Flyway migrations to its own schema, with one history table per schema.
 * Runs before the JPA EntityManagerFactory so that Hibernate validation sees the final structure.
 */
public class ModuleFlywayMigrator implements InitializingBean {

  private static final Logger LOG = LoggerFactory.getLogger(ModuleFlywayMigrator.class);

  private final DataSource dataSource;
  private final List<ModuleSchema> schemas;
  private final List<String> seedLocations;

  public ModuleFlywayMigrator(DataSource dataSource, List<ModuleSchema> schemas, List<String> seedLocations) {
    this.dataSource = dataSource;
    this.schemas = schemas.stream().sorted(Comparator.comparingInt(ModuleSchema::order)).toList();
    this.seedLocations = seedLocations == null ? List.of() : List.copyOf(seedLocations);
  }

  @Override
  public void afterPropertiesSet() {
    for (ModuleSchema module : schemas) {
      var result = Flyway.configure()
          .dataSource(dataSource)
          .schemas(module.schema())
          .defaultSchema(module.schema())
          .createSchemas(true)
          .locations(module.migrationLocation())
          .table("flyway_schema_history")
          .baselineOnMigrate(false)
          .load()
          .migrate();
      LOG.info("Schema '{}' migrated: {} migration(s) applied", module.schema(),
          result.migrationsExecuted);
    }
    if (!seedLocations.isEmpty()) {
      // Optional data sets (demonstration, acceptance) applied after every module schema.
      var result = Flyway.configure()
          .dataSource(dataSource)
          .schemas("platform")
          .defaultSchema("platform")
          .locations(seedLocations.toArray(String[]::new))
          .table("seed_history")
          .baselineOnMigrate(true)
          .baselineVersion("0")
          .load()
          .migrate();
      LOG.info("Seed data sets {} applied: {} script(s)", seedLocations, result.migrationsExecuted);
    }
  }

  public List<ModuleSchema> getSchemas() {
    return schemas;
  }
}
