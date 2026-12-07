package dz.dnd.erp.platform.internal.operations;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.Errors;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Backups and disaster recovery (EXT-0421..0426). The backup job ({@code deploy/backup/backup.sh}) reports every run
 * with its SHA-256 fingerprint; a run is a valid restore point only when it succeeded, is encrypted (rule
 * {@code OPS_BACKUP_ENCRYPTED}) and its fingerprint was verified. The age of the last valid restore point is checked
 * against the RPO (rule {@code OPS_BACKUP_RPO}, hours). A recovery exercise restores a verified backup, measures RTO /
 * RPO against the parameterised targets, checks the audit chain of the restored database, and is validated by another
 * user (SoD {@code OPS_DR_VALIDATION}); out-of-target exercises cannot be validated (rule {@code OPS_DR_TARGETS}).
 */
@Service
@Transactional
public class OperationsService {

  /** A backup run reported by the backup job. */
  public record BackupReport(String kind, String target, OffsetDateTime startedAt, OffsetDateTime endedAt,
      String status, Long sizeBytes, String sha256, Boolean encrypted, String detail) {
  }

  /** A recovery exercise. */
  public record ExerciseCommand(String scenario, UUID backupId, OffsetDateTime incidentAt, OffsetDateTime restoredAt,
      Boolean auditChainOk, Boolean dataChecksOk, String findings) {
  }

  private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)
      .withZone(ZoneOffset.UTC);
  private static final String BACKUP_SELECT = """
      SELECT id, number, kind, target, started_at AS "startedAt", ended_at AS "endedAt", status,
             size_bytes AS "sizeBytes",
             sha256, encrypted, detail, reported_by AS "reportedBy", verified_at AS "verifiedAt",
             verified_by AS "verifiedBy", verification, created_at AS "createdAt"
        FROM platform.backup_run""";
  private static final String DR_SELECT = """
      SELECT d.id, d.number, d.scenario, d.backup_id AS "backupId", b.number AS "backupNumber",
             d.incident_at AS "incidentAt", d.restored_at AS "restoredAt", d.rto_minutes AS "rtoMinutes",
             d.rpo_minutes AS "rpoMinutes", d.rto_target AS "rtoTarget", d.rpo_target AS "rpoTarget",
             d.audit_chain_ok AS "auditChainOk", d.data_checks_ok AS "dataChecksOk", d.findings, d.status,
             d.performed_by AS "performedBy", d.performed_at AS "performedAt", d.validated_by AS "validatedBy",
             d.validated_at AS "validatedAt", d.validation_comment AS "validationComment",
             (d.rto_minutes <= d.rto_target AND d.rpo_minutes <= d.rpo_target AND d.audit_chain_ok
              AND d.data_checks_ok) AS "withinTargets"
        FROM platform.dr_exercise d JOIN platform.backup_run b ON b.id = d.backup_id""";

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final AuditTrail audit;
  private final ControlRules rules;
  private final Parameters parameters;
  private final SegregationOfDuties sod;
  private final Notifications notifications;
  private final Actors actors;

  OperationsService(JdbcTemplate jdbc, AccessControl access, AuditTrail audit, ControlRules rules,
      Parameters parameters, SegregationOfDuties sod, Notifications notifications, Actors actors) {
    this.jdbc = jdbc;
    this.access = access;
    this.audit = audit;
    this.rules = rules;
    this.parameters = parameters;
    this.sod = sod;
    this.notifications = notifications;
    this.actors = actors;
  }

  // ---------------------------------------------------------------- backups

  public Map<String, Object> reportBackup(BackupReport report) {
    access.require("platform:backup:create");
    if (report.kind() == null || report.kind().isBlank() || report.target() == null || report.target().isBlank()
        || report.startedAt() == null || report.endedAt() == null || report.endedAt().isBefore(report.startedAt())) {
      throw new BusinessException("OPS_BACKUP_INVALID");
    }
    String status = "SUCCESS".equalsIgnoreCase(report.status()) ? "SUCCESS" : "FAILED";
    boolean encrypted = Boolean.TRUE.equals(report.encrypted());
    String detail = report.detail();
    if ("SUCCESS".equals(status)) {
      if (report.sha256() == null || !report.sha256().matches("[0-9a-fA-F]{64}")) {
        throw new BusinessException("OPS_BACKUP_CHECKSUM_REQUIRED");
      }
      ControlRules.Mode mode = rules.rule("OPS_BACKUP_ENCRYPTED", null).map(ControlRules.Rule::mode)
          .orElse(ControlRules.Mode.BLOCK);
      if (!encrypted && mode == ControlRules.Mode.BLOCK) {
        // kept in the journal, never a restore point
        status = "FAILED";
        detail = "OPS_BACKUP_ENCRYPTED: sauvegarde non chiffrée refusée" + (detail == null ? "" : " — " + detail);
      }
    }
    UUID id = UUID.randomUUID();
    String number = "BKP-" + STAMP.format(report.startedAt().toInstant()) + "-" + id.toString().substring(0, 4);
    jdbc.update("""
        INSERT INTO platform.backup_run (id, number, kind, target, started_at, ended_at, status, size_bytes, sha256,
          encrypted, detail, reported_by, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())""", id, number,
        report.kind().trim().toUpperCase(Locale.ROOT),
        report.target().trim(), Timestamp.from(report.startedAt().toInstant()),
        Timestamp.from(report.endedAt().toInstant()), status, report.sizeBytes() == null ? 0 : report.sizeBytes(),
        report.sha256() == null ? null : report.sha256().toLowerCase(Locale.ROOT), encrypted, detail, actors.current());
    Map<String, Object> row = backup(id);
    audit.record("platform", "BackupRun", id.toString(), "REPORT", null, snapshot(row), detail, null);
    if ("FAILED".equals(status)) {
      notifications.notifyRole("ERP_ADMIN", "OPERATIONS", "Sauvegarde en échec", number + " : " + detail,
          "/admin/operations");
    }
    return row;
  }

  /** Integrity check of a backup file: the fingerprint observed on the stored file must match the reported one. */
  public Map<String, Object> verifyBackup(UUID id, String observedSha256) {
    access.require("platform:backup:update");
    Map<String, Object> before = backup(id);
    if (!"SUCCESS".equals(before.get("status"))) {
      throw Errors.conflict("OPS_BACKUP_NOT_SUCCESSFUL", before.get("number"));
    }
    boolean ok = observedSha256 != null && observedSha256.equalsIgnoreCase((String) before.get("sha256"));
    jdbc.update("UPDATE platform.backup_run SET verification = ?, verified_at = now(), verified_by = ? WHERE id = ?",
        ok ? "OK" : "MISMATCH", actors.current(), id);
    Map<String, Object> after = backup(id);
    audit.record("platform", "BackupRun", id.toString(), "VERIFY", snapshot(before), snapshot(after),
        ok ? null : "Empreinte observée " + observedSha256, null);
    if (!ok) {
      notifications.notifyRole("SECURITY_ADMIN", "SECURITY", "Sauvegarde altérée",
          before.get("number") + " : empreinte différente de l’empreinte déclarée", "/admin/operations");
    }
    return after;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> backups(String status, int page, int size) {
    access.require("platform:backup:read");
    return page(BACKUP_SELECT, " WHERE (CAST(? AS VARCHAR) IS NULL OR status = ?)", "started_at DESC, id",
        new Object[] {status, status}, page, size);
  }

  /** Restore point status against the RPO rule (hours). */
  @Transactional(readOnly = true)
  public Map<String, Object> backupStatus() {
    access.require("platform:backup:read");
    return computeBackupStatus(Instant.now());
  }

  Map<String, Object> computeBackupStatus(Instant now) {
    ControlRules.Rule rule = rules.rule("OPS_BACKUP_RPO", null)
        .orElse(new ControlRules.Rule("OPS_BACKUP_RPO", ControlRules.Mode.BLOCK, new BigDecimal("26")));
    List<Map<String, Object>> last = jdbc.queryForList(BACKUP_SELECT
        + " WHERE status = 'SUCCESS' AND encrypted AND verification = 'OK' ORDER BY ended_at DESC LIMIT 1");
    Map<String, Object> status = new LinkedHashMap<>();
    status.put("rpoHours", rule.threshold());
    status.put("mode", rule.mode().name());
    if (last.isEmpty()) {
      status.put("status", rule.mode() == ControlRules.Mode.OFF ? "OK" : "NO_RESTORE_POINT");
      return status;
    }
    Instant ended = ((Timestamp) last.get(0).get("endedAt")).toInstant();
    BigDecimal ageHours = BigDecimal.valueOf(Duration.between(ended, now).toMinutes())
        .divide(BigDecimal.valueOf(60), 2, java.math.RoundingMode.HALF_UP);
    status.put("lastRestorePoint", last.get(0));
    status.put("ageHours", ageHours);
    boolean overdue = rule.mode() != ControlRules.Mode.OFF && rule.threshold() != null
        && ageHours.compareTo(rule.threshold()) > 0;
    status.put("status", overdue ? "OVERDUE" : "OK");
    return status;
  }

  /** Hourly RPO check: the administrators are alerted when no valid restore point is recent enough. */
  @Scheduled(cron = "${erp.operations.backup-check-cron:0 15 * * * *}")
  @SchedulerLock(name = "backup-rpo-check", lockAtMostFor = "PT10M")
  public void checkRpo() {
    Map<String, Object> status = computeBackupStatus(Instant.now());
    if (!"OK".equals(status.get("status"))) {
      notifications.notifyRole("ERP_ADMIN", "OPERATIONS", "Objectif de sauvegarde (RPO) dépassé",
          "Dernier point de restauration valide : " + status.getOrDefault("ageHours", "aucun") + " h",
          "/admin/operations");
    }
  }

  // ---------------------------------------------------------------- disaster recovery exercises

  public Map<String, Object> recordExercise(ExerciseCommand cmd) {
    access.require("platform:dr:create");
    if (cmd.scenario() == null || cmd.scenario().trim().length() < 5 || cmd.backupId() == null
        || cmd.incidentAt() == null || cmd.restoredAt() == null || cmd.restoredAt().isBefore(cmd.incidentAt())
        || cmd.auditChainOk() == null || cmd.dataChecksOk() == null) {
      throw new BusinessException("OPS_DR_INVALID");
    }
    Map<String, Object> backup = backup(cmd.backupId());
    if (!"SUCCESS".equals(backup.get("status")) || !"OK".equals(backup.get("verification"))) {
      throw Errors.conflict("OPS_DR_BACKUP_NOT_VERIFIED", backup.get("number"));
    }
    Instant backupEnd = ((Timestamp) backup.get("endedAt")).toInstant();
    if (cmd.incidentAt().toInstant().isBefore(backupEnd)) {
      throw new BusinessException("OPS_DR_INVALID");
    }
    long rto = Duration.between(cmd.incidentAt(), cmd.restoredAt()).toMinutes();
    long rpo = Duration.between(backupEnd, cmd.incidentAt().toInstant()).toMinutes();
    int rtoTarget = parameters.integer("ops.dr.rto-minutes", null, 240);
    int rpoTarget = parameters.integer("ops.dr.rpo-minutes", null, 1440);
    UUID id = UUID.randomUUID();
    String number = "PRA-" + STAMP.format(Instant.now()) + "-" + id.toString().substring(0, 4);
    jdbc.update("""
        INSERT INTO platform.dr_exercise (id, number, scenario, backup_id, incident_at, restored_at, rto_minutes,
          rpo_minutes, rto_target, rpo_target, audit_chain_ok, data_checks_ok, findings, status, performed_by,
          performed_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'RECORDED', ?, now())""", id, number, cmd.scenario().trim(),
        cmd.backupId(), Timestamp.from(cmd.incidentAt().toInstant()), Timestamp.from(cmd.restoredAt().toInstant()),
        rto, rpo, rtoTarget, rpoTarget, cmd.auditChainOk(), cmd.dataChecksOk(), cmd.findings(), actors.current());
    Map<String, Object> row = exercise(id, false);
    audit.record("platform", "DrExercise", id.toString(), "RECORD", null, drSnapshot(row), cmd.findings(), null);
    notifications.notifyRole("SECURITY_ADMIN", "OPERATIONS", "Exercice PRA à valider", number, "/admin/operations");
    return row;
  }

  public Map<String, Object> validateExercise(UUID id, String comment) {
    access.require("platform:dr:validate");
    Map<String, Object> before = recorded(id);
    sod.assertDistinct("OPS_DR_VALIDATION", (String) before.get("performedBy"), actors.current());
    rules.enforce("OPS_DR_TARGETS", null, !Boolean.TRUE.equals(before.get("withinTargets")),
        before.get("rtoMinutes"), before.get("rtoTarget"), before.get("rpoMinutes"), before.get("rpoTarget"));
    return decide(id, before, "VALIDATED", comment);
  }

  public Map<String, Object> rejectExercise(UUID id, String comment) {
    access.require("platform:dr:validate");
    if (comment == null || comment.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Map<String, Object> before = recorded(id);
    sod.assertDistinct("OPS_DR_VALIDATION", (String) before.get("performedBy"), actors.current());
    return decide(id, before, "REJECTED", comment);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> exercise(UUID id) {
    access.require("platform:dr:read");
    return exercise(id, true);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> exercises(String status, int page, int size) {
    access.require("platform:dr:read");
    return page(DR_SELECT, " WHERE (CAST(? AS VARCHAR) IS NULL OR d.status = ?)", "d.performed_at DESC, d.id",
        new Object[] {status, status}, page, size);
  }

  // ---------------------------------------------------------------- deployments

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> deployments(String environment, int page, int size) {
    access.require("platform:deployment:read");
    return page("""
        SELECT id, environment, app_version AS "appVersion", git_commit AS "gitCommit", build_time AS "buildTime",
               migrations, started_at AS "startedAt", started_by AS "startedBy"
          FROM platform.deployment""", " WHERE (CAST(? AS VARCHAR) IS NULL OR environment = ?)", "started_at DESC, id",
        new Object[] {environment, environment}, page, size);
  }

  // ---------------------------------------------------------------- helpers

  private Map<String, Object> decide(UUID id, Map<String, Object> before, String status, String comment) {
    jdbc.update("""
        UPDATE platform.dr_exercise SET status = ?, validated_by = ?, validated_at = now(), validation_comment = ?,
          version = version + 1 WHERE id = ?""", status, actors.current(), comment, id);
    Map<String, Object> after = exercise(id, false);
    audit.record("platform", "DrExercise", id.toString(), "VALIDATED".equals(status) ? "VALIDATE" : "REJECT",
        drSnapshot(before), drSnapshot(after), comment, null);
    return after;
  }

  private Map<String, Object> recorded(UUID id) {
    Map<String, Object> row = exercise(id, false);
    if (!"RECORDED".equals(row.get("status"))) {
      throw Errors.conflict("OPS_DR_NOT_RECORDED", row.get("status"));
    }
    return row;
  }

  Map<String, Object> backup(UUID id) {
    List<Map<String, Object>> rows = jdbc.queryForList(BACKUP_SELECT + " WHERE id = ?", id);
    if (rows.isEmpty()) {
      throw Errors.notFound("BackupRun", id);
    }
    return new LinkedHashMap<>(rows.get(0));
  }

  private Map<String, Object> exercise(UUID id, boolean withHistory) {
    List<Map<String, Object>> rows = jdbc.queryForList(DR_SELECT + " WHERE d.id = ?", id);
    if (rows.isEmpty()) {
      throw Errors.notFound("DrExercise", id);
    }
    Map<String, Object> row = new LinkedHashMap<>(rows.get(0));
    if (withHistory) {
      row.put("history", audit.history("platform", "DrExercise", id.toString()));
    }
    return row;
  }

  private PageResponse<Map<String, Object>> page(String select, String where, String order, Object[] args, int page,
      int size) {
    int limit = Math.min(Math.max(1, size), 500);
    String from = select.substring(select.lastIndexOf("FROM platform."));
    Long total = jdbc.queryForObject("SELECT count(*) " + from + where, Long.class, args);
    Object[] all = java.util.Arrays.copyOf(args, args.length + 2);
    all[args.length] = limit;
    all[args.length + 1] = (long) Math.max(0, page) * limit;
    List<Map<String, Object>> rows = jdbc.queryForList(select + where + " ORDER BY " + order + " LIMIT ? OFFSET ?",
        all);
    long count = total == null ? 0 : total;
    return new PageResponse<>(rows, Math.max(0, page), limit, count, (int) ((count + limit - 1) / limit));
  }

  private static Map<String, Object> snapshot(Map<String, Object> row) {
    Map<String, Object> s = new LinkedHashMap<>();
    for (String k : List.of("number", "kind", "target", "status", "sizeBytes", "sha256", "encrypted",
        "verification")) {
      s.put(k, String.valueOf(row.get(k)));
    }
    return s;
  }

  private static Map<String, Object> drSnapshot(Map<String, Object> row) {
    Map<String, Object> s = new LinkedHashMap<>();
    for (String k : List.of("number", "backupNumber", "rtoMinutes", "rtoTarget", "rpoMinutes", "rpoTarget",
        "auditChainOk", "dataChecksOk", "status", "validatedBy")) {
      s.put(k, String.valueOf(row.get(k)));
    }
    return s;
  }
}
