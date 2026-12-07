package dz.dnd.erp.platform.internal.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.RequestContext;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes the hash-chained audit log. A transaction-scoped advisory lock serialises appends so that
 * every entry references the hash of its predecessor.
 */
@Service
public class AuditService implements AuditTrail {

  static final long CHAIN_LOCK = 0x4155444954L;

  private final JdbcTemplate jdbc;
  private final Actors actors;
  private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
      .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
      .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);

  AuditService(JdbcTemplate jdbc, Actors actors) {
    this.jdbc = jdbc;
    this.actors = actors;
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRED)
  public void record(String module, String entityType, String entityId, String action, Object before,
      Object after, String reason, UUID companyId) {
    String beforeJson = toJson(before);
    String afterJson = toJson(after);
    String diffJson = toJson(diff(before, after));
    Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
    jdbc.queryForObject("SELECT pg_advisory_xact_lock(?)", Object.class, CHAIN_LOCK);
    jdbc.update("""
        INSERT INTO platform.audit_log (id, occurred_at, actor, client_ip, company_id, module, entity_type,
            entity_id, action, before_state, after_state, diff, reason, prev_hash, hash)
        SELECT v.id, v.ts, v.actor, v.ip, v.company, v.module, v.etype, v.eid, v.action, v.b, v.a, v.d, v.reason,
               prev.h,
               platform.audit_hash(prev.h, v.id, v.ts, v.actor, v.module, v.etype, v.eid, v.action, v.b, v.a,
                                   v.d, v.reason)
        FROM (SELECT ?::uuid AS id, ?::timestamptz AS ts, ?::varchar AS actor, ?::varchar AS ip,
                     ?::uuid AS company, ?::varchar AS module, ?::varchar AS etype, ?::varchar AS eid,
                     ?::varchar AS action, ?::jsonb AS b, ?::jsonb AS a, ?::jsonb AS d, ?::varchar AS reason) v,
             (SELECT coalesce((SELECT hash FROM platform.audit_log ORDER BY seq DESC LIMIT 1),
                              repeat('0', 64)) AS h) prev
        """,
        UUID.randomUUID(), Timestamp.from(now), actors.current(), RequestContext.clientIp(), companyId, module,
        entityType, entityId, action, beforeJson, afterJson, diffJson, reason);
  }

  @Override
  @Transactional(readOnly = true)
  public java.util.List<Change> history(String module, String entityType, String entityId) {
    return jdbc.query("SELECT occurred_at, actor, action, before_state, after_state, reason FROM platform.audit_log "
        + "WHERE module = ? AND entity_type = ? AND entity_id = ? ORDER BY seq", (rs, i) -> new Change(
            rs.getTimestamp("occurred_at").toInstant(), rs.getString("actor"), rs.getString("action"),
            rs.getString("before_state"), rs.getString("after_state"), rs.getString("reason")), module, entityType,
        entityId);
  }

  private String toJson(Object value) {
    if (value == null) {
      return null;
    }
    try {
      return json.writeValueAsString(value);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("Audit payload not serialisable", e);
    }
  }

  /** Field-level difference {field: {before, after}} when both states are objects. */
  @SuppressWarnings("unchecked")
  Map<String, Object> diff(Object before, Object after) {
    if (before == null || after == null) {
      return null;
    }
    Map<String, Object> b = json.convertValue(before, Map.class);
    Map<String, Object> a = json.convertValue(after, Map.class);
    Map<String, Object> diff = new LinkedHashMap<>();
    TreeSet<String> keys = new TreeSet<>(b.keySet());
    keys.addAll(a.keySet());
    for (String key : keys) {
      Object x = b.get(key);
      Object y = a.get(key);
      if (!Objects.equals(x, y)) {
        Map<String, Object> change = new LinkedHashMap<>();
        change.put("before", x);
        change.put("after", y);
        diff.put(key, change);
      }
    }
    return diff;
  }
}
