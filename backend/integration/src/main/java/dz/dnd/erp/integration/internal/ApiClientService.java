package dz.dnd.erp.integration.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.ApiKeyResolver;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * API clients (EXT-0415..0417): technical accounts with one role and an optional company, authenticated by a key shown
 * once (only its SHA-256 is stored), with a mandatory and bounded expiry, activated by another user than the creator
 * (SoD INT_API_CLIENT), rotated or revoked; the key resolves to the account {@code api-<client>} whose permissions,
 * scopes, SoD and audit are those of any user; every call is logged and the calls per minute are limited.
 */
@Service
public class ApiClientService implements ApiKeyResolver {

  private static final String KEY_PREFIX = "dderp_";
  private static final SecureRandom RANDOM = new SecureRandom();

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final AuditTrail audit;
  private final SegregationOfDuties sod;
  private final Parameters parameters;
  private final InterfaceService interfaces;
  private final Map<String, long[]> lastUse = new ConcurrentHashMap<>();
  private final Map<String, Window> windows = new ConcurrentHashMap<>();

  private record Window(long minute, AtomicInteger calls) {
  }

  ApiClientService(JdbcTemplate jdbc, AccessControl access, AuditTrail audit, SegregationOfDuties sod,
      Parameters parameters, InterfaceService interfaces) {
    this.jdbc = jdbc;
    this.access = access;
    this.audit = audit;
    this.sod = sod;
    this.parameters = parameters;
    this.interfaces = interfaces;
  }

  /** Account name of a client in the ERP (permissions, audit). */
  static String username(String clientId) {
    return "api-" + clientId;
  }

  private static String newKey() {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    return KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  public record ClientCommand(String clientId, String name, UUID companyId, String roleCode, Integer validityDays,
      Integer rateLimitPerMinute) {
  }

  /** Creates a PENDING client; the key is returned once and never stored in clear. */
  @Transactional
  public Map<String, Object> create(ClientCommand c) {
    access.require("integration:apiclient:create");
    if (c.clientId() == null || !c.clientId().matches("[a-z0-9][a-z0-9-]{1,59}")) {
      throw new BusinessException("INT_CLIENT_ID_INVALID", String.valueOf(c.clientId()));
    }
    if (c.roleCode() == null || c.roleCode().isBlank()) {
      throw new BusinessException("INT_API_CLIENT_ROLE_REQUIRED");
    }
    List<String> forbidden = Arrays.stream(parameters.string("integration.api.forbidden-roles", c.companyId(),
        "ERP_ADMIN,SECURITY_ADMIN").split(",")).map(String::trim).toList();
    if (forbidden.contains(c.roleCode())) {
      throw new BusinessException("INT_API_CLIENT_ROLE_FORBIDDEN", c.roleCode());
    }
    int max = parameters.integer("integration.api.max-validity-days", c.companyId(), 365);
    if (c.validityDays() == null || c.validityDays() < 1 || c.validityDays() > max) {
      throw new BusinessException("INT_API_CLIENT_EXPIRY", String.valueOf(c.validityDays()), max);
    }
    if (jdbc.queryForObject("SELECT count(*) FROM integration.api_client WHERE client_id = ?", Long.class,
        c.clientId()) > 0) {
      throw new BusinessException(HttpStatus.CONFLICT, "INT_CLIENT_ID_EXISTS", c.clientId());
    }
    int rate = c.rateLimitPerMinute() == null ? parameters.integer("integration.api.default-rate-limit",
        c.companyId(), 600) : c.rateLimitPerMinute();
    if (rate < 1) {
      throw new BusinessException("INT_RATE_LIMIT_INVALID", rate);
    }
    String key = newKey();
    UUID id = UUID.randomUUID();
    Instant now = Instant.now();
    jdbc.update("INSERT INTO integration.api_client (id, client_id, name, company_id, role_code, key_prefix, key_hash, "
        + "status, expires_at, rate_limit_per_minute, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', "
        + "?, ?, ?, ?)", id, c.clientId(), c.name() == null ? c.clientId() : c.name(), c.companyId(), c.roleCode(),
        key.substring(0, 12), MessageService.sha256(key), Timestamp.from(now.plus(Duration.ofDays(c.validityDays()))),
        rate, interfaces.me(), Timestamp.from(now));
    audit.record("integration", "ApiClient", c.clientId(), "CREATE", null, Map.of("role", c.roleCode(), "validityDays",
        c.validityDays(), "rateLimit", rate), null, c.companyId());
    Map<String, Object> out = new LinkedHashMap<>(get(id));
    out.put("apiKey", key);
    return out;
  }

  /** Activation by another user than the creator. */
  @Transactional
  public Map<String, Object> approve(UUID id) {
    access.require("integration:apiclient:validate");
    Map<String, Object> c = get(id);
    if (!"PENDING".equals(c.get("status"))) {
      throw new BusinessException("INT_API_CLIENT_NOT_PENDING", c.get("client_id"));
    }
    sod.assertDistinct("INT_API_CLIENT", (String) c.get("created_by"), interfaces.me());
    jdbc.update("UPDATE integration.api_client SET status = 'ACTIVE', approved_by = ?, approved_at = now() WHERE id "
        + "= ?",
        interfaces.me(), id);
    audit.record("integration", "ApiClient", (String) c.get("client_id"), "APPROVE", Map.of("status", "PENDING"),
        Map.of("status", "ACTIVE"), null, (UUID) c.get("company_id"));
    return get(id);
  }

  /** New key (the previous one stops working at once); returned once. */
  @Transactional
  public Map<String, Object> rotate(UUID id) {
    access.require("integration:apiclient:update");
    Map<String, Object> c = get(id);
    if ("REVOKED".equals(c.get("status"))) {
      throw new BusinessException("INT_API_CLIENT_REVOKED", c.get("client_id"));
    }
    String key = newKey();
    jdbc.update("UPDATE integration.api_client SET key_prefix = ?, key_hash = ?, rotated_at = now() WHERE id = ?",
        key.substring(0, 12), MessageService.sha256(key), id);
    audit.record("integration", "ApiClient", (String) c.get("client_id"), "ROTATE", Map.of("prefix",
        c.get("key_prefix")), Map.of("prefix", key.substring(0, 12)), null, (UUID) c.get("company_id"));
    Map<String, Object> out = new LinkedHashMap<>(get(id));
    out.put("apiKey", key);
    return out;
  }

  @Transactional
  public Map<String, Object> revoke(UUID id, String reason) {
    access.require("integration:apiclient:validate");
    Map<String, Object> c = get(id);
    if (reason == null || reason.trim().length() < 5) {
      throw new BusinessException("INT_REASON_REQUIRED");
    }
    jdbc.update("UPDATE integration.api_client SET status = 'REVOKED', revoked_by = ?, revoked_at = now(), "
        + "revoke_reason = ? WHERE id = ?", interfaces.me(), reason, id);
    audit.record("integration", "ApiClient", (String) c.get("client_id"), "REVOKE", Map.of("status",
        c.get("status")), Map.of("status", "REVOKED"), reason, (UUID) c.get("company_id"));
    return get(id);
  }

  Map<String, Object> get(UUID id) {
    return jdbc.queryForList("SELECT id, client_id, name, company_id, role_code, key_prefix, status, expires_at, "
        + "rate_limit_per_minute, created_by, created_at, approved_by, approved_at, rotated_at, revoked_by, "
        + "revoked_at, "
        + "revoke_reason, last_used_at FROM integration.api_client WHERE id = ?", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> client(UUID id) {
    access.require("integration:apiclient:read");
    return get(id);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(int page, int size) {
    access.require("integration:apiclient:read");
    int s = Math.min(Math.max(size, 1), 200);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM integration.api_client", Long.class);
    return new PageResponse<>(jdbc.queryForList("SELECT id, client_id, name, company_id, role_code, key_prefix, "
        + "status, "
        + "expires_at, rate_limit_per_minute, created_by, approved_by, last_used_at FROM integration.api_client ORDER "
        + "BY client_id LIMIT ? OFFSET ?", s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }

  /** Call log of a client (EXT-0417), most recent first. */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> calls(UUID id, int page, int size) {
    access.require("integration:apiclient:read");
    String clientId = (String) get(id).get("client_id");
    int s = Math.min(Math.max(size, 1), 200);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM integration.api_call WHERE client_id = ?", Long.class,
        clientId);
    return new PageResponse<>(jdbc.queryForList("SELECT at, method, path, status, duration_ms FROM "
        + "integration.api_call "
        + "WHERE client_id = ? ORDER BY at DESC LIMIT ? OFFSET ?", clientId, s, (long) p * s), p, s, total,
        (int) ((total + s - 1) / s));
  }

  // ---- ApiKeyResolver (called by the platform security filter, without user context) ----

  @Override
  public Optional<ApiPrincipal> resolve(String apiKey) {
    if (apiKey == null || !apiKey.startsWith(KEY_PREFIX)) {
      return Optional.empty();
    }
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT client_id, role_code, company_id FROM "
        + "integration.api_client WHERE key_hash = ? AND status = 'ACTIVE' AND expires_at > now()",
        MessageService.sha256(apiKey));
    if (rows.isEmpty()) {
      return Optional.empty();
    }
    Map<String, Object> r = rows.get(0);
    String clientId = (String) r.get("client_id");
    long minute = System.currentTimeMillis() / 60_000;
    long[] last = lastUse.computeIfAbsent(clientId, k -> new long[] {0});
    if (last[0] != minute) {
      last[0] = minute;
      jdbc.update("UPDATE integration.api_client SET last_used_at = now() WHERE client_id = ?", clientId);
    }
    return Optional.of(new ApiPrincipal(clientId, username(clientId), Set.of((String) r.get("role_code")),
        (UUID) r.get("company_id")));
  }

  @Override
  public boolean allow(ApiPrincipal principal) {
    Integer limit = jdbc.queryForObject("SELECT rate_limit_per_minute FROM integration.api_client WHERE client_id = ?",
        Integer.class, principal.clientId());
    long minute = System.currentTimeMillis() / 60_000;
    Window w = windows.compute(principal.clientId(), (k, old) -> old == null || old.minute() != minute
        ? new Window(minute, new AtomicInteger()) : old);
    return w.calls().incrementAndGet() <= (limit == null ? 0 : limit);
  }

  @Override
  public void record(ApiPrincipal principal, String method, String path, int status, long durationMs) {
    jdbc.update("INSERT INTO integration.api_call (id, client_id, at, method, path, status, duration_ms) VALUES (?, ?, "
        + "now(), ?, ?, ?, ?)", UUID.randomUUID(), principal.clientId(), method, path.length() > 500
        ? path.substring(0, 500) : path, status, durationMs);
  }
}
