package dz.dnd.erp.integration.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Supervision of the interfaces (DSI-165, EXT-0418..0420): detection of the messages blocked in processing and of the
 * interfaces silent beyond their expected frequency (incident + notification of the owner role, closed automatically
 * once traffic resumes), health board per interface and API client.
 */
@Service
public class IntegrationMonitor {

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final Parameters parameters;
  private final MessageService messages;
  private final boolean enabled;
  private final CurrentUserProvider users;

  IntegrationMonitor(JdbcTemplate jdbc, AccessControl access, Parameters parameters, MessageService messages,
      CurrentUserProvider users, @Value("${erp.integration.delivery-enabled:true}") boolean enabled) {
    this.users = users;
    this.jdbc = jdbc;
    this.access = access;
    this.parameters = parameters;
    this.messages = messages;
    this.enabled = enabled;
  }

  @Scheduled(fixedDelayString = "${erp.integration.monitor-interval-ms:60000}", initialDelay = 60_000)
  public void scheduledCheck() {
    if (enabled) {
      check();
    }
  }

  /** Detection pass; returns the number of incidents raised and resolved. */
  @Transactional
  public Map<String, Object> check() {
    long started = System.currentTimeMillis();
    int stuckMinutes = parameters.integer("integration.stuck-minutes", null, 10);
    Timestamp stuckBefore = Timestamp.from(Instant.now().minusSeconds(60L * stuckMinutes));
    int raised = 0;
    for (Map<String, Object> m : jdbc.queryForList("SELECT id, interface_code FROM integration.message WHERE status = "
        + "'PROCESSING' AND updated_at < ? FOR UPDATE SKIP LOCKED", stuckBefore)) {
      UUID id = (UUID) m.get("id");
      String error = "Bloqué en traitement depuis plus de " + stuckMinutes + " min";
      jdbc.update("UPDATE integration.message SET status = 'FAILED', last_error = ?, next_attempt_at = NULL, "
          + "updated_at = now() WHERE id = ?", error, id);
      messages.event(id, "STUCK", "FAILED", error);
      messages.raise((String) m.get("interface_code"), id, "MESSAGE_STUCK", error);
      raised++;
    }
    for (Map<String, Object> i : jdbc.queryForList("SELECT i.code, i.expected_every_minutes, GREATEST(i.validated_at, "
        + "(SELECT max(created_at) FROM integration.message m WHERE m.interface_id = i.id)) AS last_activity FROM "
        + "integration.interface_def i WHERE i.status = 'ACTIVE' AND i.expected_every_minutes IS NOT NULL")) {
      Timestamp last = (Timestamp) i.get("last_activity");
      long every = ((Number) i.get("expected_every_minutes")).longValue();
      String code = (String) i.get("code");
      if (last != null && last.toInstant().isBefore(Instant.now().minusSeconds(60 * every))) {
        long before = count("SELECT count(*) FROM integration.incident WHERE interface_code = ? AND kind = "
            + "'INTERFACE_SILENT' AND status = 'OPEN'", code);
        messages.raise(code, null, "INTERFACE_SILENT", "Aucun message depuis " + last.toInstant() + " (fréquence "
            + "attendue : " + every + " min)");
        raised += before == 0 ? 1 : 0;
      }
    }
    // traffic resumed: silent incidents of interfaces with a message received since the incident are closed
    int resolved = jdbc.update("UPDATE integration.incident c SET status = 'RESOLVED', resolved_at = now(), "
        + "resolved_by = 'system' WHERE c.kind = 'INTERFACE_SILENT' AND c.status = 'OPEN' AND EXISTS (SELECT 1 FROM "
        + "integration.message m WHERE m.interface_code = c.interface_code AND m.created_at > c.raised_at)");
    long open = count("SELECT count(*) FROM integration.incident WHERE status = 'OPEN'");
    long backlog = count("SELECT count(*) FROM integration.message WHERE status IN ('RECEIVED', 'PROCESSING', "
        + "'FAILED')");
    // history: hourly health of every interface (last pass of the hour wins) and the log of the pass
    jdbc.update("""
        INSERT INTO integration.health_snapshot (interface_code, hour, messages, errors, backlog, open_incidents,
          health, updated_at)
        SELECT i.code, date_trunc('hour', now()), t.messages, t.errors, t.backlog, t.incidents,
               CASE WHEN t.incidents > 0 THEN 'ALERT' WHEN t.errors > 0 THEN 'WARN' ELSE 'OK' END, now()
          FROM integration.interface_def i
          CROSS JOIN LATERAL (SELECT
            (SELECT count(*) FROM integration.message m WHERE m.interface_id = i.id
                AND m.created_at >= date_trunc('hour', now())) AS messages,
            (SELECT count(*) FROM integration.message m WHERE m.interface_id = i.id
                AND m.created_at >= date_trunc('hour', now()) AND m.status IN ('FAILED', 'DEAD')) AS errors,
            (SELECT count(*) FROM integration.message m WHERE m.interface_id = i.id
                AND m.status IN ('RECEIVED', 'PROCESSING', 'FAILED')) AS backlog,
            (SELECT count(*) FROM integration.incident c WHERE c.interface_code = i.code AND c.status = 'OPEN')
                AS incidents) t
         WHERE i.status = 'ACTIVE'
        ON CONFLICT (interface_code, hour) DO UPDATE SET messages = EXCLUDED.messages, errors = EXCLUDED.errors,
          backlog = EXCLUDED.backlog, open_incidents = EXCLUDED.open_incidents, health = EXCLUDED.health,
          updated_at = now()""");
    jdbc.update("INSERT INTO integration.monitor_run (id, started_at, duration_ms, raised, resolved, open_incidents, "
        + "backlog, triggered_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
        Timestamp.from(Instant.ofEpochMilli(started)), System.currentTimeMillis() - started, raised, resolved, open,
        backlog, users.current().map(u -> u.username()).orElse("system"));
    return Map.of("raised", raised, "resolved", resolved);
  }

  /** Incident history (open and resolved) with its duration, filtered and paginated. */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> incidents(String interfaceCode, String kind, String status,
      java.time.LocalDate from, java.time.LocalDate to, int page, int size) {
    access.require("integration:monitoring:read");
    String where = """
         FROM integration.incident c WHERE (CAST(? AS VARCHAR) IS NULL OR c.interface_code = ?)
          AND (CAST(? AS VARCHAR) IS NULL OR c.kind = ?) AND (CAST(? AS VARCHAR) IS NULL OR c.status = ?)
          AND (CAST(? AS DATE) IS NULL OR CAST(c.raised_at AS DATE) >= ?)
          AND (CAST(? AS DATE) IS NULL OR CAST(c.raised_at AS DATE) <= ?)""";
    return page("SELECT c.*, round(extract(epoch FROM (coalesce(c.resolved_at, now()) - c.raised_at)) / 60) AS "
        + "duration_minutes", " " + where, "ORDER BY c.raised_at DESC, c.id", new Object[] {interfaceCode,
            interfaceCode, kind, kind, status, status, from, from, to, to}, page, size);
  }

  /** Log of the supervision passes. */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> runs(int page, int size) {
    access.require("integration:monitoring:read");
    return page("SELECT *", " FROM integration.monitor_run", "ORDER BY started_at DESC, id", new Object[0], page,
        size);
  }

  /** Hourly health history of an interface. */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> health(String interfaceCode, int page, int size) {
    access.require("integration:monitoring:read");
    return page("SELECT *", " FROM integration.health_snapshot WHERE interface_code = ?", "ORDER BY hour DESC",
        new Object[] {interfaceCode}, page, size);
  }

  private PageResponse<Map<String, Object>> page(String select, String from, String order, Object[] args, int page,
      int size) {
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = count("SELECT count(*)" + from, args);
    Object[] paged = java.util.Arrays.copyOf(args, args.length + 2);
    paged[args.length] = s;
    paged[args.length + 1] = (long) p * s;
    List<Map<String, Object>> rows = jdbc.queryForList(select + from + " " + order + " LIMIT ? OFFSET ?", paged);
    return new PageResponse<>(rows, p, s, total, (int) ((total + s - 1) / s));
  }

  private long count(String sql, Object... args) {
    Long n = jdbc.queryForObject(sql, Long.class, args);
    return n == null ? 0 : n;
  }

  /** Health board: per interface (traffic, errors, backlog, latency, incidents) and per API client. */
  @Transactional(readOnly = true)
  public Map<String, Object> board() {
    access.require("integration:monitoring:read");
    Timestamp since = Timestamp.from(Instant.now().minusSeconds(86_400));
    Map<String, Object> out = new LinkedHashMap<>();
    List<Map<String, Object>> interfaces = jdbc.queryForList("SELECT i.id, i.code, i.name, i.direction, i.mode, "
        + "i.status, i.expected_every_minutes, i.owner_role, (SELECT max(created_at) FROM integration.message m WHERE "
        + "m.interface_id = i.id) AS last_message_at, (SELECT count(*) FROM integration.message m WHERE m.interface_id "
        + "= i.id AND m.created_at >= ?) AS messages_24h, (SELECT count(*) FROM integration.message m WHERE "
        + "m.interface_id = i.id AND m.created_at >= ? AND m.status IN ('FAILED', 'DEAD')) AS errors_24h, (SELECT "
        + "count(*) FROM integration.message m WHERE m.interface_id = i.id AND m.status IN ('RECEIVED', 'PROCESSING', "
        + "'FAILED')) AS backlog, (SELECT round(avg(extract(epoch FROM (m.processed_at - m.created_at)))::numeric, 2) "
        + "FROM integration.message m WHERE m.interface_id = i.id AND m.processed_at >= ?) AS latency_seconds, (SELECT "
        + "count(*) FROM integration.incident c WHERE c.interface_code = i.code AND c.status = 'OPEN') AS "
        + "open_incidents FROM integration.interface_def i ORDER BY i.code", since, since, since);
    for (Map<String, Object> i : interfaces) {
      long total = ((Number) i.get("messages_24h")).longValue();
      long errors = ((Number) i.get("errors_24h")).longValue();
      i.put("error_rate", total == 0 ? null : java.math.BigDecimal.valueOf(errors * 100.0 / total)
          .setScale(1, java.math.RoundingMode.HALF_UP));
      i.put("health", ((Number) i.get("open_incidents")).longValue() > 0 ? "ALERT" : errors > 0 ? "WARN" : "OK");
    }
    out.put("interfaces", interfaces);
    out.put("openIncidents", count("SELECT count(*) FROM integration.incident WHERE status = 'OPEN'"));
    out.put("backlog", count("SELECT count(*) FROM integration.message WHERE status IN ('RECEIVED', 'PROCESSING', "
        + "'FAILED')"));
    out.put("dead", count("SELECT count(*) FROM integration.message WHERE status = 'DEAD'"));
    out.put("apiClients", jdbc.queryForList("SELECT c.client_id, c.name, c.status, c.expires_at, c.last_used_at, "
        + "(SELECT count(*) FROM integration.api_call a WHERE a.client_id = c.client_id AND a.at >= ?) AS calls_24h, "
        + "(SELECT count(*) FROM integration.api_call a WHERE a.client_id = c.client_id AND a.at >= ? AND a.status >= "
        + "400) AS errors_24h, (SELECT round(avg(a.duration_ms), 0) FROM integration.api_call a WHERE a.client_id = "
        + "c.client_id AND a.at >= ?) AS avg_ms FROM integration.api_client c ORDER BY c.client_id", since, since,
        since));
    return out;
  }
}
