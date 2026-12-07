package dz.dnd.erp.bi.internal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * KPI parameters per company: created once from the providers' definitions (never overwritten), changed only through
 * a change request validated by another user (SoD BI_KPI_CHANGE).
 */
@Service
@Transactional
public class KpiAdminService {

  /** Parameters of a KPI that can be changed. */
  public record Settings(BigDecimal warnThreshold, BigDecimal alertThreshold, BigDecimal target, Boolean active,
      Boolean confidential, String ownerRole) {
  }

  private final JdbcTemplate jdbc;
  private final KpiRegistry registry;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final AuditTrail audit;
  private final CurrentUserProvider users;
  private final ObjectMapper json;

  KpiAdminService(JdbcTemplate jdbc, KpiRegistry registry, AccessControl access, SegregationOfDuties sod,
      AuditTrail audit, CurrentUserProvider users, ObjectMapper json) {
    this.jdbc = jdbc;
    this.registry = registry;
    this.access = access;
    this.sod = sod;
    this.audit = audit;
    this.users = users;
    this.json = json;
  }

  String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  /** Creates the missing KPI parameters of a company from the providers' default definitions. */
  public void sync(UUID companyId) {
    for (KpiProvider.Definition d : registry.definitions()) {
      jdbc.update("INSERT INTO bi.kpi (company_id, code, domain, unit, higher_is_better, warn_threshold, "
          + "alert_threshold, confidential, label_fr, label_en, label_ar, dimensions, updated_by, updated_at) VALUES "
          + "(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'system', now()) ON CONFLICT (company_id, code) DO UPDATE SET "
          + "dimensions = EXCLUDED.dimensions", companyId, d.code(), d.domain(), d.unit().name(), d.higherIsBetter(),
          d.warn(), d.alert(), d.confidential(), d.labelFr(), d.labelEn(), d.labelAr(), String.join(",",
          d.dimensions()));
    }
  }

  @Transactional
  public List<Map<String, Object>> kpis(UUID companyId) {
    access.require("bi:kpi:read");
    sync(companyId);
    return jdbc.queryForList("SELECT * FROM bi.kpi WHERE company_id = ? ORDER BY domain, code", companyId);
  }

  Map<String, Object> kpi(UUID companyId, String code) {
    registry.entry(code);
    sync(companyId);
    return jdbc.queryForMap("SELECT * FROM bi.kpi WHERE company_id = ? AND code = ?", companyId, code);
  }

  private static Map<String, Object> settings(Map<String, Object> k) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("warnThreshold", k.get("warn_threshold"));
    m.put("alertThreshold", k.get("alert_threshold"));
    m.put("target", k.get("target"));
    m.put("active", k.get("active"));
    m.put("confidential", k.get("confidential"));
    m.put("ownerRole", k.get("owner_role"));
    return m;
  }

  /** Change request of a KPI's parameters; applied only once validated by another user. */
  public Map<String, Object> requestChange(UUID companyId, String code, Settings s, String reason) {
    access.require("bi:kpi:update");
    if (reason == null || reason.isBlank()) {
      throw new BusinessException("BI_CHANGE_REASON_REQUIRED");
    }
    Map<String, Object> k = kpi(companyId, code);
    Map<String, Object> before = settings(k);
    Map<String, Object> after = new LinkedHashMap<>(before);
    after.put("warnThreshold", s.warnThreshold());
    after.put("alertThreshold", s.alertThreshold());
    after.put("target", s.target());
    after.put("active", s.active() == null ? k.get("active") : s.active());
    after.put("confidential", s.confidential() == null ? k.get("confidential") : s.confidential());
    after.put("ownerRole", s.ownerRole());
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO bi.kpi_change (id, company_id, kpi_code, before_value, after_value, reason, requested_by, "
        + "requested_at) VALUES (?, ?, ?, ?, ?, ?, ?, now())", id, companyId, code, write(before), write(after), reason,
        me());
    audit.record("bi", "KpiChange", id.toString(), "REQUEST", before, after, reason, companyId);
    return change(id);
  }

  /** Approval (applies the new parameters) or rejection, never by the requester. */
  public Map<String, Object> decide(UUID changeId, boolean approve, String comment) {
    access.require("bi:kpi:validate");
    Map<String, Object> c = jdbc.queryForList("SELECT * FROM bi.kpi_change WHERE id = ? FOR UPDATE", changeId).stream()
        .findFirst().orElseThrow(() -> new BusinessException(org.springframework.http.HttpStatus.NOT_FOUND,
            "NOT_FOUND"));
    if (!"PENDING".equals(c.get("status"))) {
      throw new BusinessException("BI_CHANGE_NOT_PENDING");
    }
    sod.assertDistinct("BI_KPI_CHANGE", (String) c.get("requested_by"), me());
    UUID company = (UUID) c.get("company_id");
    jdbc.update("UPDATE bi.kpi_change SET status = ?, decided_by = ?, decided_at = now(), decision_comment = ? WHERE "
        + "id = ?", approve ? "APPROVED" : "REJECTED", me(), comment, changeId);
    if (approve) {
      Map<String, Object> a = read((String) c.get("after_value"));
      jdbc.update("UPDATE bi.kpi SET warn_threshold = ?, alert_threshold = ?, target = ?, active = ?, confidential "
          + "= ?, "
          + "owner_role = ?, updated_by = ?, updated_at = now(), version = version + 1 WHERE company_id = ? AND "
          + "code = ?",
          decimal(a.get("warnThreshold")), decimal(a.get("alertThreshold")), decimal(a.get("target")),
          Boolean.TRUE.equals(a.get("active")), Boolean.TRUE.equals(a.get("confidential")), a.get("ownerRole"), me(),
          company, c.get("kpi_code"));
    }
    audit.record("bi", "KpiChange", changeId.toString(), approve ? "APPROVE" : "REJECT", read(String.valueOf(
        c.get("before_value"))), read(String.valueOf(c.get("after_value"))), comment, company);
    return change(changeId);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> changes(UUID companyId, String status, int page, int size) {
    access.require("bi:kpi:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    String where = " FROM bi.kpi_change WHERE company_id = ? AND (CAST(? AS VARCHAR) IS NULL OR status = ?)";
    long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, companyId, status, status);
    return new PageResponse<>(jdbc.queryForList("SELECT *" + where + " ORDER BY requested_at DESC LIMIT ? OFFSET ?",
        companyId, status, status, s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }

  Map<String, Object> change(UUID id) {
    return jdbc.queryForMap("SELECT * FROM bi.kpi_change WHERE id = ?", id);
  }

  private static BigDecimal decimal(Object o) {
    return o == null ? null : new BigDecimal(o.toString());
  }

  private String write(Object o) {
    try {
      return json.writeValueAsString(o);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> read(String s) {
    try {
      return json.readValue(s, Map.class);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  static Timestamp ts(Instant i) {
    return Timestamp.from(i);
  }
}
