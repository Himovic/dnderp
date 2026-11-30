package dz.dnd.erp.platform.internal.audit;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.PageResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Search and export of the audit log (SCE-040, D09). */
@Service
@Transactional(readOnly = true)
public class AuditQueryService {

  /** One audit entry. */
  public record Entry(long seq, UUID id, Instant occurredAt, String actor, String clientIp, String module,
      String entityType, String entityId, String action, String before, String after, String diff,
      String reason, String hash) {
  }

  /** Search filters (all optional). */
  public record Filter(String module, String entityType, String entityId, String actor, String action,
      Instant from, Instant to) {
  }

  private final JdbcTemplate jdbc;
  private final AccessControl access;

  AuditQueryService(JdbcTemplate jdbc, AccessControl access) {
    this.jdbc = jdbc;
    this.access = access;
  }

  public PageResponse<Entry> search(Filter f, int page, int size) {
    access.require("platform:audit:read");
    List<Object> args = new ArrayList<>();
    String where = where(f, args);
    long total = jdbc.queryForObject("SELECT count(*) FROM platform.audit_log" + where, Long.class, args.toArray());
    List<Object> pageArgs = new ArrayList<>(args);
    pageArgs.add(size);
    pageArgs.add((long) page * size);
    List<Entry> rows = jdbc.query("SELECT * FROM platform.audit_log" + where + " ORDER BY seq DESC LIMIT ? OFFSET ?",
        (rs, i) -> new Entry(rs.getLong("seq"), rs.getObject("id", UUID.class),
            rs.getTimestamp("occurred_at").toInstant(), rs.getString("actor"), rs.getString("client_ip"),
            rs.getString("module"), rs.getString("entity_type"), rs.getString("entity_id"), rs.getString("action"),
            rs.getString("before_state"), rs.getString("after_state"), rs.getString("diff"), rs.getString("reason"),
            rs.getString("hash")), pageArgs.toArray());
    return new PageResponse<>(rows, page, size, total, (int) ((total + size - 1) / Math.max(size, 1)));
  }

  private static String where(Filter f, List<Object> args) {
    StringBuilder sql = new StringBuilder(" WHERE 1=1");
    Map<String, String> eq = new java.util.LinkedHashMap<>();
    eq.put("module", f.module());
    eq.put("entity_type", f.entityType());
    eq.put("entity_id", f.entityId());
    eq.put("actor", f.actor());
    eq.put("action", f.action());
    eq.forEach((col, value) -> {
      if (value != null && !value.isBlank()) {
        sql.append(" AND ").append(col).append(" = ?");
        args.add(value);
      }
    });
    if (f.from() != null) {
      sql.append(" AND occurred_at >= ?");
      args.add(Timestamp.from(f.from()));
    }
    if (f.to() != null) {
      sql.append(" AND occurred_at < ?");
      args.add(Timestamp.from(f.to()));
    }
    return sql.toString();
  }
}
