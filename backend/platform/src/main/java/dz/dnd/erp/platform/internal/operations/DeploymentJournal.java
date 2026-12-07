package dz.dnd.erp.platform.internal.operations;

import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.internal.persistence.ModuleFlywayMigrator;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Deployment journal (EXT-0429, EXT-0433, EXT-0434): every start of a new application version (or of a new migration
 * level) in an environment is recorded with the version, commit, build time and the migration level of every module
 * schema. Starting a version older than the last one deployed in the same environment is refused (rule
 * {@code OPS_DEPLOY_DOWNGRADE}): a rollback restores a backup taken before the upgrade (docs/operations/pra.md).
 */
@Component
public class DeploymentJournal {

  private static final Logger LOG = LoggerFactory.getLogger(DeploymentJournal.class);

  private final JdbcTemplate jdbc;
  private final ModuleFlywayMigrator migrator;
  private final ObjectProvider<BuildProperties> build;
  private final ControlRules rules;
  private final AuditTrail audit;
  private final String environment;
  private final String commit;

  DeploymentJournal(JdbcTemplate jdbc, ModuleFlywayMigrator migrator, ObjectProvider<BuildProperties> build,
      ControlRules rules, AuditTrail audit, @Value("${erp.environment:DEV}") String environment,
      @Value("${erp.build.commit:}") String commit) {
    this.jdbc = jdbc;
    this.migrator = migrator;
    this.build = build;
    this.rules = rules;
    this.audit = audit;
    this.environment = environment.trim().toUpperCase(Locale.ROOT);
    this.commit = commit.isBlank() ? null : commit;
  }

  @EventListener(ApplicationReadyEvent.class)
  public void onStart() {
    BuildProperties props = build.getIfAvailable();
    record(environment, props != null ? props.getVersion() : "0.0.0-dev", commit,
        props != null ? props.getTime() : null);
  }

  /** Records the running version if it differs from the last deployment; refuses a downgrade. */
  public boolean record(String env, String version, String gitCommit, Instant buildTime) {
    String migrations = migrationLevels();
    List<Map<String, Object>> last = jdbc.queryForList("""
        SELECT app_version, migrations FROM platform.deployment WHERE environment = ?
         ORDER BY started_at DESC, id DESC LIMIT 1""", env);
    if (!last.isEmpty()) {
      String lastVersion = (String) last.get(0).get("app_version");
      if (compare(version, lastVersion) < 0) {
        rules.enforce("OPS_DEPLOY_DOWNGRADE", null, true, version, lastVersion, env);
      }
      if (lastVersion.equals(version) && migrations.equals(last.get(0).get("migrations"))) {
        return false;
      }
    }
    UUID id = UUID.randomUUID();
    jdbc.update("""
        INSERT INTO platform.deployment (id, environment, app_version, git_commit, build_time, migrations, started_at,
          started_by) VALUES (?, ?, ?, ?, ?, ?, now(), 'system')""", id, env, version, gitCommit,
        buildTime == null ? null : Timestamp.from(buildTime), migrations);
    audit.record("platform", "Deployment", id.toString(), "DEPLOY",
        last.isEmpty() ? null : Map.of("version", last.get(0).get("app_version")),
        Map.of("environment", env, "version", version, "commit", String.valueOf(gitCommit)), null, null);
    LOG.info("Deployment of version {} recorded in environment {}", version, env);
    return true;
  }

  /** Migration level of every module schema, e.g. {@code finance=12;platform=20}. */
  String migrationLevels() {
    Map<String, String> levels = new TreeMap<>();
    for (var schema : migrator.getSchemas()) {
      try {
        String v = jdbc.queryForObject("SELECT max(version::numeric)::text FROM " + schema.schema()
            + ".flyway_schema_history WHERE success AND version IS NOT NULL", String.class);
        levels.put(schema.schema(), v == null ? "0" : v);
      } catch (RuntimeException e) {
        levels.put(schema.schema(), "?");
      }
    }
    List<String> parts = new ArrayList<>();
    levels.forEach((k, v) -> parts.add(k + "=" + v));
    return String.join(";", parts);
  }

  /** Compares semantic versions ({@code 1.2.10 > 1.2.9}); qualifiers ({@code -SNAPSHOT}) are ignored. */
  static int compare(String a, String b) {
    String[] x = a.split("[-+]")[0].split("\\.");
    String[] y = b.split("[-+]")[0].split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? number(x[i]) : 0;
      int q = i < y.length ? number(y[i]) : 0;
      if (p != q) {
        return Integer.compare(p, q);
      }
    }
    return 0;
  }

  private static int number(String s) {
    try {
      return Integer.parseInt(s.replaceAll("\\D", ""));
    } catch (NumberFormatException e) {
      return 0;
    }
  }
}
