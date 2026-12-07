package dz.dnd.erp.platform.internal.security;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.PageResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Login history (EXT-0408, EXT-0411): the first call of every SSO session (claim {@code sid}) is recorded with its
 * authentication time and methods ({@code amr}, {@code acr}), client, address and browser; every call refused for a
 * missing second factor is recorded once per session. Keycloak keeps its own events (failures, lockouts, OTP changes).
 */
@Service
public class LoginHistory {

  /** Already recorded sessions of this instance (a cache: the unique index is the guarantee). */
  private final Set<String> seen = Collections.newSetFromMap(new LinkedHashMap<>(1024, 0.75f, true) {
    @Override
    protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
      return size() > 20_000;
    }
  });
  private final JdbcTemplate jdbc;
  private final AccessControl access;

  LoginHistory(JdbcTemplate jdbc, AccessControl access) {
    this.jdbc = jdbc;
    this.access = access;
  }

  /** One authenticated call: records the session the first time it is seen. */
  public void record(String eventType, String username, String sessionId, Instant authTime, Collection<String> amr,
      String acr, boolean mfa, String clientId, String ip, String userAgent) {
    String key = eventType + "|" + username + "|" + sessionId;
    synchronized (seen) {
      if (sessionId != null && !seen.add(key)) {
        return;
      }
    }
    jdbc.update("""
        INSERT INTO platform.login_event (id, username, session_id, event_type, auth_time, amr, acr, mfa, client_id,
          ip_address, user_agent, occurred_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())
        ON CONFLICT DO NOTHING""", UUID.randomUUID(), username, sessionId, eventType,
        authTime == null ? null : Timestamp.from(authTime), amr == null ? null : String.join(",", amr), acr, mfa,
        clientId, ip, userAgent == null ? null : userAgent.substring(0, Math.min(400, userAgent.length())));
  }

  /** Paginated history, newest first (filters optional). */
  public PageResponse<Map<String, Object>> search(String username, String eventType, OffsetDateTime from,
      OffsetDateTime to, int page, int size) {
    access.require("platform:security:read");
    int limit = Math.min(Math.max(1, size), 500);
    String where = """
         WHERE (CAST(? AS VARCHAR) IS NULL OR username = ?) AND (CAST(? AS VARCHAR) IS NULL OR event_type = ?)
           AND (CAST(? AS TIMESTAMPTZ) IS NULL OR occurred_at >= ?)
           AND (CAST(? AS TIMESTAMPTZ) IS NULL OR occurred_at < ?)
        """;
    Object[] args = {username, username, eventType, eventType, from, from, to, to};
    Long total = jdbc.queryForObject("SELECT count(*) FROM platform.login_event" + where, Long.class, args);
    Object[] pageArgs = java.util.Arrays.copyOf(args, args.length + 2);
    pageArgs[args.length] = limit;
    pageArgs[args.length + 1] = (long) Math.max(0, page) * limit;
    List<Map<String, Object>> rows = jdbc.queryForList("""
        SELECT id, username, session_id AS "sessionId", event_type AS "eventType", auth_time AS "authTime", amr, acr,
               mfa, client_id AS "clientId", ip_address AS "ipAddress", user_agent AS "userAgent",
               occurred_at AS "occurredAt"
          FROM platform.login_event""" + where + " ORDER BY occurred_at DESC, id LIMIT ? OFFSET ?", pageArgs);
    long count = total == null ? 0 : total;
    return new PageResponse<>(rows, Math.max(0, page), limit, count, (int) ((count + limit - 1) / limit));
  }
}
