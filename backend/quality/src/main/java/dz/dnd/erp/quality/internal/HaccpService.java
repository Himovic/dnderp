package dz.dnd.erp.quality.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * HACCP (QUA-108): critical control points with critical limits validated by another user; monitoring records — a
 * value outside the limits needs the corrective action taken and opens a non-conformity with an alert; records are
 * verified by quality (never by the operator); late monitoring is alerted. Quality documents (versions, approval by
 * another user, review date) and quality indicators.
 */
@Service
@Transactional
public class HaccpService {

  private final JdbcTemplate jdbc;
  private final QualitySupport support;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final DocumentStore documents;
  private final NonConformityService nonconformities;

  HaccpService(JdbcTemplate jdbc, QualitySupport support, AccessControl access, SegregationOfDuties sod,
      ControlRules rules, Parameters parameters, AuditTrail audit, Notifications notifications,
      DocumentStore documents, NonConformityService nonconformities) {
    this.jdbc = jdbc;
    this.support = support;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.audit = audit;
    this.notifications = notifications;
    this.documents = documents;
    this.nonconformities = nonconformities;
  }

  public record CcpCommand(String code, String step, String hazard, String parameter, String unit, BigDecimal limitMin,
      BigDecimal limitMax, int frequencyMinutes, UUID locationId, String correctiveAction) {
  }

  // ------------------------------------------------------------------ CCP

  public UUID createCcp(UUID companyId, CcpCommand c) {
    access.require("quality:haccp:admin");
    if (c.limitMin() == null && c.limitMax() == null) {
      throw new BusinessException("QUA_TOLERANCE_REQUIRED", c.parameter());
    }
    QualitySupport.requireText(c.correctiveAction(), 10, "QUA_CORRECTIVE_ACTION_REQUIRED");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO quality.haccp_ccp (id, company_id, code, step, hazard, parameter, unit, limit_min, "
        + "limit_max, frequency_minutes, location_id, corrective_action, created_by, created_at) VALUES (?, ?, ?, "
        + "?, ?, "
        + "?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, c.code(), c.step(), c.hazard(), c.parameter(), c.unit(),
        c.limitMin(), c.limitMax(), c.frequencyMinutes(), c.locationId(), c.correctiveAction(), support.me(),
        Timestamp.from(Instant.now()));
    audit.record("quality", "HaccpCcp", c.code(), "CREATE", null, Map.of("step", c.step(), "limits",
        c.limitMin() + " .. " + c.limitMax()), c.hazard(), companyId);
    return id;
  }

  /** Critical limits validated by another user than their author (HACCP plan approval). */
  public Map<String, Object> validateCcp(UUID ccpId) {
    access.require("quality:haccp:validate");
    Map<String, Object> c = support.rowForUpdate("haccp_ccp", ccpId);
    if (!"DRAFT".equals(c.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", c.get("code"), c.get("status"));
    }
    sod.assertDistinct("HACCP_PLAN_APPROVAL", (String) c.get("created_by"), support.me());
    jdbc.update("UPDATE quality.haccp_ccp SET status = 'ACTIVE', validated_by = ?, validated_at = ? WHERE id = ?",
        support.me(), Timestamp.from(Instant.now()), ccpId);
    audit.record("quality", "HaccpCcp", (String) c.get("code"), "VALIDATE", Map.of("status", "DRAFT"),
        Map.of("status", "ACTIVE"), null, (UUID) c.get("company_id"));
    return support.row("haccp_ccp", ccpId);
  }

  /**
   * Monitoring record on an active CCP. Outside the critical limits the corrective action taken is mandatory, a
   * non-conformity is opened (with the lot when given) and quality is alerted.
   */
  public Map<String, Object> record(UUID ccpId, BigDecimal value, UUID lotId, String lotNumber, String comment) {
    access.require("quality:haccp:create");
    Map<String, Object> c = support.row("haccp_ccp", ccpId);
    if (!"ACTIVE".equals(c.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", c.get("code"), c.get("status"));
    }
    if (value == null) {
      throw new BusinessException("QUA_RESULT_REQUIRED", c.get("parameter"));
    }
    BigDecimal min = (BigDecimal) c.get("limit_min");
    BigDecimal max = (BigDecimal) c.get("limit_max");
    boolean within = (min == null || value.compareTo(min) >= 0) && (max == null || value.compareTo(max) <= 0);
    UUID company = (UUID) c.get("company_id");
    UUID nc = null;
    if (!within) {
      QualitySupport.requireText(comment, 10, "QUA_CORRECTIVE_ACTION_REQUIRED");
      rules.enforce("QUA_HACCP_DEVIATION", company, true, c.get("code"), value.toPlainString());
      nc = nonconformities.raise(company, "HACCP", (String) c.get("code"), lotId, "Écart CCP " + c.get("code") + " — "
          + c.get("parameter") + " = " + value.toPlainString() + " " + (c.get("unit") == null ? "" : c.get("unit")),
          "Limites [" + (min == null ? "" : min) + " ; " + (max == null ? "" : max) + "] — action : " + comment,
          "MAJOR");
    }
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO quality.haccp_record (id, ccp_id, measured_value, within_limits, lot_number, comment, "
        + "recorded_by, recorded_at, nonconformity_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", id, ccpId, value, within,
        lotNumber, comment, support.me(), Timestamp.from(Instant.now()), nc);
    Map<String, Object> out = new LinkedHashMap<>(jdbc.queryForMap("SELECT * FROM quality.haccp_record WHERE id = ?",
        id));
    return out;
  }

  /** Verification of monitoring records by quality (HACCP verification), never by the operator who recorded them. */
  public int verify(List<UUID> recordIds) {
    access.require("quality:haccp:validate");
    int n = 0;
    for (UUID id : recordIds) {
      Map<String, Object> r = support.rowForUpdate("haccp_record", id);
      if (r.get("verified_by") != null) {
        continue;
      }
      sod.assertDistinct("HACCP_VERIFICATION", (String) r.get("recorded_by"), support.me());
      n += jdbc.update("UPDATE quality.haccp_record SET verified_by = ?, verified_at = ? WHERE id = ?", support.me(),
          Timestamp.from(Instant.now()), id);
    }
    return n;
  }

  /** CCPs whose last record is older than their frequency × the alert factor. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> lateCcps(UUID companyId) {
    access.require("quality:haccp:read");
    return late(companyId);
  }

  private List<Map<String, Object>> late(UUID companyId) {
    BigDecimal factor = new BigDecimal(parameters.string("quality.haccp-alert-factor", companyId, "1.5"));
    return jdbc.queryForList("SELECT c.*, (SELECT max(recorded_at) FROM quality.haccp_record r WHERE r.ccp_id = c.id) "
        + "AS last_record FROM quality.haccp_ccp c WHERE c.company_id = ? AND c.status = 'ACTIVE' AND coalesce((SELECT "
        + "max(recorded_at) FROM quality.haccp_record r WHERE r.ccp_id = c.id), c.validated_at) < now() - "
        + "make_interval(mins => CAST(ceil(c.frequency_minutes * ?) AS INTEGER))", companyId, factor);
  }

  /** Scheduled: late monitoring alerted to quality once per period. */
  @Scheduled(cron = "${erp.quality.haccp-check-cron:0 */15 * * * *}")
  public void alertLateMonitoring() {
    for (UUID company : jdbc.queryForList("SELECT DISTINCT company_id FROM quality.haccp_ccp WHERE status = "
        + "'ACTIVE'", UUID.class)) {
      for (Map<String, Object> c : late(company)) {
        int updated = jdbc.update("UPDATE quality.haccp_ccp SET last_alert_at = now() WHERE id = ? AND (last_alert_at "
            + "IS NULL OR last_alert_at < now() - make_interval(mins => frequency_minutes))", c.get("id"));
        if (updated > 0) {
          notifications.notifyRole("QUALITY_MANAGER", "QUALITY", "Surveillance CCP en retard : " + c.get("code"),
              c.get("step") + " — dernier relevé " + c.get("last_record"), "/quality/haccp");
        }
      }
    }
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> ccps(UUID companyId) {
    access.require("quality:haccp:read");
    return jdbc.queryForList("SELECT c.*, (SELECT max(recorded_at) FROM quality.haccp_record r WHERE r.ccp_id = c.id) "
        + "AS last_record, (SELECT count(*) FROM quality.haccp_record r WHERE r.ccp_id = c.id AND r.verified_by IS "
        + "NULL) AS unverified FROM quality.haccp_ccp c WHERE c.company_id = ? ORDER BY c.code", companyId);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> records(UUID ccpId, int page, int size) {
    access.require("quality:haccp:read");
    return support.page("SELECT * FROM quality.haccp_record WHERE ccp_id = ? ORDER BY recorded_at DESC",
        "SELECT count(*) FROM quality.haccp_record WHERE ccp_id = ?", List.of(ccpId), page, size);
  }

  // ------------------------------------------------------------------ quality documents

  /** New document or new version of a code; the file is stored in the DMS. */
  public UUID createDocument(UUID companyId, String code, String title, String kind, Integer reviewMonths,
      String filename, String contentType, byte[] content) {
    access.require("quality:document:create");
    QualitySupport.requireText(title, 5, "QUA_TITLE_REQUIRED");
    if (content == null || content.length == 0) {
      throw new BusinessException("QUA_DOCUMENT_FILE_REQUIRED");
    }
    Integer version = jdbc.queryForObject("SELECT coalesce(max(version), 0) + 1 FROM quality.quality_document WHERE "
        + "company_id = ? AND code = ?", Integer.class, companyId, code);
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO quality.quality_document (id, company_id, code, version, title, kind, review_months, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, code, version, title, kind,
        reviewMonths == null ? 24 : reviewMonths, support.me(), Timestamp.from(Instant.now()));
    documents.attach(companyId, "QualityDocument", id.toString(), kind, title + " v" + version, filename, contentType,
        content);
    audit.record("quality", "QualityDocument", code + " v" + version, "CREATE", null, Map.of("title", title), null,
        companyId);
    return id;
  }

  /** Approval by another user than the author; the previous approved version becomes obsolete. */
  public Map<String, Object> approveDocument(UUID documentId) {
    access.require("quality:document:validate");
    Map<String, Object> d = support.rowForUpdate("quality_document", documentId);
    if (!"DRAFT".equals(d.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", d.get("code"), d.get("status"));
    }
    sod.assertDistinct("QUA_DOCUMENT_APPROVAL", (String) d.get("created_by"), support.me());
    jdbc.update("UPDATE quality.quality_document SET status = 'OBSOLETE' WHERE company_id = ? AND code = ? AND status "
        + "= 'APPROVED'", d.get("company_id"), d.get("code"));
    LocalDate review = LocalDate.now().plusMonths(((Number) d.get("review_months")).longValue());
    jdbc.update("UPDATE quality.quality_document SET status = 'APPROVED', approved_by = ?, approved_at = ?, "
        + "review_due = ? WHERE id = ?", support.me(), Timestamp.from(Instant.now()), review, documentId);
    audit.record("quality", "QualityDocument", d.get("code") + " v" + d.get("version"), "APPROVE", Map.of("status",
        "DRAFT"), Map.of("status", "APPROVED", "reviewDue", review.toString()), null, (UUID) d.get("company_id"));
    return support.row("quality_document", documentId);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> documents(UUID companyId) {
    access.require("quality:document:read");
    return jdbc.queryForList("SELECT d.*, (d.status = 'APPROVED' AND d.review_due < current_date) AS review_overdue "
        + "FROM quality.quality_document d WHERE company_id = ? ORDER BY code, version DESC", companyId).stream()
        .map(d -> {
          Map<String, Object> m = new LinkedHashMap<>(d);
          m.put("files", documents.list("QualityDocument", d.get("id").toString()));
          return m;
        }).toList();
  }

  // ------------------------------------------------------------------ indicators

  /** Quality indicators over a period (QUA KPI): conformity rate, NC, CAPA, audits, HACCP. */
  @Transactional(readOnly = true)
  public Map<String, Object> kpis(UUID companyId, LocalDate from, LocalDate to) {
    access.require("quality:inspection:read");
    LocalDate f = from == null ? LocalDate.now().minusDays(30) : from;
    LocalDate t = (to == null ? LocalDate.now() : to).plusDays(1);
    Map<String, Object> k = new LinkedHashMap<>();
    k.put("from", f);
    k.put("to", t.minusDays(1));
    k.putAll(jdbc.queryForMap("SELECT count(*) FILTER (WHERE status IN ('ACCEPTED', 'REJECTED', 'DEROGATION')) AS "
        + "inspections_decided, count(*) FILTER (WHERE status = 'ACCEPTED') AS inspections_accepted, count(*) FILTER "
        + "(WHERE status = 'REJECTED') AS inspections_rejected, count(*) FILTER (WHERE status = 'DEROGATION') AS "
        + "derogations, count(*) FILTER (WHERE status IN ('OPEN', 'SAMPLED', 'MEASURED')) AS inspections_open FROM "
        + "quality.inspection WHERE company_id = ? AND created_at >= ? AND created_at < ?", companyId, f, t));
    long decided = ((Number) k.get("inspections_decided")).longValue();
    k.put("conformity_rate", decided == 0 ? null : BigDecimal.valueOf(((Number) k.get("inspections_accepted"))
        .longValue() * 100).divide(BigDecimal.valueOf(decided), 1, java.math.RoundingMode.HALF_UP));
    k.putAll(jdbc.queryForMap("SELECT count(*) AS nc_declared, count(*) FILTER (WHERE severity = 'CRITICAL') AS "
        + "nc_critical, coalesce(sum(scrap_value), 0) AS nc_scrap_value FROM quality.nonconformity WHERE company_id "
        + "= ? "
        + "AND declared_at >= ? AND declared_at < ?", companyId, f, t));
    k.put("nc_open", jdbc.queryForObject("SELECT count(*) FROM quality.nonconformity WHERE company_id = ? AND status "
        + "<> 'CLOSED'", Long.class, companyId));
    k.put("capa_open", jdbc.queryForObject("SELECT count(*) FROM quality.capa WHERE company_id = ? AND status NOT IN "
        + "('CLOSED')", Long.class, companyId));
    k.put("capa_actions_late", jdbc.queryForObject("SELECT count(*) FROM quality.capa_action a JOIN quality.capa c ON "
        + "c.id = a.capa_id WHERE c.company_id = ? AND a.done_at IS NULL AND a.due_date < current_date", Long.class,
        companyId));
    k.put("capa_effectiveness_due", jdbc.queryForObject("SELECT count(*) FROM quality.capa WHERE company_id = ? AND "
        + "status = 'IMPLEMENTED' AND effectiveness_due <= current_date", Long.class, companyId));
    k.put("audit_findings_open", jdbc.queryForObject("SELECT count(*) FROM quality.audit_finding f JOIN quality.audit "
        + "a ON a.id = f.audit_id WHERE a.company_id = ? AND a.status <> 'CLOSED' AND f.severity <> 'OBSERVATION'",
        Long.class, companyId));
    k.putAll(jdbc.queryForMap("SELECT count(*) AS haccp_records, count(*) FILTER (WHERE NOT within_limits) AS "
        + "haccp_deviations, count(*) FILTER (WHERE verified_by IS NULL) AS haccp_unverified FROM "
        + "quality.haccp_record r "
        + "JOIN quality.haccp_ccp c ON c.id = r.ccp_id WHERE c.company_id = ? AND r.recorded_at >= ? AND r.recorded_at "
        + "< ?", companyId, f, t));
    k.put("haccp_late", late(companyId).size());
    return k;
  }
}
