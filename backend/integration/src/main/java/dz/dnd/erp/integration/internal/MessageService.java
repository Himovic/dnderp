package dz.dnd.erp.integration.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.InboundHandler;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Message journal of the interfaces: inbound reception (idempotent) and processing by the business handler in its
 * own transaction, failure detection with incidents and notification of the owner role, correction of the content
 * (traced, SoD INT_PAYLOAD_FIX with the replay), replay of FAILED / DEAD messages only, motivated discard.
 */
@Service
public class MessageService {

  private static final int MAX_ERROR = 2000;

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final AuditTrail audit;
  private final SegregationOfDuties sod;
  private final ControlRules controls;
  private final Notifications notifications;
  private final InterfaceService interfaces;
  private final TransactionTemplate separate;

  MessageService(JdbcTemplate jdbc, AccessControl access, AuditTrail audit, SegregationOfDuties sod,
      ControlRules controls, Notifications notifications, InterfaceService interfaces, PlatformTransactionManager tm) {
    this.jdbc = jdbc;
    this.access = access;
    this.audit = audit;
    this.sod = sod;
    this.controls = controls;
    this.notifications = notifications;
    this.interfaces = interfaces;
    this.separate = new TransactionTemplate(tm);
    this.separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  static String sha256(String s) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  void event(UUID messageId, String action, String statusAfter, String detail) {
    jdbc.update("INSERT INTO integration.message_event (id, message_id, at, actor, action, status_after, detail) "
        + "VALUES (?, ?, now(), ?, ?, ?, "
        + "?)", UUID.randomUUID(), messageId, interfaces.me(), action, statusAfter, detail);
  }

  /** Journals a new message (inbound reception or outbound capture). */
  UUID journal(Map<String, Object> itf, UUID companyId, String idempotencyKey, String eventType, String payload) {
    UUID id = UUID.randomUUID();
    Timestamp now = Timestamp.from(Instant.now());
    jdbc.update("INSERT INTO integration.message (id, interface_id, interface_code, direction, company_id, "
        + "idempotency_key, event_type, payload, payload_sha256, status, attempts, next_attempt_at, created_by, "
        + "created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'RECEIVED', 0, ?, ?, ?, ?)", id, itf.get("id"),
        itf.get("code"), itf.get("direction"), companyId, idempotencyKey, eventType, payload, sha256(payload), now,
        interfaces.me(), now, now);
    event(id, "RECEIVED", "RECEIVED", null);
    return id;
  }

  Map<String, Object> message(UUID id) {
    return jdbc.queryForList("SELECT * FROM integration.message WHERE id = ?", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
  }

  /**
   * Inbound message: journaled first (kept even when processing fails), an already received idempotency key returns
   * the first message without processing it again; then processed by the business handler.
   */
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public Map<String, Object> receive(String code, UUID companyId, String idempotencyKey, String payload) {
    Map<String, Object> itf = interfaces.byCode(code);
    if (!"IN".equals(itf.get("direction"))) {
      throw new BusinessException("INT_DIRECTION_INVALID", code);
    }
    if (!"ACTIVE".equals(itf.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "INT_INTERFACE_INACTIVE", code);
    }
    String key = (String) itf.get("handler_key");
    InboundHandler handler = interfaces.handler(key)
        .orElseThrow(() -> new BusinessException("INT_HANDLER_UNKNOWN", key));
    access.require(handler.requiredPermission(key));
    if (payload == null || payload.isBlank()) {
      throw new BusinessException("INT_PAYLOAD_INVALID", "empty");
    }
    UUID company = companyId != null ? companyId : (UUID) itf.get("company_id");
    String idem = idempotencyKey == null || idempotencyKey.isBlank() ? null : idempotencyKey.trim();
    UUID id;
    try {
      id = separate.execute(t -> journal(itf, company, idem, null, payload));
    } catch (DuplicateKeyException e) {
      Map<String, Object> first = jdbc.queryForMap("SELECT * FROM integration.message WHERE interface_id = ? AND "
          + "idempotency_key = ?", itf.get("id"), idem);
      separate.executeWithoutResult(t -> event((UUID) first.get("id"), "DUPLICATE", (String) first.get("status"),
          "Idempotency-Key " + idem));
      Map<String, Object> out = summary(first);
      out.put("duplicate", true);
      return out;
    }
    process(id, handler, key);
    return summary(message(id));
  }

  /** Processing by the handler in its own transaction; a failure is journaled and raises an incident. */
  private void process(UUID id, InboundHandler handler, String key) {
    Map<String, Object> m = message(id);
    try {
      String reference = separate.execute(t -> {
        jdbc.update("UPDATE integration.message SET status = 'PROCESSING', attempts = attempts + 1, updated_at = "
            + "now() WHERE id = ?", id);
        String ref = handler.handle(key, (UUID) m.get("company_id"), (String) m.get("payload"));
        jdbc.update("UPDATE integration.message SET status = 'PROCESSED', reference = ?, last_error = NULL, "
            + "processed_at = now(), updated_at = now() WHERE id = ?", ref, id);
        event(id, "PROCESSED", "PROCESSED", ref);
        resolveIncidents(id);
        return ref;
      });
      if (reference == null) {
        return;
      }
    } catch (BusinessException e) {
      fail(m, e.getCode() + " " + java.util.Arrays.toString(e.getArgs()));
    } catch (RuntimeException e) {
      fail(m, e.getClass().getSimpleName() + ": " + e.getMessage());
    }
  }

  private void fail(Map<String, Object> m, String error) {
    UUID id = (UUID) m.get("id");
    String e = error.length() > MAX_ERROR ? error.substring(0, MAX_ERROR) : error;
    separate.executeWithoutResult(t -> {
      jdbc.update("UPDATE integration.message SET status = 'FAILED', attempts = GREATEST(attempts, 1), "
          + "last_error = ?, updated_at = now() WHERE id = ?", e, id);
      event(id, "FAILED", "FAILED", e);
      raise((String) m.get("interface_code"), id, "MESSAGE_FAILED", e);
    });
  }

  /** Raises an incident (once per message and kind) and notifies the owner role of the interface. */
  void raise(String interfaceCode, UUID messageId, String kind, String detail) {
    long open = messageId == null
        ? jdbc.queryForObject("SELECT count(*) FROM integration.incident WHERE interface_code = ? AND kind = ? AND "
            + "status = 'OPEN'", Long.class, interfaceCode, kind)
        : jdbc.queryForObject("SELECT count(*) FROM integration.incident WHERE message_id = ? AND kind = ? AND "
            + "status = 'OPEN'", Long.class, messageId, kind);
    if (open > 0) {
      return;
    }
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO integration.incident (id, interface_code, message_id, kind, status, detail, raised_at) "
        + "VALUES (?, ?, ?, ?, 'OPEN', ?, now())", id, interfaceCode, messageId, kind, detail);
    String owner = jdbc.queryForList("SELECT owner_role FROM integration.interface_def WHERE code = ?", String.class,
        interfaceCode).stream().findFirst().orElse("ERP_ADMIN");
    notifications.notifyRole(owner, "INTEGRATION", "Incident d'interface " + interfaceCode + " (" + kind + ")",
        detail == null ? "" : detail, messageId == null ? "/integration/incidents" : "/integration/messages/"
        + messageId);
    audit.record("integration", "Incident", id.toString(), "RAISE", null, Map.of("interface", interfaceCode, "kind",
        kind), detail, null);
  }

  void resolveIncidents(UUID messageId) {
    jdbc.update("UPDATE integration.incident SET status = 'RESOLVED', resolved_at = now(), resolved_by = ? WHERE "
        + "message_id = ? AND status = 'OPEN'", interfaces.me(), messageId);
  }

  private static Map<String, Object> summary(Map<String, Object> m) {
    Map<String, Object> out = new LinkedHashMap<>();
    for (String k : List.of("id", "interface_code", "status", "attempts", "reference", "last_error", "created_at",
        "processed_at")) {
      out.put(k, m.get(k));
    }
    out.put("duplicate", false);
    return out;
  }

  private Map<String, Object> requireRetryable(UUID id) {
    Map<String, Object> m = message(id);
    if (!List.of("FAILED", "DEAD").contains(m.get("status"))) {
      throw new BusinessException("INT_REPLAY_NOT_ALLOWED", m.get("status"));
    }
    return m;
  }

  /**
   * Replay of a FAILED or DEAD message: inbound messages are processed again with the permissions of the replayer;
   * outbound messages are queued for an immediate delivery. A corrected message is replayed by another user.
   */
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public Map<String, Object> replay(UUID id) {
    access.require("integration:message:validate");
    Map<String, Object> m = requireRetryable(id);
    if (m.get("fixed_by") != null) {
      sod.assertDistinct("INT_PAYLOAD_FIX", (String) m.get("fixed_by"), interfaces.me());
    }
    Map<String, Object> itf = interfaces.get((UUID) m.get("interface_id"));
    if (!"ACTIVE".equals(itf.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "INT_INTERFACE_INACTIVE", itf.get("code"));
    }
    separate.executeWithoutResult(t -> {
      event(id, "REPLAY", (String) m.get("status"), null);
      audit.record("integration", "Message", id.toString(), "REPLAY", Map.of("status", m.get("status")), null, null,
          (UUID) m.get("company_id"));
    });
    if ("IN".equals(m.get("direction"))) {
      String key = (String) itf.get("handler_key");
      InboundHandler handler = interfaces.handler(key)
          .orElseThrow(() -> new BusinessException("INT_HANDLER_UNKNOWN", key));
      access.require(handler.requiredPermission(key));
      process(id, handler, key);
    } else {
      separate.executeWithoutResult(t -> jdbc.update("UPDATE integration.message SET status = 'RECEIVED', attempts = "
          + "0, next_attempt_at = now(), updated_at = now() WHERE id = ?", id));
    }
    return summary(message(id));
  }

  /** Replay of several messages; each result is reported, a refusal does not stop the others. */
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public List<Map<String, Object>> replayAll(List<UUID> ids) {
    access.require("integration:message:validate");
    List<Map<String, Object>> out = new ArrayList<>();
    for (UUID id : ids) {
      try {
        out.add(replay(id));
      } catch (BusinessException e) {
        out.add(Map.of("id", id, "status", "REFUSED", "last_error", e.getCode()));
      }
    }
    return out;
  }

  /** Correction of the content of a FAILED / DEAD message: motivated, old and new fingerprints kept. */
  @Transactional
  public Map<String, Object> fix(UUID id, String payload, String reason) {
    access.require("integration:message:update");
    Map<String, Object> m = requireRetryable(id);
    controls.enforce("INT_FIX_REASON_REQUIRED", (UUID) m.get("company_id"), reason == null
        || reason.trim().length() < 10, id);
    if (payload == null || payload.isBlank()) {
      throw new BusinessException("INT_PAYLOAD_INVALID", "empty");
    }
    String before = (String) m.get("payload_sha256");
    String after = sha256(payload);
    jdbc.update("UPDATE integration.message SET payload = ?, payload_sha256 = ?, fixed_by = ?, fixed_at = now(), "
        + "updated_at = now() WHERE id = ?", payload, after, interfaces.me(), id);
    event(id, "FIX", (String) m.get("status"), "sha256 " + before + " -> " + after + " : " + reason + "\n---\n"
        + m.get("payload"));
    audit.record("integration", "Message", id.toString(), "FIX", Map.of("sha256", before), Map.of("sha256", after),
        reason, (UUID) m.get("company_id"));
    return message(id);
  }

  /** Discard of a message that will not be replayed (motivated); its incidents are resolved. */
  @Transactional
  public Map<String, Object> discard(UUID id, String reason) {
    access.require("integration:message:validate");
    Map<String, Object> m = requireRetryable(id);
    controls.enforce("INT_DISCARD_REASON_REQUIRED", (UUID) m.get("company_id"), reason == null
        || reason.trim().length() < 10, id);
    jdbc.update("UPDATE integration.message SET status = 'DISCARDED', updated_at = now() WHERE id = ?", id);
    event(id, "DISCARD", "DISCARDED", reason);
    resolveIncidents(id);
    audit.record("integration", "Message", id.toString(), "DISCARD", Map.of("status", m.get("status")),
        Map.of("status", "DISCARDED"), reason, (UUID) m.get("company_id"));
    return message(id);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(String interfaceCode, String status, String direction, int page,
      int size) {
    access.require("integration:message:read");
    int s = Math.min(Math.max(size, 1), 200);
    int p = Math.max(page, 0);
    String where = " FROM integration.message WHERE (CAST(? AS VARCHAR) IS NULL OR interface_code = ?) AND "
        + "(CAST(? AS VARCHAR) IS NULL OR status = ?) AND (CAST(? AS VARCHAR) IS NULL OR direction = ?)";
    Object[] args = {interfaceCode, interfaceCode, status, status, direction, direction};
    long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, args);
    List<Object> a = new ArrayList<>(java.util.Arrays.asList(args));
    a.add(s);
    a.add((long) p * s);
    return new PageResponse<>(jdbc.queryForList("SELECT id, interface_code, direction, company_id, idempotency_key, "
        + "event_type, status, attempts, next_attempt_at, last_error, reference, created_by, created_at, processed_at, "
        + "fixed_by" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?", a.toArray()), p, s, total,
        (int) ((total + s - 1) / s));
  }

  /** A message with its content and its history (every attempt, correction, replay). */
  @Transactional(readOnly = true)
  public Map<String, Object> detail(UUID id) {
    access.require("integration:message:read");
    Map<String, Object> out = new LinkedHashMap<>(message(id));
    out.put("events", jdbc.queryForList("SELECT at, actor, action, status_after, detail FROM integration.message_event "
        + "WHERE message_id = ? ORDER BY at, id", id));
    out.put("incidents", jdbc.queryForList("SELECT id, kind, status, detail, raised_at, resolved_at, resolved_by FROM "
        + "integration.incident WHERE message_id = ? ORDER BY raised_at", id));
    return out;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> incidents(String status, int page, int size) {
    access.require("integration:message:read");
    int s = Math.min(Math.max(size, 1), 200);
    int p = Math.max(page, 0);
    String where = " FROM integration.incident WHERE (CAST(? AS VARCHAR) IS NULL OR status = ?)";
    long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, status, status);
    return new PageResponse<>(jdbc.queryForList("SELECT *" + where + " ORDER BY raised_at DESC LIMIT ? OFFSET ?",
        status, status, s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }
}
