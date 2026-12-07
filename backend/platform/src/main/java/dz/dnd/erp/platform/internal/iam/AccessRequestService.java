package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.Scope;
import dz.dnd.erp.platform.api.ScopeType;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.Errors;
import java.sql.Date;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Access requests (SCE-040): a dated role is requested with a reason, validated by another user than the requester
 * and the beneficiary (SoD {@code IAM_ACCESS_REQUEST}), then assigned through the SoD matrix; every assignment
 * reaching its end date is closed by a daily job, traced and notified. Periodic recertification is the access review
 * campaign ({@link AccessReviewService}).
 */
@Service
@Transactional
public class AccessRequestService {

  /** A requested access. */
  public record AccessRequestCommand(String username, String roleCode, ScopeType scopeType, String scopeValue,
      LocalDate validFrom, LocalDate validTo, String reason) {
  }

  private static final String SELECT = """
      SELECT id, username, role_code AS "roleCode", scope_type AS "scopeType", scope_value AS "scopeValue",
             valid_from AS "validFrom", valid_to AS "validTo", reason, status, requested_by AS "requestedBy",
             requested_at AS "requestedAt", decided_by AS "decidedBy", decided_at AS "decidedAt",
             decision_comment AS "decisionComment", assignment_id AS "assignmentId"
        FROM platform.access_request""";

  private final JdbcTemplate jdbc;
  private final UserAccountRepository accounts;
  private final AppRoleRepository roles;
  private final AssignmentService assignments;
  private final SegregationOfDuties sod;
  private final AccessControl access;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final Parameters parameters;
  private final Actors actors;

  AccessRequestService(JdbcTemplate jdbc, UserAccountRepository accounts, AppRoleRepository roles,
      AssignmentService assignments, SegregationOfDuties sod, AccessControl access, AuditTrail audit,
      Notifications notifications, Parameters parameters, Actors actors) {
    this.jdbc = jdbc;
    this.accounts = accounts;
    this.roles = roles;
    this.assignments = assignments;
    this.sod = sod;
    this.access = access;
    this.audit = audit;
    this.notifications = notifications;
    this.parameters = parameters;
    this.actors = actors;
  }

  public Map<String, Object> request(AccessRequestCommand cmd) {
    access.require("platform:accessrequest:create");
    if (cmd.username() == null || accounts.findByUsername(cmd.username()).isEmpty()) {
      throw Errors.notFound("User", cmd.username());
    }
    AppRole role = roles.findByCode(cmd.roleCode()).orElseThrow(() -> Errors.notFound("Role", cmd.roleCode()));
    if (!role.isActive()) {
      throw new BusinessException("ROLE_INACTIVE", cmd.roleCode());
    }
    if (cmd.reason() == null || cmd.reason().trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    if (cmd.validTo() == null) {
      throw new BusinessException("ACCESS_END_DATE_REQUIRED");
    }
    LocalDate from = cmd.validFrom() == null ? LocalDate.now() : cmd.validFrom();
    if (cmd.validTo().isBefore(from) || cmd.validTo().isBefore(LocalDate.now())) {
      throw new BusinessException("ACCESS_DATES_INVALID", from, cmd.validTo());
    }
    int maxDays = parameters.integer("security.access.max-days", null, 365);
    long days = ChronoUnit.DAYS.between(from, cmd.validTo()) + 1;
    if (days > maxDays) {
      throw new BusinessException("ACCESS_DURATION_EXCEEDED", days, maxDays);
    }
    Scope scope = cmd.scopeType() == null ? Scope.GLOBAL : Scope.of(cmd.scopeType(), cmd.scopeValue());
    UUID id = UUID.randomUUID();
    String me = actors.current();
    jdbc.update("""
        INSERT INTO platform.access_request (id, username, role_code, scope_type, scope_value, valid_from, valid_to,
          reason, status, requested_by, requested_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, now())""", id, cmd.username(), role.getCode(),
        scope.type().name(), scope.value(), Date.valueOf(from), Date.valueOf(cmd.validTo()), cmd.reason().trim(), me);
    Map<String, Object> after = get(id, false);
    audit.record("platform", "AccessRequest", id.toString(), "REQUEST", null, snapshot(after), cmd.reason(), null);
    notifications.notifyRole("SECURITY_ADMIN", "SECURITY", "Demande d’accès à valider",
        cmd.username() + " / " + role.getCode() + " jusqu’au " + cmd.validTo(), "/admin/access-requests");
    return after;
  }

  public Map<String, Object> approve(UUID id, String comment) {
    access.require("platform:accessrequest:validate");
    Map<String, Object> before = pending(id);
    String me = actors.current();
    sod.assertDistinct("IAM_ACCESS_REQUEST", (String) before.get("requestedBy"), me);
    sod.assertDistinct("IAM_ACCESS_REQUEST", (String) before.get("username"), me);
    Scope scope = Scope.of(ScopeType.valueOf((String) before.get("scopeType")), before.get("scopeValue"));
    LocalDate from = ((Date) before.get("validFrom")).toLocalDate();
    LocalDate to = ((Date) before.get("validTo")).toLocalDate();
    AssignmentService.AssignmentResult result = assignments.assignWithoutPermissionCheck(
        (String) before.get("username"), (String) before.get("roleCode"), scope, from, to,
        "Demande d’accès " + id + " : " + before.get("reason"));
    jdbc.update("""
        UPDATE platform.access_request SET status = 'APPROVED', decided_by = ?, decided_at = now(),
          decision_comment = ?, assignment_id = ?, version = version + 1 WHERE id = ?""", me, comment,
        result.assignment().getId(), id);
    Map<String, Object> after = get(id, false);
    audit.record("platform", "AccessRequest", id.toString(), "APPROVE", snapshot(before), snapshot(after), comment,
        null);
    notifications.notifyUser((String) before.get("username"), "SECURITY", "Accès accordé",
        before.get("roleCode") + " du " + from + " au " + to, "/");
    return after;
  }

  public Map<String, Object> reject(UUID id, String comment) {
    access.require("platform:accessrequest:validate");
    if (comment == null || comment.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Map<String, Object> before = pending(id);
    String me = actors.current();
    sod.assertDistinct("IAM_ACCESS_REQUEST", (String) before.get("requestedBy"), me);
    jdbc.update("""
        UPDATE platform.access_request SET status = 'REJECTED', decided_by = ?, decided_at = now(),
          decision_comment = ?, version = version + 1 WHERE id = ?""", me, comment.trim(), id);
    Map<String, Object> after = get(id, false);
    audit.record("platform", "AccessRequest", id.toString(), "REJECT", snapshot(before), snapshot(after), comment,
        null);
    notifications.notifyUser((String) before.get("requestedBy"), "SECURITY", "Demande d’accès refusée",
        before.get("username") + " / " + before.get("roleCode") + " : " + comment, "/admin/access-requests");
    return after;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID id) {
    access.require("platform:accessrequest:read");
    return get(id, true);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(String status, String username, int page, int size) {
    access.require("platform:accessrequest:read");
    int limit = Math.min(Math.max(1, size), 500);
    String where = " WHERE (CAST(? AS VARCHAR) IS NULL OR status = ?) AND (CAST(? AS VARCHAR) IS NULL OR username = ?)";
    Long total = jdbc.queryForObject("SELECT count(*) FROM platform.access_request" + where, Long.class,
        status, status, username, username);
    List<Map<String, Object>> rows = jdbc.queryForList(SELECT + where
        + " ORDER BY requested_at DESC, id LIMIT ? OFFSET ?", status, status, username, username, limit,
        (long) Math.max(0, page) * limit);
    long count = total == null ? 0 : total;
    return new PageResponse<>(rows, Math.max(0, page), limit, count, (int) ((count + limit - 1) / limit));
  }

  /** Daily closing of the assignments past their end date (traced, user and security notified). */
  @Scheduled(cron = "${erp.security.access-expiry-cron:0 5 0 * * *}")
  @SchedulerLock(name = "access-expiry", lockAtMostFor = "PT30M")
  public void expireScheduled() {
    expire(LocalDate.now());
  }

  /** Closes every active assignment whose end date is before {@code asOf}; returns the closed assignments. */
  public List<Map<String, Object>> expire(LocalDate asOf) {
    List<Map<String, Object>> due = jdbc.queryForList("""
        SELECT a.id, u.username, r.code AS role, a.valid_to AS "validTo"
          FROM platform.role_assignment a
          JOIN platform.user_account u ON u.id = a.user_id
          JOIN platform.app_role r ON r.id = a.role_id
         WHERE NOT a.revoked AND a.expired_at IS NULL AND a.valid_to IS NOT NULL AND a.valid_to < ?
         ORDER BY a.valid_to, a.id""", Date.valueOf(asOf));
    List<Map<String, Object>> closed = new ArrayList<>();
    for (Map<String, Object> row : due) {
      if (jdbc.update("UPDATE platform.role_assignment SET expired_at = now() WHERE id = ? AND expired_at IS NULL",
          row.get("id")) == 1) {
        audit.record("platform", "RoleAssignment", row.get("id").toString(), "EXPIRE",
            Map.of("user", row.get("username"), "role", row.get("role"), "active", true),
            Map.of("user", row.get("username"), "role", row.get("role"), "active", false,
                "validTo", String.valueOf(row.get("validTo"))), "Fin de validité atteinte", null);
        notifications.notifyUser((String) row.get("username"), "SECURITY", "Accès expiré",
            row.get("role") + " (fin de validité " + row.get("validTo") + ")", "/");
        closed.add(row);
      }
    }
    if (!closed.isEmpty()) {
      notifications.notifyRole("SECURITY_ADMIN", "SECURITY", "Accès expirés", closed.size() + " affectation(s) closes",
          "/admin/users");
    }
    return closed;
  }

  private Map<String, Object> pending(UUID id) {
    Map<String, Object> row = get(id, false);
    if (!"PENDING".equals(row.get("status"))) {
      throw Errors.conflict("ACCESS_REQUEST_NOT_PENDING", row.get("status"));
    }
    return row;
  }

  private Map<String, Object> get(UUID id, boolean withHistory) {
    List<Map<String, Object>> rows = jdbc.queryForList(SELECT + " WHERE id = ?", id);
    if (rows.isEmpty()) {
      throw Errors.notFound("AccessRequest", id);
    }
    Map<String, Object> row = new LinkedHashMap<>(rows.get(0));
    if (withHistory) {
      row.put("history", audit.history("platform", "AccessRequest", id.toString()));
    }
    return row;
  }

  private static Map<String, Object> snapshot(Map<String, Object> row) {
    Map<String, Object> s = new LinkedHashMap<>();
    for (String k : List.of("username", "roleCode", "scopeType", "scopeValue", "validFrom", "validTo", "status",
        "decidedBy", "assignmentId")) {
      s.put(k, String.valueOf(row.get(k)));
    }
    return s;
  }
}
