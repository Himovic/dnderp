package dz.dnd.erp.bi.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dashboards (cards from the monthly snapshots with their trend), drill-down (filters, breakdown by dimension,
 * source documents), controlled exports and the read-only feed for BI tools. Each dashboard carries its own read
 * permission; confidential KPIs need {@code bi:confidential:admin}.
 */
@Service
@Transactional
public class DashboardService {

  private static final int HISTORY_MONTHS = 12;
  private static final int EXPORT_PAGE = 1000;

  private final JdbcTemplate jdbc;
  private final KpiRegistry registry;
  private final KpiAdminService admin;
  private final SnapshotService snapshots;
  private final AccessControl access;
  private final AuditTrail audit;
  private final ControlRules controls;

  DashboardService(JdbcTemplate jdbc, KpiRegistry registry, KpiAdminService admin, SnapshotService snapshots,
      AccessControl access, AuditTrail audit, ControlRules controls) {
    this.jdbc = jdbc;
    this.registry = registry;
    this.admin = admin;
    this.snapshots = snapshots;
    this.access = access;
    this.audit = audit;
    this.controls = controls;
  }

  /** Dashboards the user may read. */
  public List<Map<String, Object>> dashboards() {
    return jdbc.queryForList("SELECT id, code, label_fr, label_en, label_ar, icon, permission, position FROM "
        + "bi.dashboard ORDER BY position, code").stream().filter(d -> access.has((String) d.get("permission")))
        .toList();
  }

  private Map<String, Object> dashboardRow(String code) {
    Map<String, Object> d = jdbc.queryForList("SELECT * FROM bi.dashboard WHERE code = ?", code).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
    access.require((String) d.get("permission"));
    return d;
  }

  /** May the user read this KPI: through a dashboard holding it, or the KPI administration right. */
  void requireKpi(Map<String, Object> kpi) {
    if (!access.has("bi:kpi:read")) {
      List<String> perms = jdbc.queryForList("SELECT d.permission FROM bi.dashboard d JOIN bi.dashboard_kpi k ON "
          + "k.dashboard_id = d.id WHERE k.kpi_code = ?", String.class, kpi.get("code"));
      if (perms.stream().noneMatch(access::has)) {
        throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED");
      }
    }
    if (Boolean.TRUE.equals(kpi.get("confidential"))) {
      access.require("bi:confidential:admin");
    }
  }

  private Map<String, Object> snapshotOrCompute(UUID companyId, String code, LocalDate period) {
    List<Map<String, Object>> s = jdbc.queryForList("SELECT * FROM bi.snapshot WHERE company_id = ? AND kpi_code = ? "
        + "AND period = ?", companyId, code, period);
    if (!s.isEmpty()) {
      return s.get(0);
    }
    List<Map<String, Object>> done = snapshots.computeAllOf(companyId, period, List.of(code));
    return done.isEmpty() ? null : done.get(0);
  }

  /** Cards of a dashboard for a month: value, level, target, trend (12 months), open alert. */
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public Map<String, Object> dashboard(UUID companyId, String code, LocalDate monthDate) {
    Map<String, Object> d = dashboardRow(code);
    LocalDate period = SnapshotService.month(monthDate);
    admin.sync(companyId);
    List<Map<String, Object>> cards = new ArrayList<>();
    for (Map<String, Object> dk : jdbc.queryForList("SELECT kpi_code, default_dimension FROM bi.dashboard_kpi WHERE "
        + "dashboard_id = ? ORDER BY seq", d.get("id"))) {
      String kpiCode = (String) dk.get("kpi_code");
      if (!registry.known(kpiCode)) {
        continue;
      }
      Map<String, Object> k = jdbc.queryForMap("SELECT * FROM bi.kpi WHERE company_id = ? AND code = ?", companyId,
          kpiCode);
      if (!Boolean.TRUE.equals(k.get("active"))) {
        continue;
      }
      Map<String, Object> card = new LinkedHashMap<>(k);
      card.put("default_dimension", dk.get("default_dimension"));
      boolean hidden = Boolean.TRUE.equals(k.get("confidential")) && !access.has("bi:confidential:admin");
      card.put("masked", hidden);
      if (!hidden) {
        Map<String, Object> s = snapshotOrCompute(companyId, kpiCode, period);
        card.put("value", s == null ? null : s.get("value"));
        card.put("level", s == null ? "NONE" : s.get("level"));
        card.put("computed_at", s == null ? null : s.get("computed_at"));
        card.put("frozen", s != null && Boolean.TRUE.equals(s.get("frozen")));
        card.put("trend", snapshots.history(companyId, kpiCode, period.minusMonths(HISTORY_MONTHS - 1L), period));
        card.put("alert", jdbc.queryForList("SELECT id, level, status FROM bi.alert WHERE company_id = ? AND "
            + "kpi_code = "
            + "? AND status <> 'CLOSED' ORDER BY raised_at DESC LIMIT 1", companyId, kpiCode).stream().findFirst()
            .orElse(null));
      }
      cards.add(card);
    }
    Map<String, Object> out = new LinkedHashMap<>(d);
    out.put("period", period);
    out.put("cards", cards);
    return out;
  }

  /** Card of a dashboard: KPI and the dimension proposed for its drill-down. */
  public record Card(String kpiCode, String defaultDimension) {
  }

  /** Cards of a dashboard (configuration screen). */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> cards(String code) {
    access.require("bi:dashboard:read");
    Map<String, Object> d = jdbc.queryForList("SELECT * FROM bi.dashboard WHERE code = ?", code).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
    return jdbc.queryForList("SELECT kpi_code, seq, default_dimension FROM bi.dashboard_kpi WHERE dashboard_id = ? "
        + "ORDER BY seq", d.get("id"));
  }

  /**
   * Replaces the cards of a dashboard (order, KPIs, default dimension), justified and audited: every KPI must be
   * published by a module and the dimension must be one of the KPI's dimensions.
   */
  public List<Map<String, Object>> configure(String code, List<Card> cards, String reason) {
    access.require("bi:dashboard:update");
    if (reason == null || reason.isBlank()) {
      throw new BusinessException("BI_CHANGE_REASON_REQUIRED");
    }
    Map<String, Object> d = jdbc.queryForList("SELECT * FROM bi.dashboard WHERE code = ? FOR UPDATE", code).stream()
        .findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
    if (cards == null || cards.isEmpty()) {
      throw new BusinessException("BI_DASHBOARD_EMPTY", code);
    }
    java.util.Set<String> seen = new java.util.HashSet<>();
    for (Card c : cards) {
      KpiProvider.Definition def = registry.entry(c.kpiCode()).definition();
      if (!seen.add(c.kpiCode())) {
        throw new BusinessException("BI_DASHBOARD_DUPLICATE", c.kpiCode());
      }
      if (c.defaultDimension() != null && !def.dimensions().contains(c.defaultDimension())) {
        throw new BusinessException("BI_DIMENSION_UNKNOWN", c.defaultDimension());
      }
    }
    List<Map<String, Object>> before = jdbc.queryForList("SELECT kpi_code, seq, default_dimension FROM "
        + "bi.dashboard_kpi WHERE dashboard_id = ? ORDER BY seq", d.get("id"));
    jdbc.update("DELETE FROM bi.dashboard_kpi WHERE dashboard_id = ?", d.get("id"));
    int seq = 1;
    for (Card c : cards) {
      jdbc.update("INSERT INTO bi.dashboard_kpi (dashboard_id, kpi_code, seq, default_dimension) VALUES (?, ?, ?, ?)",
          d.get("id"), c.kpiCode(), seq++, c.defaultDimension());
    }
    audit.record("bi", "Dashboard", code, "CONFIGURE", Map.of("cards", before.toString()),
        Map.of("cards", cards.toString()), reason, null);
    return cards(code);
  }

  private static KpiProvider.Query query(UUID companyId, LocalDate from, LocalDate to, String dim, String value) {
    LocalDate f = from == null ? LocalDate.now().withDayOfMonth(1) : from;
    LocalDate t = to == null ? LocalDate.now() : to;
    return new KpiProvider.Query(companyId, f, t, dim, value);
  }

  /** Drill-down: value over the filtered period, breakdown by a dimension, monthly history. */
  public Map<String, Object> drill(UUID companyId, String code, LocalDate from, LocalDate to, String dimension,
      String filterDimension, String filterValue) {
    Map<String, Object> k = admin.kpi(companyId, code);
    requireKpi(k);
    KpiProvider.Query q = query(companyId, from, to, filterDimension, filterValue);
    KpiRegistry.Entry e = registry.entry(code);
    Map<String, Object> out = new LinkedHashMap<>(k);
    out.put("from", q.from());
    out.put("to", q.to());
    out.put("value", snapshots.live(code, q));
    String dim = dimension == null || dimension.isBlank() ? null : dimension;
    if (dim != null && !e.definition().dimensions().contains(dim)) {
      throw new BusinessException("BI_DIMENSION_UNKNOWN", dim);
    }
    out.put("dimension", dim);
    out.put("breakdown", dim == null ? List.of() : e.provider().breakdown(code, dim, q));
    out.put("history", snapshots.history(companyId, code, q.from().minusMonths(HISTORY_MONTHS - 1L), q.to()));
    return out;
  }

  /** Source documents of the filtered value (last drill-down level). */
  public PageResponse<Map<String, Object>> details(UUID companyId, String code, LocalDate from, LocalDate to,
      String filterDimension, String filterValue, int page, int size) {
    Map<String, Object> k = admin.kpi(companyId, code);
    requireKpi(k);
    int s = Math.min(Math.max(size, 1), 500);
    return registry.entry(code).provider().details(code, query(companyId, from, to, filterDimension, filterValue),
        Math.max(page, 0), s);
  }

  /** Request of a controlled export. */
  public record ExportRequest(String content, LocalDate from, LocalDate to, String dimension, String filterDimension,
      String filterValue, String purpose) {
  }

  /**
   * Controlled export (CSV): export right, confidential KPIs reserved and motivated, watermark (user, date,
   * fingerprint), every export logged and audited.
   */
  @Transactional
  public String export(UUID companyId, String code, ExportRequest r) {
    access.require("bi:export:create");
    Map<String, Object> k = admin.kpi(companyId, code);
    requireKpi(k);
    boolean confidential = Boolean.TRUE.equals(k.get("confidential"));
    controls.enforce("BI_EXPORT_PURPOSE_REQUIRED", companyId, confidential && (r.purpose() == null
        || r.purpose().trim().length() < 10), code);
    KpiProvider.Query q = query(companyId, r.from(), r.to(), r.filterDimension(), r.filterValue());
    String content = r.content() == null ? "DETAILS" : r.content();
    List<Map<String, Object>> rows = new ArrayList<>();
    switch (content) {
      case "BREAKDOWN" -> {
        if (r.dimension() == null) {
          throw new BusinessException("BI_DIMENSION_UNKNOWN", "");
        }
        for (KpiProvider.Point p : registry.entry(code).provider().breakdown(code, r.dimension(), q)) {
          Map<String, Object> m = new LinkedHashMap<>();
          m.put(r.dimension(), p.label());
          m.put("key", p.key());
          m.put("value", p.value());
          rows.add(m);
        }
      }
      case "HISTORY" -> rows.addAll(snapshots.history(companyId, code, q.from(), q.to()));
      case "DETAILS" -> {
        int page = 0;
        PageResponse<Map<String, Object>> p;
        do {
          p = registry.entry(code).provider().details(code, q, page++, EXPORT_PAGE);
          rows.addAll(p.content());
        } while (page < p.totalPages());
      }
      default -> throw new BusinessException("BI_EXPORT_CONTENT_UNKNOWN", content);
    }
    StringBuilder body = new StringBuilder();
    Set<String> columns = new LinkedHashSet<>();
    rows.forEach(m -> m.keySet().stream().filter(c -> !"link".equals(c)).forEach(columns::add));
    body.append(String.join(";", columns)).append('\n');
    for (Map<String, Object> m : rows) {
      List<String> cells = new ArrayList<>();
      for (String c : columns) {
        Object v = m.get(c);
        String cell = v == null ? "" : v instanceof BigDecimal b ? b.toPlainString() : v.toString();
        cells.add(cell.contains(";") || cell.contains("\"") || cell.contains("\n")
            ? '"' + cell.replace("\"", "\"\"") + '"' : cell);
      }
      body.append(String.join(";", cells)).append('\n');
    }
    String hash = SnapshotService.sha256(body.toString());
    String filters = "from=" + q.from() + ";to=" + q.to() + (q.filtered() ? ";" + q.dimension() + "="
        + q.dimensionValue() : "") + (r.dimension() == null ? "" : ";by=" + r.dimension());
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO bi.export_log (id, company_id, kpi_code, content, filters, purpose, confidential, "
        + "row_count, "
        + "sha256, exported_by, exported_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
        + "now())", id, companyId, code, content,
        filters, r.purpose(), confidential, rows.size(), hash, admin.me());
    audit.record("bi", "KpiExport", id.toString(), "EXPORT", null, Map.of("kpi", code, "rows", rows.size(), "sha256",
        hash), r.purpose(), companyId);
    String watermark = "# D&D ERP — " + k.get("label_fr") + " — " + filters + " — exporté par " + admin.me() + " le "
        + OffsetDateTime.now().withNano(0) + (confidential ? " — CONFIDENTIEL" : "") + " — empreinte " + hash + "\n";
    return watermark + body;
  }

  public PageResponse<Map<String, Object>> exports(UUID companyId, int page, int size) {
    access.require("bi:export:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM bi.export_log WHERE company_id = ?", Long.class, companyId);
    return new PageResponse<>(jdbc.queryForList("SELECT * FROM bi.export_log WHERE company_id = ? ORDER BY exported_at "
        + "DESC LIMIT ? OFFSET ?", companyId, s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }

  // ---------------------------------------------------------------- feed for BI tools (Power BI…)

  /** Dimension KPI (non-confidential unless the confidential right is held). */
  public List<Map<String, Object>> feedKpis(UUID companyId) {
    access.require("bi:feed:read");
    admin.sync(companyId);
    boolean conf = access.has("bi:confidential:admin");
    return jdbc.queryForList("SELECT * FROM bi.dim_kpi WHERE company_id = ? AND (NOT confidential OR ?) ORDER BY "
        + "kpi_code", companyId, conf);
  }

  /** Facts: monthly snapshots, paginated, optionally since a period (incremental refresh). */
  public PageResponse<Map<String, Object>> feedSnapshots(UUID companyId, LocalDate since, int page, int size) {
    access.require("bi:feed:read");
    boolean conf = access.has("bi:confidential:admin");
    int s = Math.min(Math.max(size, 1), 5000);
    int p = Math.max(page, 0);
    LocalDate f = since == null ? LocalDate.of(1900, 1, 1) : since;
    String where = " FROM bi.fact_kpi_snapshot f JOIN bi.kpi k ON k.company_id = f.company_id AND k.code = f.kpi_code "
        + "WHERE f.company_id = ? AND f.period >= ? AND (NOT k.confidential OR ?)";
    long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, companyId, f, conf);
    return new PageResponse<>(jdbc.queryForList("SELECT f.*" + where + " ORDER BY f.period, f.kpi_code LIMIT ? "
        + "OFFSET ?",
        companyId, f, conf, s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }
}
