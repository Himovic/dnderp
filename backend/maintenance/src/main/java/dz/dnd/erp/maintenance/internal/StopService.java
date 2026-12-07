package dz.dnd.erp.maintenance.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Equipment stops (MAI-123). A planned stop (cause from the parameter list {@code maintenance.stop-causes}) is
 * requested by maintenance and approved by production, never by its requester (SoD {@code MNT_STOP_APPROVAL}); two
 * stops of the same equipment cannot overlap; it starts only once approved (the equipment goes down) and its end puts
 * the equipment back in service unless a breakdown is still open. Unplanned stops are the downtime of corrective work
 * orders; the stop register merges both with their real durations, per equipment and cause.
 */
@Service
@Transactional
public class StopService {

  public record StopCommand(UUID equipmentId, String cause, String description, OffsetDateTime plannedStart,
      OffsetDateTime plannedEnd, UUID workorderId) {
  }

  private final JdbcTemplate jdbc;
  private final EquipmentService equipment;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final Notifications notifications;

  StopService(JdbcTemplate jdbc, EquipmentService equipment, AccessControl access, SegregationOfDuties sod,
      Parameters parameters, NumberingService numbering, AuditTrail audit, Notifications notifications) {
    this.jdbc = jdbc;
    this.equipment = equipment;
    this.access = access;
    this.sod = sod;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.notifications = notifications;
  }

  private Map<String, Object> lock(UUID stopId) {
    return jdbc.queryForList("SELECT * FROM maintenance.stop WHERE id = ? FOR UPDATE", stopId).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "stop", stopId));
  }

  private static void requireStatus(Map<String, Object> s, String... statuses) {
    if (!List.of(statuses).contains(s.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "MNT_STATUS_INVALID", s.get("number"), s.get("status"));
    }
  }

  public UUID plan(UUID companyId, StopCommand c) {
    access.require("maintenance:stop:create");
    if (c.description() == null || c.description().trim().length() < 10 || c.plannedStart() == null
        || c.plannedEnd() == null || !c.plannedEnd().isAfter(c.plannedStart())) {
      throw new BusinessException("MNT_STOP_INVALID");
    }
    List<String> causes = Arrays.stream(parameters.string("maintenance.stop-causes", companyId,
        "PREVENTIVE,REGULATORY_INSPECTION,CLEANING,PROJECT,SEASONAL,UTILITIES").split(",")).map(String::trim).toList();
    if (!causes.contains(c.cause())) {
      throw new BusinessException("MNT_STOP_CAUSE_UNKNOWN", c.cause(), String.join(", ", causes));
    }
    Map<String, Object> e = equipment.row("equipment", c.equipmentId());
    if (!companyId.equals(e.get("company_id"))) {
      throw new BusinessException("MNT_STOP_INVALID");
    }
    if (c.workorderId() != null && !companyId.equals(equipment.row("workorder", c.workorderId()).get("company_id"))) {
      throw new BusinessException("MNT_STOP_INVALID");
    }
    jdbc.queryForList("SELECT id FROM maintenance.equipment WHERE id = ? FOR UPDATE", c.equipmentId());
    List<String> overlapping = jdbc.queryForList("SELECT number FROM maintenance.stop WHERE equipment_id = ? AND "
        + "status NOT IN ('CANCELLED', 'ENDED') AND planned_start < ? AND planned_end > ?", String.class,
        c.equipmentId(), Timestamp.from(c.plannedEnd().toInstant()), Timestamp.from(c.plannedStart().toInstant()));
    if (!overlapping.isEmpty()) {
      throw new BusinessException(HttpStatus.CONFLICT, "MNT_STOP_OVERLAP", e.get("code"), overlapping.get(0));
    }
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "MAINTENANCE_STOP", LocalDate.now());
    jdbc.update("INSERT INTO maintenance.stop (id, company_id, number, equipment_id, workorder_id, cause, description, "
        + "planned_start, planned_end, requested_by, requested_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())", id,
        companyId, number, c.equipmentId(), c.workorderId(), c.cause(), c.description(),
        Timestamp.from(c.plannedStart().toInstant()), Timestamp.from(c.plannedEnd().toInstant()), equipment.me());
    audit.record("maintenance", "Stop", number, "CREATE", null, Map.of("equipment", e.get("code"), "cause", c.cause(),
        "start", c.plannedStart().toString(), "end", c.plannedEnd().toString()), c.description(), companyId);
    notifications.notifyRole("PRODUCTION_LEAD", "MAINTENANCE", "Arrêt programmé " + number + " à approuver — "
        + e.get("code"), c.description(), "/maintenance/stops");
    return id;
  }

  /** Approval by production, never by the requester. */
  public Map<String, Object> approve(UUID stopId) {
    access.require("maintenance:stop:validate");
    Map<String, Object> s = lock(stopId);
    requireStatus(s, "REQUESTED");
    sod.assertDistinct("MNT_STOP_APPROVAL", (String) s.get("requested_by"), equipment.me());
    jdbc.update("UPDATE maintenance.stop SET status = 'APPROVED', approved_by = ?, approved_at = now(), version = "
        + "version + 1 WHERE id = ?", equipment.me(), stopId);
    audit.record("maintenance", "Stop", (String) s.get("number"), "APPROVE", Map.of("status", "REQUESTED"),
        Map.of("status", "APPROVED"), null, (UUID) s.get("company_id"));
    return get(stopId);
  }

  public Map<String, Object> start(UUID stopId) {
    access.require("maintenance:stop:update");
    Map<String, Object> s = lock(stopId);
    if ("REQUESTED".equals(s.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "MNT_STOP_NOT_APPROVED", s.get("number"));
    }
    requireStatus(s, "APPROVED");
    jdbc.update("UPDATE maintenance.stop SET status = 'IN_PROGRESS', actual_start = now(), started_by = ?, version = "
        + "version + 1 WHERE id = ?", equipment.me(), stopId);
    jdbc.update("UPDATE maintenance.equipment SET status = 'DOWN', down_since = coalesce(down_since, now()) WHERE id = "
        + "?", s.get("equipment_id"));
    audit.record("maintenance", "Stop", (String) s.get("number"), "START", Map.of("status", "APPROVED"),
        Map.of("status", "IN_PROGRESS"), null, (UUID) s.get("company_id"));
    return get(stopId);
  }

  /** End of the stop: the equipment is back in service unless a breakdown (corrective downtime) is still open. */
  public Map<String, Object> end(UUID stopId, String comment) {
    access.require("maintenance:stop:update");
    Map<String, Object> s = lock(stopId);
    requireStatus(s, "IN_PROGRESS");
    jdbc.update("UPDATE maintenance.stop SET status = 'ENDED', actual_end = now(), ended_by = ?, end_comment = ?, "
        + "version = version + 1 WHERE id = ?", equipment.me(), comment, stopId);
    Long openBreakdowns = jdbc.queryForObject("SELECT count(*) FROM maintenance.workorder WHERE equipment_id = ? AND "
        + "downtime_start IS NOT NULL AND downtime_end IS NULL AND status NOT IN ('CANCELLED', 'CLOSED')", Long.class,
        s.get("equipment_id"));
    if (openBreakdowns == 0) {
      jdbc.update("UPDATE maintenance.equipment SET status = 'ACTIVE', down_since = NULL WHERE id = ? AND status = "
          + "'DOWN'", s.get("equipment_id"));
    }
    audit.record("maintenance", "Stop", (String) s.get("number"), "END", Map.of("status", "IN_PROGRESS"),
        Map.of("status", "ENDED"), comment, (UUID) s.get("company_id"));
    return get(stopId);
  }

  public Map<String, Object> cancel(UUID stopId, String reason) {
    access.require("maintenance:stop:update");
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("MNT_REASON_REQUIRED");
    }
    Map<String, Object> s = lock(stopId);
    requireStatus(s, "REQUESTED", "APPROVED");
    jdbc.update("UPDATE maintenance.stop SET status = 'CANCELLED', cancelled_by = ?, cancel_reason = ?, version = "
        + "version + 1 WHERE id = ?", equipment.me(), reason, stopId);
    audit.record("maintenance", "Stop", (String) s.get("number"), "CANCEL", Map.of("status", s.get("status")),
        Map.of("status", "CANCELLED"), reason, (UUID) s.get("company_id"));
    return get(stopId);
  }

  // ------------------------------------------------------------------ queries

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID stopId) {
    access.require("maintenance:stop:read");
    Map<String, Object> s = new LinkedHashMap<>(equipment.row("stop", stopId));
    Map<String, Object> e = equipment.row("equipment", (UUID) s.get("equipment_id"));
    s.put("equipment_code", e.get("code"));
    s.put("equipment_name", e.get("name"));
    s.put("equipment_status", e.get("status"));
    return s;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, int page, int size) {
    access.require("maintenance:stop:read");
    int sz = Math.max(size, 1);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM maintenance.stop WHERE company_id = ? AND (CAST(? AS "
        + "VARCHAR) IS NULL OR status = ?)", Long.class, companyId, status, status);
    return new PageResponse<>(jdbc.queryForList("SELECT s.*, e.code AS equipment_code, e.name AS equipment_name FROM "
        + "maintenance.stop s JOIN maintenance.equipment e ON e.id = s.equipment_id WHERE s.company_id = ? AND (CAST(? "
        + "AS VARCHAR) IS NULL OR s.status = ?) ORDER BY s.planned_start DESC, s.number DESC LIMIT ? OFFSET ?",
        companyId, status, status, sz, (long) p * sz), p, sz, total, (int) ((total + sz - 1) / sz));
  }

  /**
   * Stop register over a period (default: current month): planned stops (real or planned times) and unplanned stops
   * (corrective work order downtime), with duration in hours, plus totals per equipment and cause.
   */
  @Transactional(readOnly = true)
  public Map<String, Object> register(UUID companyId, LocalDate from, LocalDate to) {
    access.require("maintenance:stop:read");
    LocalDate f = from == null ? LocalDate.now().withDayOfMonth(1) : from;
    LocalDate t = to == null ? f.plusMonths(1) : to;
    Timestamp fs = Timestamp.from(f.atStartOfDay(ZoneId.systemDefault()).toInstant());
    Timestamp ts = Timestamp.from(t.atStartOfDay(ZoneId.systemDefault()).toInstant());
    List<Map<String, Object>> rows = new ArrayList<>(jdbc.queryForList("SELECT 'PLANNED' AS kind, s.id, s.number, "
        + "e.code AS equipment_code, e.name AS equipment_name, s.cause, s.status, coalesce(s.actual_start, "
        + "s.planned_start) AS start_at, CASE WHEN s.status = 'ENDED' THEN s.actual_end WHEN s.status = 'IN_PROGRESS' "
        + "THEN NULL ELSE s.planned_end END AS end_at, round(CAST(extract(epoch FROM (coalesce(s.actual_end, CASE WHEN "
        + "s.status = 'IN_PROGRESS' THEN now() ELSE s.planned_end END) - coalesce(s.actual_start, s.planned_start))) / "
        + "3600 AS NUMERIC), 2) AS hours, '/maintenance/stops' AS link FROM maintenance.stop s JOIN "
        + "maintenance.equipment e ON e.id = s.equipment_id WHERE s.company_id = ? AND s.status <> 'CANCELLED' AND "
        + "coalesce(s.actual_start, s.planned_start) >= ? AND coalesce(s.actual_start, s.planned_start) < ?",
        companyId, fs, ts));
    rows.addAll(jdbc.queryForList("SELECT 'UNPLANNED' AS kind, w.id, w.number, e.code AS equipment_code, e.name AS "
        + "equipment_name, 'BREAKDOWN' AS cause, w.status, w.downtime_start AS start_at, w.downtime_end AS end_at, "
        + "round(CAST(extract(epoch FROM (coalesce(w.downtime_end, now()) - w.downtime_start)) / 3600 AS NUMERIC), 2) "
        + "AS hours, '/maintenance/workorders/' || w.id AS link FROM maintenance.workorder w "
        + "JOIN maintenance.equipment e ON e.id = w.equipment_id WHERE w.company_id = ? "
        + "AND w.downtime_start IS NOT NULL AND w.status <> 'CANCELLED' AND w.downtime_start >= ? "
        + "AND w.downtime_start < ?", companyId, fs, ts));
    rows.sort((a, b) -> ((Timestamp) b.get("start_at")).compareTo((Timestamp) a.get("start_at")));
    Map<String, BigDecimal> byCause = new LinkedHashMap<>();
    Map<String, BigDecimal> byEquipment = new LinkedHashMap<>();
    BigDecimal planned = BigDecimal.ZERO;
    BigDecimal unplanned = BigDecimal.ZERO;
    for (Map<String, Object> r : rows) {
      BigDecimal h = (BigDecimal) r.get("hours");
      byCause.merge((String) r.get("cause"), h, BigDecimal::add);
      byEquipment.merge((String) r.get("equipment_code"), h, BigDecimal::add);
      if ("PLANNED".equals(r.get("kind"))) {
        planned = planned.add(h);
      } else {
        unplanned = unplanned.add(h);
      }
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("from", f);
    out.put("to", t);
    out.put("stops", rows);
    out.put("plannedHours", planned.setScale(2, RoundingMode.HALF_UP));
    out.put("unplannedHours", unplanned.setScale(2, RoundingMode.HALF_UP));
    out.put("byCause", byCause);
    out.put("byEquipment", byEquipment);
    return out;
  }
}
