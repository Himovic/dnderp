package dz.dnd.erp.ai.internal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dz.dnd.erp.bi.BiKpis;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Assistant: the AI service proposes (KPI forecast, anomalies of a KPI history, fields of a supplier invoice), the
 * proposal is stored and an authorised user accepts or rejects it. Accepting a forecast creates a KPI target change
 * request (applied only once validated by another user); accepting an anomaly records the user's analysis; accepting an
 * extraction returns the fields to pre-fill the invoice entry. Nothing is written in a business document by the AI.
 */
@Service
public class AssistantService {

  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
  };

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final AuditTrail audit;
  private final CurrentUserProvider users;
  private final Parameters parameters;
  private final BiKpis kpis;
  private final AiClient ai;
  private final ObjectMapper json;

  AssistantService(JdbcTemplate jdbc, AccessControl access, AuditTrail audit, CurrentUserProvider users,
      Parameters parameters, BiKpis kpis, AiClient ai, ObjectMapper json) {
    this.jdbc = jdbc;
    this.access = access;
    this.audit = audit;
    this.users = users;
    this.parameters = parameters;
    this.kpis = kpis;
    this.ai = ai;
    this.json = json;
  }

  private String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  private String write(Object o) {
    try {
      return json.writeValueAsString(o);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  private Map<String, Object> read(String s) {
    try {
      return s == null ? Map.of() : json.readValue(s, MAP);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Availability of the AI service (the screens disable the assistant when it is down). */
  public Map<String, Object> status() {
    access.require("ai:suggestion:read");
    return Map.of("available", ai.available());
  }

  private UUID store(UUID companyId, String kind, String subject, Object input, Map<String, Object> result) {
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO ai.suggestion (id, company_id, kind, subject, input_summary, result, status, created_by, "
        + "created_at) VALUES (?, ?, ?, ?, ?, ?, 'PROPOSED', ?, ?)", id, companyId, kind, subject, write(input),
        write(result), me(), Timestamp.from(Instant.now()));
    audit.record("ai", "Suggestion", id.toString(), "PROPOSE", null, Map.of("kind", kind, "subject", subject), null,
        companyId);
    return id;
  }

  private List<BiKpis.HistoryPoint> history(UUID companyId, String code) {
    List<BiKpis.HistoryPoint> h = kpis.history(companyId, code, parameters.integer("ai.history-months", companyId, 36));
    if (h.size() < 3) {
      throw new BusinessException("AI_HISTORY_TOO_SHORT", code, h.size());
    }
    return h;
  }

  /** Forecast of the next months of a KPI from its monthly history. */
  @Transactional
  public Map<String, Object> forecastKpi(UUID companyId, String code, int horizon) {
    access.require("ai:suggestion:create");
    if (horizon < 1 || horizon > 24) {
      throw new BusinessException("AI_HORIZON_INVALID", horizon);
    }
    List<BiKpis.HistoryPoint> h = history(companyId, code);
    int season = parameters.integer("ai.forecast-season", companyId, 12);
    Map<String, Object> f = ai.forecast(h.stream().map(p -> p.value().doubleValue()).toList(), horizon,
        h.size() >= 2 * Math.max(season, 1) ? season : 0);
    LocalDate last = h.get(h.size() - 1).period();
    List<String> periods = new ArrayList<>();
    for (int i = 1; i <= horizon; i++) {
      periods.add(last.plusMonths(i).toString());
    }
    Map<String, Object> result = new LinkedHashMap<>(f);
    result.put("periods", periods);
    result.put("history", h.stream().map(p -> Map.of("period", p.period().toString(), "value", p.value())).toList());
    result.put("currentTarget", kpis.target(companyId, code));
    return get(store(companyId, "FORECAST", code, Map.of("points", h.size(), "horizon", horizon), result));
  }

  /** Unusual values of a KPI history (robust score against the median). */
  @Transactional
  public Map<String, Object> anomaliesKpi(UUID companyId, String code) {
    access.require("ai:suggestion:create");
    List<BiKpis.HistoryPoint> h = history(companyId, code);
    double threshold = parameters.decimal("ai.anomaly-threshold", companyId, new BigDecimal("3.5")).doubleValue();
    Map<String, Object> r = ai.anomalies(h.stream().map(p -> p.value().doubleValue()).toList(), threshold);
    List<Map<String, Object>> found = new ArrayList<>();
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> raw = (List<Map<String, Object>>) r.getOrDefault("anomalies", List.of());
    for (Map<String, Object> a : raw) {
      Map<String, Object> x = new LinkedHashMap<>(a);
      x.put("period", h.get(((Number) a.get("index")).intValue()).period().toString());
      found.add(x);
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("anomalies", found);
    result.put("history", h.stream().map(p -> Map.of("period", p.period().toString(), "value", p.value())).toList());
    result.put("threshold", threshold);
    return get(store(companyId, "ANOMALY", code, Map.of("points", h.size()), result));
  }

  /** Fields of a supplier invoice read from its PDF (pre-fill of the entry, checked by the accountant). */
  @Transactional
  public Map<String, Object> extractInvoice(UUID companyId, String filename, byte[] content) {
    access.require("ai:suggestion:create");
    if (content == null || content.length < 5 || !new String(content, 0, 5, StandardCharsets.US_ASCII)
        .equals("%PDF-")) {
      throw new BusinessException("AI_DOCUMENT_INVALID", filename);
    }
    Map<String, Object> fields = ai.extract(Base64.getEncoder().encodeToString(content));
    return get(store(companyId, "EXTRACTION", filename == null ? "document.pdf" : filename,
        Map.of("sha256", sha256(content), "bytes", content.length), fields));
  }

  private static String sha256(byte[] b) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private Map<String, Object> proposed(UUID id) {
    Map<String, Object> s = raw(id);
    if (!"PROPOSED".equals(s.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "AI_SUGGESTION_NOT_PROPOSED", s.get("status"));
    }
    return s;
  }

  /**
   * Acceptance by an authorised user; for a forecast, {@code value} overrides the proposed target (the forecast of
   * the first period by default).
   */
  @Transactional
  public Map<String, Object> accept(UUID id, String comment, BigDecimal value) {
    access.require("ai:suggestion:validate");
    Map<String, Object> s = proposed(id);
    UUID company = (UUID) s.get("company_id");
    String reference = null;
    switch ((String) s.get("kind")) {
      case "FORECAST" -> {
        @SuppressWarnings("unchecked")
        List<Number> values = (List<Number>) read((String) s.get("result")).get("values");
        BigDecimal target = value != null ? value
            : BigDecimal.valueOf(values.get(0).doubleValue()).setScale(2, RoundingMode.HALF_UP);
        Map<String, Object> change = kpis.proposeTarget(company, (String) s.get("subject"), target,
            "Prévision de l'assistant acceptée" + (comment == null || comment.isBlank() ? "" : " : " + comment));
        reference = "BI-CHANGE:" + change.get("id");
      }
      case "ANOMALY" -> {
        if (comment == null || comment.trim().length() < 10) {
          throw new BusinessException("AI_ANALYSIS_REQUIRED");
        }
      }
      default -> {
      }
    }
    jdbc.update("UPDATE ai.suggestion SET status = 'ACCEPTED', decided_by = ?, decided_at = now(), decision_comment = "
        + "?, applied_reference = ? WHERE id = ?", me(), comment, reference, id);
    audit.record("ai", "Suggestion", id.toString(), "ACCEPT", Map.of("status", "PROPOSED"), Map.of("status",
        "ACCEPTED", "reference", String.valueOf(reference)), comment, company);
    return get(id);
  }

  @Transactional
  public Map<String, Object> reject(UUID id, String comment) {
    access.require("ai:suggestion:validate");
    Map<String, Object> s = proposed(id);
    jdbc.update("UPDATE ai.suggestion SET status = 'REJECTED', decided_by = ?, decided_at = now(), decision_comment = "
        + "? WHERE id = ?", me(), comment, id);
    audit.record("ai", "Suggestion", id.toString(), "REJECT", Map.of("status", "PROPOSED"), Map.of("status",
        "REJECTED"), comment, (UUID) s.get("company_id"));
    return get(id);
  }

  private Map<String, Object> raw(UUID id) {
    return jdbc.queryForList("SELECT * FROM ai.suggestion WHERE id = ?", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID id) {
    access.require("ai:suggestion:read");
    Map<String, Object> s = new LinkedHashMap<>(raw(id));
    s.put("result", read((String) s.get("result")));
    s.put("input_summary", read((String) s.get("input_summary")));
    return s;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String kind, String status, int page, int size) {
    access.require("ai:suggestion:read");
    int s = Math.min(Math.max(size, 1), 200);
    int p = Math.max(page, 0);
    String where = " FROM ai.suggestion WHERE company_id = ? AND (CAST(? AS VARCHAR) IS NULL OR kind = ?) AND "
        + "(CAST(? AS VARCHAR) IS NULL OR status = ?)";
    long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, companyId, kind, kind, status, status);
    return new PageResponse<>(jdbc.queryForList("SELECT id, kind, subject, status, created_by, created_at, decided_by, "
        + "decided_at, decision_comment, applied_reference" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
        companyId, kind, kind, status, status, s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }
}
