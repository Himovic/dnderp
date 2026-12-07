package dz.dnd.erp.integration.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.InboundHandler;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.net.URI;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Interface sheets (Annexe B): every creation or change puts the interface in PENDING (traffic paused) until another
 * user validates it (SoD INT_INTERFACE_CHANGE).
 */
@Service
public class InterfaceService {

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final AuditTrail audit;
  private final SegregationOfDuties sod;
  private final CurrentUserProvider users;
  private final List<InboundHandler> handlers;

  InterfaceService(JdbcTemplate jdbc, AccessControl access, AuditTrail audit, SegregationOfDuties sod,
      CurrentUserProvider users, List<InboundHandler> handlers) {
    this.jdbc = jdbc;
    this.access = access;
    this.audit = audit;
    this.sod = sod;
    this.users = users;
    this.handlers = handlers;
  }

  /** Sheet of an interface (Annexe B). */
  public record Sheet(String code, String name, String sourceSystem, String targetSystem, String dataDescription,
      String mode, String direction, String handlerKey, String eventTypes, String endpointUrl, String secretEnv,
      UUID companyId, Integer expectedEveryMinutes, Integer volumePerDay, String securityNotes, String errorHandling,
      Integer maxAttempts, Integer retryDelaySeconds, String ownerRole) {
  }

  String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  Optional<InboundHandler> handler(String key) {
    return handlers.stream().filter(h -> h.supports(key)).findFirst();
  }

  private void check(Sheet s) {
    if (s.code() == null || !s.code().matches("[A-Z0-9_]{2,60}")) {
      throw new BusinessException("INT_CODE_INVALID", String.valueOf(s.code()));
    }
    if ("IN".equals(s.direction())) {
      if (s.handlerKey() == null || handler(s.handlerKey()).isEmpty()) {
        throw new BusinessException("INT_HANDLER_UNKNOWN", String.valueOf(s.handlerKey()));
      }
    } else if ("OUT".equals(s.direction())) {
      if (s.eventTypes() == null || s.eventTypes().isBlank()) {
        throw new BusinessException("INT_EVENT_TYPES_REQUIRED");
      }
      URI uri;
      try {
        uri = URI.create(String.valueOf(s.endpointUrl()));
      } catch (IllegalArgumentException e) {
        throw new BusinessException("INT_ENDPOINT_INVALID", String.valueOf(s.endpointUrl()));
      }
      if (!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme()) || uri.getHost() == null) {
        throw new BusinessException("INT_ENDPOINT_INVALID", String.valueOf(s.endpointUrl()));
      }
      if (s.secretEnv() != null && !s.secretEnv().isBlank() && !s.secretEnv().matches("[A-Z][A-Z0-9_]{2,99}")) {
        throw new BusinessException("INT_SECRET_REFERENCE_INVALID", s.secretEnv());
      }
    } else {
      throw new BusinessException("INT_DIRECTION_INVALID", String.valueOf(s.direction()));
    }
  }

  @Transactional
  public Map<String, Object> create(Sheet s) {
    access.require("integration:interface:create");
    check(s);
    if (jdbc.queryForObject("SELECT count(*) FROM integration.interface_def WHERE code = "
        + "?", Long.class, s.code()) > 0) {
      throw new BusinessException(HttpStatus.CONFLICT, "INT_CODE_EXISTS", s.code());
    }
    UUID id = UUID.randomUUID();
    Timestamp now = Timestamp.from(Instant.now());
    jdbc.update("INSERT INTO integration.interface_def (id, code, name, source_system, target_system, "
        + "data_description, mode, direction, handler_key, event_types, endpoint_url, secret_env, company_id, "
        + "expected_every_minutes, volume_per_day, security_notes, error_handling, max_attempts, retry_delay_seconds, "
        + "owner_role, status, updated_by, updated_at, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
        + "?, ?, ?, ?, ?, ?, 'PENDING', ?, ?, ?)", id, s.code(), s.name(), s.sourceSystem(), s.targetSystem(),
        s.dataDescription(), s.mode(), s.direction(), s.handlerKey(), s.eventTypes(), s.endpointUrl(), s.secretEnv(),
        s.companyId(), s.expectedEveryMinutes(), s.volumePerDay(), s.securityNotes(), s.errorHandling(),
        s.maxAttempts() == null ? 5 : s.maxAttempts(), s.retryDelaySeconds() == null ? 60 : s.retryDelaySeconds(),
        s.ownerRole() == null || s.ownerRole().isBlank() ? "ERP_ADMIN" : s.ownerRole(), me(), now, now);
    audit.record("integration", "Interface", id.toString(), "CREATE", null, s, null, s.companyId());
    return get(id);
  }

  @Transactional
  public Map<String, Object> update(UUID id, Sheet s) {
    access.require("integration:interface:update");
    Map<String, Object> before = get(id);
    check(new Sheet((String) before.get("code"), s.name(), s.sourceSystem(), s.targetSystem(), s.dataDescription(),
        s.mode(), s.direction(), s.handlerKey(), s.eventTypes(), s.endpointUrl(), s.secretEnv(), s.companyId(),
        s.expectedEveryMinutes(), s.volumePerDay(), s.securityNotes(), s.errorHandling(), s.maxAttempts(),
        s.retryDelaySeconds(), s.ownerRole()));
    jdbc.update("UPDATE integration.interface_def SET name = ?, source_system = ?, target_system = ?, "
        + "data_description = ?, mode = ?, direction = ?, handler_key = ?, event_types = ?, endpoint_url = ?, "
        + "secret_env = ?, company_id = ?, expected_every_minutes = ?, volume_per_day = ?, security_notes = ?, "
        + "error_handling = ?, max_attempts = ?, retry_delay_seconds = ?, owner_role = ?, status = 'PENDING', "
        + "validated_by = NULL, validated_at = NULL, updated_by = ?, updated_at = now(), version = version + 1 "
        + "WHERE id = ?", s.name(), s.sourceSystem(), s.targetSystem(), s.dataDescription(), s.mode(),
        s.direction(), s.handlerKey(), s.eventTypes(), s.endpointUrl(), s.secretEnv(), s.companyId(),
        s.expectedEveryMinutes(), s.volumePerDay(), s.securityNotes(), s.errorHandling(),
        s.maxAttempts() == null ? 5 : s.maxAttempts(), s.retryDelaySeconds() == null ? 60 : s.retryDelaySeconds(),
        s.ownerRole() == null || s.ownerRole().isBlank() ? "ERP_ADMIN" : s.ownerRole(), me(), id);
    audit.record("integration", "Interface", id.toString(), "UPDATE", before, s, null, s.companyId());
    return get(id);
  }

  /** Validation of the sheet by another user than its last author: the interface becomes ACTIVE. */
  @Transactional
  public Map<String, Object> validate(UUID id) {
    access.require("integration:interface:validate");
    Map<String, Object> i = get(id);
    if (!"PENDING".equals(i.get("status"))) {
      throw new BusinessException("INT_INTERFACE_NOT_PENDING", i.get("code"));
    }
    sod.assertDistinct("INT_INTERFACE_CHANGE", (String) i.get("updated_by"), me());
    jdbc.update("UPDATE integration.interface_def SET status = 'ACTIVE', validated_by = ?, validated_at = now(), "
        + "version = version + 1 WHERE id = ?", me(), id);
    audit.record("integration", "Interface", id.toString(), "VALIDATE", Map.of("status", "PENDING"),
        Map.of("status", "ACTIVE"), null, (UUID) i.get("company_id"));
    return get(id);
  }

  @Transactional
  public Map<String, Object> deactivate(UUID id, String reason) {
    access.require("integration:interface:update");
    Map<String, Object> i = get(id);
    jdbc.update("UPDATE integration.interface_def SET status = 'INACTIVE', updated_by = ?, updated_at = now(), "
        + "version = version + 1 WHERE id = ?", me(), id);
    audit.record("integration", "Interface", id.toString(), "DEACTIVATE", Map.of("status", i.get("status")),
        Map.of("status", "INACTIVE"), reason, (UUID) i.get("company_id"));
    return get(id);
  }

  Map<String, Object> get(UUID id) {
    return jdbc.queryForList("SELECT * FROM integration.interface_def WHERE id = ?", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
  }

  Map<String, Object> byCode(String code) {
    return jdbc.queryForList("SELECT * FROM integration.interface_def WHERE code = ?", code).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "INT_INTERFACE_UNKNOWN", code));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> sheet(UUID id) {
    access.require("integration:interface:read");
    return get(id);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(String direction, String status, int page, int size) {
    access.require("integration:interface:read");
    int s = Math.min(Math.max(size, 1), 200);
    int p = Math.max(page, 0);
    String where = " FROM integration.interface_def WHERE (CAST(? AS VARCHAR) IS NULL OR direction = ?) "
        + "AND (CAST(? AS VARCHAR) IS NULL OR status = ?)";
    long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, direction, direction, status, status);
    return new PageResponse<>(jdbc.queryForList("SELECT *" + where + " ORDER BY code LIMIT ? OFFSET ?", direction,
        direction, status, status, s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }

  /** Handler keys available for inbound interfaces (imports and business handlers). */
  public List<String> handlerKeys() {
    access.require("integration:interface:read");
    return handlers.stream().flatMap(h -> h.handlerKeys().stream()).sorted().toList();
  }
}
