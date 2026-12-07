package dz.dnd.erp.bi.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Monthly history of the KPIs: snapshots computed every night (current month, and the previous month during the
 * first days), on demand, frozen by management control (then immutable), each with its SHA-256 fingerprint; threshold
 * crossings raise alerts notified to the owner role and closed when the value is back to normal.
 */
@Service
@Transactional
public class SnapshotService {

  private static final Logger LOG = LoggerFactory.getLogger(SnapshotService.class);

  private final JdbcTemplate jdbc;
  private final KpiRegistry registry;
  private final KpiAdminService admin;
  private final AccessControl access;
  private final AuditTrail audit;
  private final ControlRules controls;
  private final Notifications notifications;
  private final TransactionTemplate separate;

  SnapshotService(JdbcTemplate jdbc, KpiRegistry registry, KpiAdminService admin, AccessControl access,
      AuditTrail audit, ControlRules controls, Notifications notifications, PlatformTransactionManager tm) {
    this.separate = new TransactionTemplate(tm);
    this.separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.jdbc = jdbc;
    this.registry = registry;
    this.admin = admin;
    this.access = access;
    this.audit = audit;
    this.controls = controls;
    this.notifications = notifications;
  }

  static LocalDate month(LocalDate d) {
    return (d == null ? LocalDate.now() : d).withDayOfMonth(1);
  }

  static LocalDate monthEnd(LocalDate month) {
    LocalDate end = month.plusMonths(1).minusDays(1);
    return end.isAfter(LocalDate.now()) && !month.isAfter(LocalDate.now()) ? LocalDate.now() : end;
  }

  /** Level of a value against the thresholds of the KPI (direction-aware). */
  static String level(BigDecimal value, boolean higherIsBetter, BigDecimal warn, BigDecimal alert) {
    if (value == null) {
      return "NONE";
    }
    if (alert != null && (higherIsBetter ? value.compareTo(alert) < 0 : value.compareTo(alert) > 0)) {
      return "ALERT";
    }
    if (warn != null && (higherIsBetter ? value.compareTo(warn) < 0 : value.compareTo(warn) > 0)) {
      return "WARN";
    }
    return "OK";
  }

  static String sha256(String s) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Live value of a KPI over any period (not historised). */
  @Transactional(readOnly = true)
  public BigDecimal live(String code, KpiProvider.Query q) {
    BigDecimal v = registry.entry(code).provider().value(code, q);
    return v == null ? null : v.setScale(4, RoundingMode.HALF_UP);
  }

  /** Computes (or recomputes, while not frozen) the snapshot of a KPI for a month. */
  public Map<String, Object> compute(UUID companyId, String code, LocalDate monthDate, String actor) {
    LocalDate period = month(monthDate);
    Map<String, Object> k = admin.kpi(companyId, code);
    List<Map<String, Object>> existing = jdbc.queryForList("SELECT * FROM bi.snapshot WHERE company_id = ? AND "
        + "kpi_code = ? AND period = ? FOR UPDATE", companyId, code, period);
    if (!existing.isEmpty() && Boolean.TRUE.equals(existing.get(0).get("frozen"))) {
      throw new BusinessException("BI_SNAPSHOT_FROZEN", code, period);
    }
    LocalDate end = monthEnd(period);
    long start = System.nanoTime();
    BigDecimal value = live(code, new KpiProvider.Query(companyId, period, end, null, null));
    int ms = (int) ((System.nanoTime() - start) / 1_000_000);
    controls.enforceMax("BI_KPI_SLOW", companyId, BigDecimal.valueOf(ms), code, ms);
    BigDecimal warn = (BigDecimal) k.get("warn_threshold");
    BigDecimal alert = (BigDecimal) k.get("alert_threshold");
    String level = level(value, Boolean.TRUE.equals(k.get("higher_is_better")), warn, alert);
    String hash = sha256(companyId + "|" + code + "|" + period + "|" + (value == null ? "" : value.toPlainString()));
    jdbc.update("INSERT INTO bi.snapshot (id, company_id, kpi_code, period, period_end, value, level, warn_threshold, "
        + "alert_threshold, duration_ms, computed_by, computed_at, hash) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
        + "now(), "
        + "?) ON CONFLICT (company_id, kpi_code, period) DO UPDATE SET period_end = EXCLUDED.period_end, value = "
        + "EXCLUDED.value, level = EXCLUDED.level, warn_threshold = EXCLUDED.warn_threshold, alert_threshold = "
        + "EXCLUDED.alert_threshold, duration_ms = EXCLUDED.duration_ms, computed_by = EXCLUDED.computed_by, "
        + "computed_at = now(), hash = EXCLUDED.hash", UUID.randomUUID(), companyId, code, period, end, value, level,
        warn, alert, ms, actor, hash);
    if (period.equals(month(LocalDate.now())) || period.equals(month(LocalDate.now().minusMonths(1)))) {
      alerts(companyId, k, period, value, level, warn, alert);
    }
    return snapshot(companyId, code, period);
  }

  private void alerts(UUID companyId, Map<String, Object> k, LocalDate period, BigDecimal value, String level,
      BigDecimal warn, BigDecimal alert) {
    String code = (String) k.get("code");
    if ("WARN".equals(level) || "ALERT".equals(level)) {
      List<Map<String, Object>> open = jdbc.queryForList("SELECT id, level FROM bi.alert WHERE company_id = ? AND "
          + "kpi_code = ? AND status <> 'CLOSED'", companyId, code);
      if (open.isEmpty() || "ALERT".equals(level) && open.stream().noneMatch(a -> "ALERT".equals(a.get("level")))) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO bi.alert (id, company_id, kpi_code, period, level, value, threshold, raised_at) "
            + "VALUES "
            + "(?, ?, ?, ?, ?, ?, ?, now())", id, companyId, code, period, level, value, "ALERT".equals(level) ? alert
            : warn);
        audit.record("bi", "KpiAlert", id.toString(), "RAISE", null, Map.of("kpi", code, "level", level, "value",
            String.valueOf(value)), null, companyId);
        String role = k.get("owner_role") == null ? "MANAGEMENT_CONTROLLER" : (String) k.get("owner_role");
        notifications.notifyRole(role, "BI_ALERT", "KPI " + k.get("label_fr") + " : " + level,
            "Valeur " + value + " (seuil " + ("ALERT".equals(level) ? alert : warn) + ")", "/bi/kpi/" + code);
      }
    } else if ("OK".equals(level)) {
      jdbc.update("UPDATE bi.alert SET status = 'CLOSED', closed_at = now() WHERE company_id = ? AND kpi_code = ? AND "
          + "status <> 'CLOSED'", companyId, code);
    }
  }

  /** All active KPIs of a company for a month, one transaction each: a failing provider does not stop the others. */
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  public List<Map<String, Object>> computeAll(UUID companyId, LocalDate monthDate, String actor) {
    separate.executeWithoutResult(t -> admin.sync(companyId));
    List<Map<String, Object>> out = new ArrayList<>();
    for (String code : jdbc.queryForList("SELECT code FROM bi.kpi WHERE company_id = ? AND active ORDER BY code",
        String.class, companyId)) {
      if (!registry.known(code)) {
        continue;
      }
      try {
        out.add(separate.execute(t -> compute(companyId, code, monthDate, actor)));
      } catch (BusinessException e) {
        LOG.info("KPI {} of {} not computed: {}", code, companyId, e.getCode());
      } catch (RuntimeException e) {
        LOG.warn("KPI {} of {} failed", code, companyId, e);
      }
    }
    return out;
  }

  /** Computes the given KPIs of a month (cache fill of the dashboards, as the system). */
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  public List<Map<String, Object>> computeAllOf(UUID companyId, LocalDate monthDate, List<String> codes) {
    List<Map<String, Object>> out = new ArrayList<>();
    for (String code : codes) {
      try {
        out.add(separate.execute(t -> compute(companyId, code, monthDate, "system")));
      } catch (RuntimeException e) {
        LOG.warn("KPI {} of {} failed", code, companyId, e);
      }
    }
    return out;
  }

  /** On-demand computation by management control (backfill of past months included). */
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  public List<Map<String, Object>> computeNow(UUID companyId, LocalDate monthDate, String code, String actor) {
    access.require("bi:snapshot:create");
    String who = actor == null ? admin.me() : actor;
    if (code == null) {
      return computeAll(companyId, monthDate, who);
    }
    Map<String, Object> one = separate.execute(t -> compute(companyId, code, monthDate, who));
    return List.of(one);
  }

  /** Nightly: current month of every company using the BI, and the previous month during the first five days. */
  @Scheduled(cron = "${erp.bi.snapshot-cron:0 40 2 * * *}")
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  public void nightly() {
    for (UUID company : jdbc.queryForList("SELECT DISTINCT company_id FROM bi.kpi", UUID.class)) {
      if (LocalDate.now().getDayOfMonth() <= 5) {
        computeAll(company, LocalDate.now().minusMonths(1), "system");
      }
      computeAll(company, LocalDate.now(), "system");
    }
  }

  /** Freezes a month (all its snapshots): the history can no longer be recomputed. */
  public int freeze(UUID companyId, LocalDate monthDate) {
    access.require("bi:snapshot:validate");
    LocalDate period = month(monthDate);
    if (!period.isBefore(month(LocalDate.now()))) {
      throw new BusinessException("BI_MONTH_NOT_ENDED", period);
    }
    int n = jdbc.update("UPDATE bi.snapshot SET frozen = TRUE, frozen_by = ?, frozen_at = now() WHERE company_id = "
        + "? AND "
        + "period = ? AND NOT frozen", admin.me(), companyId, period);
    audit.record("bi", "KpiHistory", period.toString(), "FREEZE", null, Map.of("snapshots", n), null, companyId);
    return n;
  }

  Map<String, Object> snapshot(UUID companyId, String code, LocalDate period) {
    return jdbc.queryForMap("SELECT * FROM bi.snapshot WHERE company_id = ? AND kpi_code = ? AND period = ?",
        companyId, code, period);
  }

  /** Monthly history of a KPI, oldest first. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> history(UUID companyId, String code, LocalDate from, LocalDate to) {
    return jdbc.queryForList("SELECT period, value, level, frozen, computed_at, duration_ms, hash FROM bi.snapshot "
        + "WHERE company_id = ? AND kpi_code = ? AND period BETWEEN ? AND ? ORDER BY period", companyId, code, month(
        from), month(to));
  }

  /** Re-checks the fingerprints of the history: rows whose value no longer matches their hash. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> verify(UUID companyId) {
    access.require("bi:snapshot:read");
    return jdbc.queryForList("SELECT company_id, kpi_code, period, value, hash FROM bi.snapshot WHERE company_id = ?",
        companyId).stream().filter(s -> !sha256(s.get("company_id") + "|" + s.get("kpi_code") + "|" + s.get("period")
        + "|" + (s.get("value") == null ? "" : ((BigDecimal) s.get("value")).toPlainString())).equals(s.get("hash")))
        .toList();
  }

  // ---------------------------------------------------------------- alerts

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> alertsOf(UUID companyId, String status, int page, int size) {
    access.require("bi:alert:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    String where = " FROM bi.alert a JOIN bi.kpi k ON k.company_id = a.company_id AND k.code = a.kpi_code WHERE "
        + "a.company_id = ? AND (CAST(? AS VARCHAR) IS NULL OR a.status = ?)";
    long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, companyId, status, status);
    return new PageResponse<>(jdbc.queryForList("SELECT a.*, k.label_fr, k.label_en, k.label_ar, k.unit" + where
        + " ORDER BY a.raised_at DESC LIMIT ? OFFSET ?", companyId, status, status, s, (long) p * s), p, s, total,
        (int) ((total + s - 1) / s));
  }

  /** Acknowledgement with the analysis / action taken (comment mandatory, rule BI_ALERT_COMMENT_REQUIRED). */
  public Map<String, Object> acknowledge(UUID alertId, String comment) {
    access.require("bi:alert:update");
    Map<String, Object> a = jdbc.queryForList("SELECT * FROM bi.alert WHERE id = ? FOR UPDATE", alertId).stream()
        .findFirst().orElseThrow(() -> new BusinessException(org.springframework.http.HttpStatus.NOT_FOUND,
            "NOT_FOUND"));
    if (!"OPEN".equals(a.get("status"))) {
      throw new BusinessException("BI_ALERT_NOT_OPEN");
    }
    UUID company = (UUID) a.get("company_id");
    controls.enforce("BI_ALERT_COMMENT_REQUIRED", company, comment == null || comment.trim().length() < 10);
    jdbc.update("UPDATE bi.alert SET status = 'ACKNOWLEDGED', acknowledged_by = ?, acknowledged_at = now(), comment "
        + "= ? "
        + "WHERE id = ?", admin.me(), comment, alertId);
    audit.record("bi", "KpiAlert", alertId.toString(), "ACKNOWLEDGE", Map.of("status", "OPEN"), Map.of("status",
        "ACKNOWLEDGED"), comment, company);
    return jdbc.queryForMap("SELECT * FROM bi.alert WHERE id = ?", alertId);
  }
}
