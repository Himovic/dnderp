package dz.dnd.erp.platform.internal.console;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.internal.audit.AuditVerifier;
import dz.dnd.erp.platform.internal.common.Errors;
import dz.dnd.erp.platform.internal.exchange.ExportService;
import dz.dnd.erp.platform.internal.helpdesk.HelpdeskService;
import dz.dnd.erp.platform.internal.workflow.WorkflowEngine;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.stereotype.Service;

/** Technical administration console: health, event queue, batch jobs (with relaunch), sessions. */
@Service
public class ConsoleService {

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final AuditTrail audit;
  private final HealthEndpoint health;
  private final IncompleteEventPublications incomplete;
  private final ExportService exports;
  private final Map<String, Supplier<Object>> jobs = new LinkedHashMap<>();

  ConsoleService(JdbcTemplate jdbc, AccessControl access, AuditTrail audit, HealthEndpoint health,
      IncompleteEventPublications incomplete, AuditVerifier auditVerifier, WorkflowEngine workflow,
      HelpdeskService helpdesk, ExportService exports) {
    this.jdbc = jdbc;
    this.exports = exports;
    this.access = access;
    this.audit = audit;
    this.health = health;
    this.incomplete = incomplete;
    jobs.put("audit-verification", auditVerifier::verifyAndRecord);
    jobs.put("workflow-escalation", () -> workflow.escalateOverdue(Instant.now()));
    jobs.put("helpdesk-sla", () -> helpdesk.escalateOverdue(Instant.now()));
  }

  /** Registers a relaunchable job (used by business modules for their batches). */
  public void registerJob(String name, Supplier<Object> job) {
    jobs.put(name, job);
  }

  public Map<String, Object> status() {
    access.require("platform:console:read");
    Map<String, Object> status = new LinkedHashMap<>();
    status.put("health", health.health().getStatus().getCode());
    status.put("pendingEvents", jdbc.queryForObject(
        "SELECT count(*) FROM platform.event_publication WHERE completion_date IS NULL", Long.class));
    status.put("lastAuditVerification", jdbc.queryForList("SELECT verified_at, entries, valid, message FROM "
        + "platform.audit_verification ORDER BY verified_at DESC LIMIT 1"));
    status.put("jobs", jobs.keySet());
    status.put("lastJobRuns", jdbc.queryForList("SELECT DISTINCT ON (job_name) job_name, started_at, finished_at, "
        + "status, message FROM platform.job_run ORDER BY job_name, started_at DESC"));
    status.put("activeUsers30min", jdbc.queryForObject("SELECT count(*) FROM platform.user_account WHERE "
        + "last_login_at > ?", Long.class, Timestamp.from(Instant.now().minus(Duration.ofMinutes(30)))));
    status.put("recentImports", jdbc.queryForList("SELECT object_type, status, total_rows, rejected_rows, "
        + "started_at FROM platform.import_job ORDER BY started_at DESC LIMIT 10"));
    return status;
  }

  /** Administration exports (DSI-166): SQL of each export, read-only, logged by the export service. */
  private static final java.util.Map<String, String> ADMIN_EXPORTS = java.util.Map.of(
      "users", "SELECT u.username, u.display_name, u.email, u.manager_username, u.active, u.valid_from, u.valid_to, "
          + "u.last_login_at FROM platform.user_account u ORDER BY u.username",
      "assignments", "SELECT u.username, r.code AS role, a.scope_type, a.scope_value, a.valid_from, a.valid_to, "
          + "a.revoked, a.revoked_reason, a.sod_override_id IS NOT NULL AS sod_override "
          + "FROM platform.role_assignment a JOIN platform.user_account u ON u.id = a.user_id "
          + "JOIN platform.app_role r ON r.id = a.role_id "
          + "ORDER BY u.username, r.code",
      "permissions", "SELECT r.code AS role, p.pattern FROM platform.role_permission p JOIN platform.app_role r ON "
          + "r.id = p.role_id ORDER BY r.code, p.pattern",
      "sod-rules", "SELECT code, process, description, permission_a, permission_b, severity, active FROM "
          + "platform.sod_rule ORDER BY code",
      "parameters", "SELECT param_key, company_id, value_type, param_value, valid_from, description FROM "
          + "platform.parameter ORDER BY param_key, company_id, valid_from",
      "control-rules", "SELECT code, company_id, mode, threshold, description FROM platform.control_rule ORDER BY "
          + "code, company_id",
      "job-runs", "SELECT job_name, started_at, finished_at, status, message FROM platform.job_run ORDER BY "
          + "started_at DESC");

  public java.util.Set<String> adminExports() {
    access.require("platform:console:read");
    return new java.util.TreeSet<>(ADMIN_EXPORTS.keySet());
  }

  /** CSV of an administration export (logged with the user in the export journal). */
  public byte[] adminExport(String kind) {
    access.require("platform:console:read");
    String sql = ADMIN_EXPORTS.get(kind);
    if (sql == null) {
      throw Errors.notFound("Export", kind);
    }
    List<Map<String, Object>> rows = jdbc.queryForList(sql);
    List<String> headers = rows.isEmpty() ? List.of("empty") : List.copyOf(rows.get(0).keySet());
    return exports.csv("admin-" + kind, "", headers, rows.stream().map(r -> (List<Object>) new java.util.ArrayList<>(
        r.values())).toList());
  }

  public Map<String, Object> runJob(String name) {
    access.require("platform:console:admin");
    Supplier<Object> job = jobs.get(name);
    if (job == null) {
      throw Errors.notFound("Job", name);
    }
    UUID runId = UUID.randomUUID();
    jdbc.update("INSERT INTO platform.job_run (id, job_name, started_at, status) VALUES (?, ?, ?, 'RUNNING')",
        runId, name, Timestamp.from(Instant.now()));
    String status = "SUCCEEDED";
    Object result;
    try {
      result = job.get();
    } catch (RuntimeException e) {
      status = "FAILED";
      result = e.getMessage();
    }
    jdbc.update("UPDATE platform.job_run SET finished_at = ?, status = ?, message = ? WHERE id = ?",
        Timestamp.from(Instant.now()), status, String.valueOf(result), runId);
    audit.record("platform", "Job", name, "RUN", null, Map.of("status", status));
    return Map.of("job", name, "status", status, "result", String.valueOf(result));
  }

  public Map<String, Object> republishEvents() {
    access.require("platform:console:admin");
    long before = jdbc.queryForObject("SELECT count(*) FROM platform.event_publication WHERE completion_date IS NULL",
        Long.class);
    incomplete.resubmitIncompletePublications(p -> true);
    audit.record("platform", "EventPublication", "*", "REPUBLISH", null, Map.of("pending", before));
    return Map.of("resubmitted", before);
  }

  public List<Map<String, Object>> jobRuns(String name) {
    access.require("platform:console:read");
    return jdbc.queryForList("SELECT * FROM platform.job_run WHERE job_name = ? ORDER BY started_at DESC LIMIT 100",
        name);
  }
}
