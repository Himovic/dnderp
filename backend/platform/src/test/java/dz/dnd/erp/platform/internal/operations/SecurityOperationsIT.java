package dz.dnd.erp.platform.internal.operations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ScopeType;
import dz.dnd.erp.platform.internal.audit.AuditVerifier;
import dz.dnd.erp.platform.internal.iam.AccessRequestService;
import dz.dnd.erp.platform.internal.iam.AuthorizationService;
import dz.dnd.erp.platform.internal.iam.UserService;
import dz.dnd.erp.platform.internal.organization.Company;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.testsupport.Requirement;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

class SecurityOperationsIT extends PlatformIntegrationTest {

  @Autowired
  AccessRequestService accessRequests;
  @Autowired
  UserService userService;
  @Autowired
  AuthorizationService authorization;
  @Autowired
  AccessControl access;
  @Autowired
  AuditTrail audit;
  @Autowired
  OperationsService operations;
  @Autowired
  DeploymentJournal deployments;
  @Autowired
  ReversibilityService reversibility;
  @Autowired
  OrganizationService organization;
  @Autowired
  JdbcTemplate jdbc;
  @Autowired
  PostgreSQLContainer<?> postgres;

  // ------------------------------------------------------------------ SCE-040

  @Test
  @Requirement("SCE-040")
  void accountIsCreatedWithADatedRoleValidatedByAnotherUserAndExpires() {
    String requester = unique("sec-req");
    String validator = unique("sec-val");
    String newcomer = unique("stagiaire");
    users.ensure(validator, "SECURITY_ADMIN");
    users.as(requester, "SECURITY_ADMIN");
    userService.create(new UserService.UserCommand(newcomer, "Stagiaire comptable", newcomer + "@demo.dd-erp.local",
        null, LocalDate.now(), null, true, "fr"));

    // every requested access is dated, motivated and bounded by the parameterised maximum (365 days)
    assertThatThrownBy(() -> accessRequests.request(new AccessRequestService.AccessRequestCommand(newcomer,
        "ACCOUNTANT", ScopeType.GLOBAL, "*", null, null, "Stage de fin d’études")))
        .hasMessage("ACCESS_END_DATE_REQUIRED");
    assertThatThrownBy(() -> accessRequests.request(new AccessRequestService.AccessRequestCommand(newcomer,
        "ACCOUNTANT", ScopeType.GLOBAL, "*", null, LocalDate.now().plusYears(2), "Stage de fin d’études")))
        .hasMessage("ACCESS_DURATION_EXCEEDED");
    assertThatThrownBy(() -> accessRequests.request(new AccessRequestService.AccessRequestCommand(newcomer,
        "ACCOUNTANT", ScopeType.GLOBAL, "*", null, LocalDate.now().plusDays(30), "stage")))
        .hasMessage("REASON_REQUIRED");
    Map<String, Object> request = accessRequests.request(new AccessRequestService.AccessRequestCommand(newcomer,
        "ACCOUNTANT", ScopeType.GLOBAL, "*", null, LocalDate.now(), "Stage de fin d’études — clôture mensuelle"));
    UUID id = (UUID) request.get("id");
    assertThat(request.get("status")).isEqualTo("PENDING");
    // nothing is granted before the validation
    assertThat(authorization.grantsOf(newcomer, LocalDate.now())).isEmpty();
    // the requester does not validate his own request
    assertThatThrownBy(() -> accessRequests.approve(id, "ok")).hasMessage("SOD_IAM_ACCESS_REQUEST");

    users.as(validator, "SECURITY_ADMIN");
    Map<String, Object> approved = accessRequests.approve(id, "Validé par la sécurité");
    assertThat(approved.get("status")).isEqualTo("APPROVED");
    assertThat(approved.get("decidedBy")).isEqualTo(validator);
    assertThat(authorization.grantsOf(newcomer, LocalDate.now())).extracting("roleCode").contains("ACCOUNTANT");
    assertThatThrownBy(() -> accessRequests.approve(id, "encore")).hasMessage("ACCESS_REQUEST_NOT_PENDING");

    // the access ends at its end date: the daily job closes the assignment, traced and notified
    assertThat(authorization.grantsOf(newcomer, LocalDate.now().plusDays(1))).isEmpty();
    List<Map<String, Object>> closed = accessRequests.expire(LocalDate.now().plusDays(1));
    UUID assignmentId = (UUID) approved.get("assignmentId");
    assertThat(closed).extracting(r -> r.get("id")).contains(assignmentId);
    assertThat(audit.history("platform", "RoleAssignment", assignmentId.toString()))
        .extracting(AuditTrail.Change::action).containsSubsequence("CREATE", "EXPIRE");
    assertThat(accessRequests.expire(LocalDate.now().plusDays(1))).extracting(r -> r.get("id"))
        .doesNotContain(assignmentId);

    // the whole validation is traced (who requested, who validated, when, why)
    Map<String, Object> traced = accessRequests.get(id);
    @SuppressWarnings("unchecked")
    List<AuditTrail.Change> history = (List<AuditTrail.Change>) traced.get("history");
    assertThat(history).extracting(AuditTrail.Change::action).containsExactly("REQUEST", "APPROVE");
    assertThat(history).extracting(AuditTrail.Change::actor).containsExactly(requester, validator);

    // a rejection is motivated
    users.as(requester, "SECURITY_ADMIN");
    UUID second = (UUID) accessRequests.request(new AccessRequestService.AccessRequestCommand(newcomer,
        "TREASURER", ScopeType.GLOBAL, "*", null, LocalDate.now().plusDays(10), "Remplacement congé trésorier"))
        .get("id");
    users.as(validator, "SECURITY_ADMIN");
    assertThatThrownBy(() -> accessRequests.reject(second, "non")).hasMessage("REASON_REQUIRED");
    assertThat(accessRequests.reject(second, "Cumul comptable / trésorier interdit").get("status"))
        .isEqualTo("REJECTED");
  }

  /** Reports a successful encrypted backup as the backup agent, then authenticates back as {@code user}. */
  private Map<String, Object> backupBy(String agent, OffsetDateTime end, String sha, String user, String role) {
    users.as(agent, "BACKUP_AGENT");
    Map<String, Object> row = operations.reportBackup(new OperationsService.BackupReport("FULL",
        "/backups/" + unique("dump") + ".dump.age", end.minusMinutes(3), end, "SUCCESS", 2048L, sha, true, null));
    users.as(user, role);
    return row;
  }

  // ------------------------------------------------------------------ backups

  @Test
  @Requirement({"EXT-0421", "EXT-0422", "EXT-0423"})
  void backupsAreReportedVerifiedAndCheckedAgainstTheRecoveryPointObjective() {
    String agent = unique("backup-agent");
    users.as(agent, "BACKUP_AGENT");
    OffsetDateTime end = OffsetDateTime.now().minusMinutes(30);
    String sha = "ab".repeat(32);
    Map<String, Object> ok = operations.reportBackup(new OperationsService.BackupReport("FULL",
        "s3://dd-erp-backups/pg/" + unique("dump"), end.minusMinutes(5), end, "SUCCESS", 123_456L, sha, true,
        "pg_dump -Fc + age"));
    assertThat(ok.get("status")).isEqualTo("SUCCESS");
    // an unencrypted backup is never a valid restore point (OPS_BACKUP_ENCRYPTED)
    Map<String, Object> clear = operations.reportBackup(new OperationsService.BackupReport("FULL",
        "/backups/clear.dump", end.minusMinutes(5), end, "SUCCESS", 10L, "cd".repeat(32), false, null));
    assertThat(clear.get("status")).isEqualTo("FAILED");
    assertThat((String) clear.get("detail")).startsWith("OPS_BACKUP_ENCRYPTED");
    assertThatThrownBy(() -> operations.reportBackup(new OperationsService.BackupReport("FULL", "/backups/x",
        end.minusMinutes(5), end, "SUCCESS", 10L, null, true, null))).hasMessage("OPS_BACKUP_CHECKSUM_REQUIRED");
    // the agent only reports
    assertThatThrownBy(() -> operations.backups(null, 0, 10)).hasMessage("ACCESS_DENIED");

    String admin = unique("admin");
    users.as(admin, "ERP_ADMIN");
    UUID id = (UUID) ok.get("id");
    // integrity: the fingerprint of the stored file must match
    Map<String, Object> mismatch = operations.verifyBackup((UUID) backupBy(agent, end, sha, admin, "ERP_ADMIN")
        .get("id"), "00".repeat(32));
    assertThat(mismatch.get("verification")).isEqualTo("MISMATCH");
    assertThat(operations.verifyBackup(id, sha).get("verification")).isEqualTo("OK");
    assertThatThrownBy(() -> operations.verifyBackup((UUID) clear.get("id"), "cd".repeat(32)))
        .hasMessage("OPS_BACKUP_NOT_SUCCESSFUL");

    // RPO: the last verified, encrypted, successful backup must be recent enough (rule OPS_BACKUP_RPO, 26 h)
    assertThat(operations.computeBackupStatus(Instant.now()).get("status")).isEqualTo("OK");
    assertThat(operations.computeBackupStatus(Instant.now().plus(3, ChronoUnit.DAYS)).get("status"))
        .isEqualTo("OVERDUE");

    // history: every run is listed with its verification, and traced
    assertThat(operations.backups(null, 0, 500).content()).extracting(r -> r.get("id"))
        .contains(id, clear.get("id"));
    assertThat(audit.history("platform", "BackupRun", id.toString())).extracting(AuditTrail.Change::action)
        .containsExactly("REPORT", "VERIFY");
  }

  // ------------------------------------------------------------------ restore test and DRP exercise

  @Test
  @Requirement({"EXT-0424", "EXT-0425", "EXT-0426"})
  void restoreExerciseRebuildsTheDatabaseChecksTheAuditChainAndIsValidatedAgainstTheTargets() throws Exception {
    String admin = unique("dsi");
    users.as(admin, "ERP_ADMIN");
    // real restore: dump the running database, restore it into an empty database, verify it
    Instant incident = Instant.now();
    var dump = postgres.execInContainer("pg_dump", "-U", postgres.getUsername(), "-Fc", "-f", "/tmp/erp.dump",
        postgres.getDatabaseName());
    assertThat(dump.getExitCode()).as(dump.getStderr()).isZero();
    String sha = postgres.execInContainer("sha256sum", "/tmp/erp.dump").getStdout().substring(0, 64);
    String restoredDb = "restore_" + UUID.randomUUID().toString().substring(0, 8);
    assertThat(postgres.execInContainer("createdb", "-U", postgres.getUsername(), restoredDb).getExitCode()).isZero();
    var restore = postgres.execInContainer("pg_restore", "-U", postgres.getUsername(), "--no-owner", "-d",
        restoredDb, "/tmp/erp.dump");
    assertThat(restore.getExitCode()).as(restore.getStderr()).isZero();
    Instant restored = Instant.now();
    JdbcTemplate restoredJdbc = new JdbcTemplate(new DriverManagerDataSource(
        postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/" + restoredDb), postgres.getUsername(),
        postgres.getPassword()));
    AuditVerifier.Result chain = AuditVerifier.verify(restoredJdbc);
    assertThat(chain.valid()).as(chain.message()).isTrue();
    assertThat(chain.entries()).isPositive();
    Long companies = restoredJdbc.queryForObject("SELECT count(*) FROM platform.company", Long.class);
    boolean dataOk = companies != null && companies >= 0
        && restoredJdbc.queryForObject("SELECT count(*) FROM platform.app_role", Long.class) > 20;

    // the restored backup is the reported, verified restore point
    Map<String, Object> backup = backupBy(unique("agent"),
        OffsetDateTime.ofInstant(incident, java.time.ZoneOffset.UTC).minusMinutes(1), sha, admin, "ERP_ADMIN");
    operations.verifyBackup((UUID) backup.get("id"), sha);
    Map<String, Object> exercise = operations.recordExercise(new OperationsService.ExerciseCommand(
        "Perte du serveur de base de données — restauration complète", (UUID) backup.get("id"),
        OffsetDateTime.ofInstant(incident, java.time.ZoneOffset.UTC),
        OffsetDateTime.ofInstant(restored, java.time.ZoneOffset.UTC), chain.valid(), dataOk,
        "Chaîne d’audit intègre (" + chain.entries() + " entrées), rôles présents"));
    assertThat(exercise.get("rtoTarget")).isEqualTo(240);
    assertThat(exercise.get("rpoTarget")).isEqualTo(1440);
    assertThat(exercise.get("withinTargets")).isEqualTo(true);
    UUID id = (UUID) exercise.get("id");
    // the performer does not validate his own exercise
    assertThatThrownBy(() -> operations.validateExercise(id, "ok")).isInstanceOf(BusinessException.class);

    // an exercise out of target (RTO 6 h > 4 h) or with a broken chain cannot be validated
    Map<String, Object> late = operations.recordExercise(new OperationsService.ExerciseCommand(
        "Restauration depuis le site de secours", (UUID) backup.get("id"),
        OffsetDateTime.ofInstant(incident, java.time.ZoneOffset.UTC),
        OffsetDateTime.ofInstant(incident.plus(6, ChronoUnit.HOURS), java.time.ZoneOffset.UTC), true, true,
        "Transfert réseau trop lent"));
    assertThat(late.get("withinTargets")).isEqualTo(false);
    // an unverified backup is not a restore point
    Map<String, Object> unverified = backupBy(unique("agent"), OffsetDateTime.now().minusHours(1),
        "ef".repeat(32), admin, "ERP_ADMIN");
    assertThatThrownBy(() -> operations.recordExercise(new OperationsService.ExerciseCommand("Scénario",
        (UUID) unverified.get("id"), OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(5), true, true, null)))
        .hasMessage("OPS_DR_BACKUP_NOT_VERIFIED");

    users.as(unique("rssi"), "SECURITY_ADMIN");
    assertThatThrownBy(() -> operations.validateExercise((UUID) late.get("id"), "ok")).hasMessage("OPS_DR_TARGETS");
    assertThat(operations.rejectExercise((UUID) late.get("id"), "RTO dépassé : ajouter une réplique")
        .get("status")).isEqualTo("REJECTED");
    Map<String, Object> validated = operations.validateExercise(id, "Exercice conforme");
    assertThat(validated.get("status")).isEqualTo("VALIDATED");

    // history of the exercises, each traced
    assertThat(operations.exercises(null, 0, 500).content()).extracting(r -> r.get("id")).contains(id,
        late.get("id"));
    @SuppressWarnings("unchecked")
    List<AuditTrail.Change> history = (List<AuditTrail.Change>) operations.exercise(id).get("history");
    assertThat(history).extracting(AuditTrail.Change::action).containsExactly("RECORD", "VALIDATE");
  }

  // ------------------------------------------------------------------ environments and versions

  @Test
  @Requirement({"EXT-0429", "EXT-0433", "EXT-0434", "EXT-0435"})
  void deploymentsAreJournaledPerEnvironmentWithMigrationLevelsAndDowngradesAreRefused() {
    String env = "TEST-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    assertThat(deployments.record(env, "1.2.0", "a1b2c3d", Instant.now())).isTrue();
    // same version and migration level: nothing new
    assertThat(deployments.record(env, "1.2.0", "a1b2c3d", Instant.now())).isFalse();
    assertThat(deployments.record(env, "1.10.0", "d4e5f6a", Instant.now())).isTrue();
    // a version older than the deployed one is refused (rollback = restore a backup)
    assertThatThrownBy(() -> deployments.record(env, "1.9.3", "0a0a0a0", Instant.now()))
        .hasMessage("OPS_DEPLOY_DOWNGRADE");
    assertThat(DeploymentJournal.compare("1.10.0", "1.9.3")).isPositive();
    assertThat(DeploymentJournal.compare("0.1.0-SNAPSHOT", "0.1.0")).isZero();

    users.as(unique("admin"), "ERP_ADMIN");
    var journal = operations.deployments(env, 0, 10).content();
    assertThat(journal).extracting(r -> r.get("appVersion")).containsExactly("1.10.0", "1.2.0");
    assertThat((String) journal.get(0).get("migrations")).containsPattern("platform=2[0-9]+");
    users.as(unique("buyer"), "BUYER");
    assertThatThrownBy(() -> operations.deployments(env, 0, 10)).hasMessage("ACCESS_DENIED");
  }

  // ------------------------------------------------------------------ reversibility

  @Test
  @Requirement({"EXT-0439", "EXT-0440", "EXT-0441"})
  void reversibilityExportIsValidatedProducedVerifiedAndEveryDownloadTraced() throws Exception {
    String admin = unique("admin");
    users.as(admin, "ERP_ADMIN");
    Company company = organization.createCompany(new OrganizationService.CompanyCommand(unique("REV"),
        "Société réversibilité", "DZD", "Africa/Algiers", null, 1, true));
    organization.createSite(company.getId(), new OrganizationService.SiteCommand("S1", "Site 1", "PLANT",
        "Alger", "Alger", null, true));
    assertThatThrownBy(() -> reversibility.request(company.getId(), "court")).hasMessage("REASON_REQUIRED");
    Map<String, Object> request = reversibility.request(company.getId(), "Fin de contrat : restitution des données");
    UUID id = (UUID) request.get("id");
    // the requester neither validates nor produces it
    assertThatThrownBy(() -> reversibility.validate(id)).hasMessage("ACCESS_DENIED");
    users.as(unique("auditor"), "AUDITOR");
    assertThatThrownBy(() -> reversibility.request(company.getId(), "Export pour audit externe"))
        .hasMessage("ACCESS_DENIED");

    users.as(unique("rssi"), "SECURITY_ADMIN");
    Map<String, Object> produced = reversibility.validate(id);
    assertThat(produced.get("status")).isEqualTo("PRODUCED");
    assertThat(((Number) produced.get("tables")).intValue()).isGreaterThan(3);
    assertThat(((Number) produced.get("rows")).longValue()).isGreaterThanOrEqualTo(2);
    assertThat(reversibility.manifest(id)).contains("data/platform.company.csv").contains("data/platform.site.csv")
        .contains("sha256");
    assertThat(reversibility.verify(id).get("valid")).isEqualTo(true);

    users.as(admin, "ERP_ADMIN");
    ReversibilityService.Archive archive = reversibility.download(id);
    List<String> files = new ArrayList<>();
    String siteCsv = null;
    try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive.bytes()))) {
      for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
        files.add(e.getName());
        byte[] content = zip.readAllBytes();
        if (e.getName().equals("data/platform.site.csv")) {
          siteCsv = new String(content, StandardCharsets.UTF_8);
        }
      }
    }
    assertThat(files).contains("manifest.json", "README.txt", "data/platform.company.csv");
    assertThat(siteCsv).contains("S1").contains("Site 1").doesNotContain("CORSO");
    // history: downloads are counted, logged and traced
    reversibility.download(id);
    Map<String, Object> traced = reversibility.get(id);
    assertThat(traced.get("downloads")).isEqualTo(2);
    @SuppressWarnings("unchecked")
    List<AuditTrail.Change> history = (List<AuditTrail.Change>) traced.get("history");
    assertThat(history).extracting(AuditTrail.Change::action)
        .containsExactly("REQUEST", "PRODUCE", "DOWNLOAD", "DOWNLOAD");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM platform.export_log WHERE object_type = 'reversibility'"
        + " AND filters LIKE ?", Long.class, "%" + produced.get("number") + "%")).isEqualTo(2L);
    assertThat(reversibility.list(company.getId(), 0, 10).content()).hasSize(1);
  }
}
