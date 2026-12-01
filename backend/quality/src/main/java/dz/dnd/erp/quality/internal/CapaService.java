package dz.dnd.erp.quality.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CAPA (Q2R PCI 5/6) and audits (SCE-029): structured root-cause analysis, plan validated by another user than its
 * owner, actions with evidence, effectiveness checked by quality after the parameterised delay (never by the owner);
 * audits with findings, corrective actions and evidence documents, closed when every finding has a validated plan.
 */
@Service
@Transactional
public class CapaService {

  private static final Set<String> METHODS = Set.of("FIVE_WHY", "ISHIKAWA", "EIGHT_D");

  public record Action(String description, String owner, LocalDate dueDate) {
  }

  private final JdbcTemplate jdbc;
  private final QualitySupport support;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final DocumentStore documents;

  CapaService(JdbcTemplate jdbc, QualitySupport support, AccessControl access, SegregationOfDuties sod,
      Parameters parameters, NumberingService numbering, AuditTrail audit, Notifications notifications,
      DocumentStore documents) {
    this.jdbc = jdbc;
    this.support = support;
    this.access = access;
    this.sod = sod;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.notifications = notifications;
    this.documents = documents;
  }

  // ------------------------------------------------------------------ CAPA

  public UUID create(UUID companyId, String kind, UUID nonconformityId, UUID findingId, String title, String owner) {
    access.require("quality:capa:create");
    QualitySupport.requireText(title, 5, "QUA_TITLE_REQUIRED");
    QualitySupport.requireText(owner, 2, "QUA_OWNER_REQUIRED");
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "QUALITY_CAPA", LocalDate.now());
    jdbc.update("INSERT INTO quality.capa (id, company_id, number, kind, nonconformity_id, finding_id, title, owner, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number,
        kind == null ? "CORRECTIVE" : kind, nonconformityId, findingId, title, owner, support.me(),
        Timestamp.from(Instant.now()));
    if (findingId != null) {
      jdbc.update("UPDATE quality.audit_finding SET capa_id = ? WHERE id = ?", id, findingId);
    }
    audit.record("quality", "Capa", number, "CREATE", null, Map.of("owner", owner), title, companyId);
    notifications.notifyUser(owner, "QUALITY", "CAPA " + number + " vous est affectée", title, "/quality/capas/" + id);
    return id;
  }

  /** Analysis (PCI 5): a structured method and the root cause, plus at least one dated action. */
  public Map<String, Object> analyse(UUID capaId, String method, String rootCause, List<Action> actions) {
    access.require("quality:capa:update");
    Map<String, Object> c = support.rowForUpdate("capa", capaId);
    requireStatus(c, "DRAFT");
    if (method == null || !METHODS.contains(method)) {
      throw new BusinessException("QUA_CAPA_METHOD_REQUIRED");
    }
    QualitySupport.requireText(rootCause, 20, "QUA_CAPA_ROOT_CAUSE_REQUIRED");
    if (actions == null || actions.isEmpty()) {
      throw new BusinessException("QUA_CAPA_ACTIONS_REQUIRED");
    }
    jdbc.update("UPDATE quality.capa SET method = ?, root_cause = ?, version = version + 1 WHERE id = ?", method,
        rootCause, capaId);
    jdbc.update("DELETE FROM quality.capa_action WHERE capa_id = ?", capaId);
    int seq = 10;
    for (Action a : actions) {
      QualitySupport.requireText(a.description(), 5, "QUA_CAPA_ACTIONS_REQUIRED");
      jdbc.update("INSERT INTO quality.capa_action (id, capa_id, seq, description, owner, due_date) VALUES (?, ?, "
          + "?, ?, "
          + "?, ?)", UUID.randomUUID(), capaId, seq, a.description(), a.owner() == null ? c.get("owner") : a.owner(),
          a.dueDate() == null ? LocalDate.now().plusDays(30) : a.dueDate());
      seq += 10;
    }
    audit.record("quality", "Capa", (String) c.get("number"), "ANALYSE", null, Map.of("method", method, "actions",
        actions.size()), rootCause, (UUID) c.get("company_id"));
    return get(capaId);
  }

  /** Plan validation (PCI 5): never by the owner of the CAPA alone. */
  public Map<String, Object> validatePlan(UUID capaId) {
    access.require("quality:capa:validate");
    Map<String, Object> c = support.rowForUpdate("capa", capaId);
    requireStatus(c, "DRAFT");
    if (c.get("root_cause") == null) {
      throw new BusinessException("QUA_CAPA_ROOT_CAUSE_REQUIRED");
    }
    sod.assertDistinct("Q2R_CAPA_PLAN", (String) c.get("owner"), support.me());
    jdbc.update("UPDATE quality.capa SET status = 'PLAN_VALIDATED', plan_validated_by = ?, plan_validated_at = ?, "
        + "version = version + 1 WHERE id = ?", support.me(), Timestamp.from(Instant.now()), capaId);
    audit.record("quality", "Capa", (String) c.get("number"), "VALIDATE_PLAN", Map.of("status", "DRAFT"),
        Map.of("status", "PLAN_VALIDATED"), null, (UUID) c.get("company_id"));
    return get(capaId);
  }

  /** An action is done with its evidence; when all are done the CAPA is implemented and its check scheduled. */
  public Map<String, Object> completeAction(UUID actionId, String evidence) {
    access.require("quality:capa:update");
    QualitySupport.requireText(evidence, 5, "QUA_EVIDENCE_REQUIRED");
    Map<String, Object> a = support.rowForUpdate("capa_action", actionId);
    Map<String, Object> c = support.rowForUpdate("capa", (UUID) a.get("capa_id"));
    requireStatus(c, "PLAN_VALIDATED");
    if (a.get("done_at") != null) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", c.get("number"), "DONE");
    }
    jdbc.update("UPDATE quality.capa_action SET done_by = ?, done_at = ?, evidence = ? WHERE id = ?", support.me(),
        Timestamp.from(Instant.now()), evidence, actionId);
    Long open = jdbc.queryForObject("SELECT count(*) FROM quality.capa_action WHERE capa_id = ? AND done_at IS NULL",
        Long.class, c.get("id"));
    if (open == 0) {
      UUID company = (UUID) c.get("company_id");
      int months = parameters.integer("quality.capa-effectiveness-months", company, 3);
      LocalDate due = LocalDate.now().plusMonths(months);
      jdbc.update("UPDATE quality.capa SET status = 'IMPLEMENTED', implemented_by = ?, implemented_at = ?, "
          + "effectiveness_due = ?, version = version + 1 WHERE id = ?", support.me(), Timestamp.from(Instant.now()),
          due, c.get("id"));
      audit.record("quality", "Capa", (String) c.get("number"), "IMPLEMENTED", null, Map.of("effectivenessDue",
          due.toString()), null, company);
    }
    return get((UUID) c.get("id"));
  }

  /**
   * Effectiveness (PCI 6): not before the due date (N + x months), by quality, never by the owner nor an executor
   * of the actions. Ineffective: the CAPA stays open as INEFFECTIVE and a new analysis is required.
   */
  public Map<String, Object> checkEffectiveness(UUID capaId, boolean effective, String comment) {
    access.require("quality:capa:validate");
    QualitySupport.requireText(comment, 10, "REASON_REQUIRED");
    Map<String, Object> c = support.rowForUpdate("capa", capaId);
    requireStatus(c, "IMPLEMENTED");
    LocalDate due = ((java.sql.Date) c.get("effectiveness_due")).toLocalDate();
    if (LocalDate.now().isBefore(due)) {
      throw new BusinessException("QUA_CAPA_EFFECTIVENESS_TOO_EARLY", c.get("number"), due);
    }
    sod.assertDistinct("Q2R_CAPA_EFFECTIVENESS", (String) c.get("owner"), support.me());
    for (String doer : jdbc.queryForList("SELECT DISTINCT done_by FROM quality.capa_action WHERE capa_id = ?",
        String.class, capaId)) {
      sod.assertDistinct("Q2R_CAPA_EFFECTIVENESS", doer, support.me());
    }
    String status = effective ? "CLOSED" : "INEFFECTIVE";
    jdbc.update("UPDATE quality.capa SET status = ?, effectiveness_by = ?, effectiveness_at = ?, "
        + "effectiveness_comment = ?, version = version + 1 WHERE id = ?", status, support.me(),
        Timestamp.from(Instant.now()), comment, capaId);
    audit.record("quality", "Capa", (String) c.get("number"), "EFFECTIVENESS", Map.of("status", "IMPLEMENTED"),
        Map.of("status", status), comment, (UUID) c.get("company_id"));
    return get(capaId);
  }

  private static void requireStatus(Map<String, Object> row, String status) {
    if (!status.equals(row.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", row.get("number"), row.get("status"));
    }
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID capaId) {
    access.require("quality:capa:read");
    Map<String, Object> c = support.describe(support.row("capa", capaId));
    c.put("actions", jdbc.queryForList("SELECT * FROM quality.capa_action WHERE capa_id = ? ORDER BY seq", capaId));
    if (c.get("nonconformity_id") != null) {
      c.put("nonconformity_number", jdbc.queryForObject("SELECT number FROM quality.nonconformity WHERE id = ?",
          String.class, c.get("nonconformity_id")));
    }
    return c;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, int page, int size) {
    access.require("quality:capa:read");
    String st = status == null ? "" : status;
    return support.page("SELECT * FROM quality.capa WHERE company_id = ? AND (? = '' OR status = ?) ORDER BY "
        + "created_at DESC, number DESC", "SELECT count(*) FROM quality.capa WHERE company_id = ? AND (? = '' OR "
        + "status "
        + "= ?)", List.of(companyId, st, st), page, size);
  }

  // ------------------------------------------------------------------ audits

  public UUID planAudit(UUID companyId, String kind, String scope, UUID partnerId, LocalDate date, String leadAuditor) {
    access.require("quality:audit:create");
    QualitySupport.requireText(scope, 5, "QUA_SCOPE_REQUIRED");
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "QUALITY_AUDIT", LocalDate.now());
    jdbc.update("INSERT INTO quality.audit (id, company_id, number, kind, scope, partner_id, planned_date, "
        + "lead_auditor, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number, kind,
        scope, partnerId, date == null ? LocalDate.now() : date, leadAuditor == null ? support.me() : leadAuditor,
        support.me(), Timestamp.from(Instant.now()));
    audit.record("quality", "Audit", number, "PLAN", null, Map.of("kind", kind, "date", String.valueOf(date)), scope,
        companyId);
    return id;
  }

  /** A finding; a minor or major one gets a corrective action owned by the audited process owner. */
  public Map<String, Object> addFinding(UUID auditId, String severity, String requirement, String description,
      String capaOwner) {
    access.require("quality:audit:update");
    QualitySupport.requireText(description, 10, "QUA_FINDING_REQUIRED");
    Map<String, Object> a = support.rowForUpdate("audit", auditId);
    if (!"PLANNED".equals(a.get("status")) && !"IN_PROGRESS".equals(a.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", a.get("number"), a.get("status"));
    }
    Integer seq = jdbc.queryForObject("SELECT coalesce(max(seq), 0) + 1 FROM quality.audit_finding WHERE audit_id = ?",
        Integer.class, auditId);
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO quality.audit_finding (id, audit_id, seq, severity, requirement, description, "
        + "recorded_by, recorded_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, auditId, seq, severity, requirement,
        description, support.me(), Timestamp.from(Instant.now()));
    jdbc.update("UPDATE quality.audit SET status = 'IN_PROGRESS' WHERE id = ? AND status = 'PLANNED'", auditId);
    if (!"OBSERVATION".equals(severity)) {
      create((UUID) a.get("company_id"), "CORRECTIVE", null, id, "Audit " + a.get("number") + " — constat " + seq,
          capaOwner == null ? (String) a.get("lead_auditor") : capaOwner);
    }
    return getAudit(auditId);
  }

  /** Evidence document of an audit (DMS). */
  public Map<String, Object> attachEvidence(UUID auditId, String title, String filename, String contentType,
      byte[] content) {
    access.require("quality:audit:update");
    Map<String, Object> a = support.row("audit", auditId);
    documents.attach((UUID) a.get("company_id"), "QualityAudit", auditId.toString(), "AUDIT_EVIDENCE", title,
        filename, contentType, content);
    return getAudit(auditId);
  }

  public Map<String, Object> report(UUID auditId, String report) {
    access.require("quality:audit:update");
    QualitySupport.requireText(report, 20, "QUA_REPORT_REQUIRED");
    Map<String, Object> a = support.rowForUpdate("audit", auditId);
    if (!"IN_PROGRESS".equals(a.get("status")) && !"PLANNED".equals(a.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", a.get("number"), a.get("status"));
    }
    jdbc.update("UPDATE quality.audit SET status = 'REPORTED', report = ?, reported_at = ? WHERE id = ?", report,
        Timestamp.from(Instant.now()), auditId);
    audit.record("quality", "Audit", (String) a.get("number"), "REPORT", null, Map.of(), report,
        (UUID) a.get("company_id"));
    return getAudit(auditId);
  }

  /** Closing: evidence attached and every minor or major finding with a validated corrective plan. */
  public Map<String, Object> closeAudit(UUID auditId) {
    access.require("quality:audit:validate");
    Map<String, Object> a = support.rowForUpdate("audit", auditId);
    if (!"REPORTED".equals(a.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", a.get("number"), a.get("status"));
    }
    if (!documents.hasDocument("QualityAudit", auditId.toString(), "AUDIT_EVIDENCE")) {
      throw new BusinessException("QUA_AUDIT_EVIDENCE_REQUIRED", a.get("number"));
    }
    Long open = jdbc.queryForObject("SELECT count(*) FROM quality.audit_finding f LEFT JOIN quality.capa c ON c.id = "
        + "f.capa_id WHERE f.audit_id = ? AND f.severity <> 'OBSERVATION' AND (c.id IS NULL OR c.status IN ('DRAFT', "
        + "'INEFFECTIVE'))", Long.class, auditId);
    if (open > 0) {
      throw new BusinessException("QUA_AUDIT_OPEN_FINDINGS", a.get("number"), open);
    }
    jdbc.update("UPDATE quality.audit SET status = 'CLOSED', closed_by = ?, closed_at = ? WHERE id = ?", support.me(),
        Timestamp.from(Instant.now()), auditId);
    audit.record("quality", "Audit", (String) a.get("number"), "CLOSE", Map.of("status", "REPORTED"),
        Map.of("status", "CLOSED"), null, (UUID) a.get("company_id"));
    return getAudit(auditId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> getAudit(UUID auditId) {
    access.require("quality:audit:read");
    Map<String, Object> a = support.describe(support.row("audit", auditId));
    a.put("findings", jdbc.queryForList("SELECT f.*, c.number AS capa_number, c.status AS capa_status FROM "
        + "quality.audit_finding f LEFT JOIN quality.capa c ON c.id = f.capa_id WHERE f.audit_id = ? ORDER BY f.seq",
        auditId));
    a.put("evidence", documents.list("QualityAudit", auditId.toString()));
    return a;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> audits(UUID companyId, int page, int size) {
    access.require("quality:audit:read");
    return support.page("SELECT * FROM quality.audit WHERE company_id = ? ORDER BY planned_date DESC, number DESC",
        "SELECT count(*) FROM quality.audit WHERE company_id = ?", List.of(companyId), page, size);
  }
}
