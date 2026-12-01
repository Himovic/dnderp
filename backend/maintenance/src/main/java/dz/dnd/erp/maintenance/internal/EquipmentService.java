package dz.dnd.erp.maintenance.internal;

import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Equipment tree (no depth limit), criticality, counters with monotonic readings, and preventive plans by calendar or
 * by counter: due work orders are generated once per due date / due value (SCE-030), automatically by a scheduled job
 * within the parameterised horizon and at once when a counter reading reaches its threshold.
 */
@Service
@Transactional
public class EquipmentService {

  private static final Set<String> KINDS = Set.of("SITE", "LINE", "EQUIPMENT", "COMPONENT");

  public record EquipmentCommand(String code, String name, UUID parentId, String kind, String criticality,
      String costCenter, String locationCode, UUID supplierId, String serialNumber, LocalDate commissionedOn,
      LocalDate warrantyUntil, Boolean permitRequired) {
  }

  public record PlanCommand(String code, String name, UUID equipmentId, String trigger, Integer intervalDays,
      LocalDate firstDueDate, UUID counterId, BigDecimal intervalValue, BigDecimal firstDueValue,
      BigDecimal estimatedHours, String operations, List<PlanPart> parts) {
  }

  public record PlanPart(UUID itemId, BigDecimal qty) {
  }

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final AuditTrail audit;
  private final NumberingService numbering;
  private final Parameters parameters;
  private final CurrentUserProvider users;
  private final LogisticsDirectory logistics;

  EquipmentService(JdbcTemplate jdbc, AccessControl access, AuditTrail audit, NumberingService numbering,
      Parameters parameters, CurrentUserProvider users, LogisticsDirectory logistics) {
    this.jdbc = jdbc;
    this.access = access;
    this.audit = audit;
    this.numbering = numbering;
    this.parameters = parameters;
    this.users = users;
    this.logistics = logistics;
  }

  String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  Map<String, Object> row(String table, UUID id) {
    return jdbc.queryForList("SELECT * FROM maintenance." + table + " WHERE id = ?", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", table, id));
  }

  // ------------------------------------------------------------------ equipment

  public UUID createEquipment(UUID companyId, EquipmentCommand c) {
    access.require("maintenance:equipment:create");
    if (!KINDS.contains(c.kind())) {
      throw new BusinessException("MNT_KIND_INVALID", c.kind());
    }
    if (c.parentId() != null && !companyId.equals(row("equipment", c.parentId()).get("company_id"))) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "equipment", c.parentId());
    }
    UUID location = c.locationCode() == null || c.locationCode().isBlank() ? null
        : logistics.locationByCode(companyId, c.locationCode().trim()).orElseThrow(() -> new BusinessException(
            "MNT_LOCATION_UNKNOWN", c.locationCode())).id();
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO maintenance.equipment (id, company_id, code, name, parent_id, kind, criticality, "
        + "cost_center, location_id, supplier_id, serial_number, commissioned_on, warranty_until, permit_required, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, c.code(),
        c.name(), c.parentId(), c.kind(), c.criticality() == null ? "B" : c.criticality(), c.costCenter(), location,
        c.supplierId(), c.serialNumber(), c.commissionedOn(), c.warrantyUntil(), Boolean.TRUE.equals(
            c.permitRequired()), me(), Timestamp.from(Instant.now()));
    audit.record("maintenance", "Equipment", c.code(), "CREATE", null, Map.of("criticality",
        c.criticality() == null ? "B" : c.criticality(), "parent", String.valueOf(c.parentId())), null, companyId);
    return id;
  }

  /** Change of criticality (history kept in the audit trail). */
  public Map<String, Object> setCriticality(UUID equipmentId, String criticality, String reason) {
    access.require("maintenance:equipment:update");
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Map<String, Object> e = row("equipment", equipmentId);
    jdbc.update("UPDATE maintenance.equipment SET criticality = ?, version = version + 1 WHERE id = ?", criticality,
        equipmentId);
    audit.record("maintenance", "Equipment", (String) e.get("code"), "CRITICALITY", Map.of("criticality",
        e.get("criticality")), Map.of("criticality", criticality), reason, (UUID) e.get("company_id"));
    return equipment(equipmentId);
  }

  /** Whole tree of the company (flat, ordered by path), with the state of each node. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> tree(UUID companyId) {
    access.require("maintenance:equipment:read");
    return jdbc.queryForList("WITH RECURSIVE t AS (SELECT e.*, 0 AS depth, CAST(e.code AS VARCHAR(4000)) AS path FROM "
        + "maintenance.equipment e WHERE e.company_id = ? AND e.parent_id IS NULL UNION ALL SELECT c.*, t.depth + 1, "
        + "CAST(t.path || '/' || c.code AS VARCHAR(4000)) FROM maintenance.equipment c JOIN t ON c.parent_id = t.id) "
        + "SELECT * FROM t ORDER BY path", companyId);
  }

  /** Equipment sheet: counters, plans and full intervention history (diagnosis support, PCI 1). */
  @Transactional(readOnly = true)
  public Map<String, Object> equipment(UUID equipmentId) {
    access.require("maintenance:equipment:read");
    Map<String, Object> e = new LinkedHashMap<>(row("equipment", equipmentId));
    e.put("counters", jdbc.queryForList("SELECT * FROM maintenance.counter WHERE equipment_id = ? ORDER BY code",
        equipmentId));
    e.put("plans", jdbc.queryForList("SELECT * FROM maintenance.preventive_plan WHERE equipment_id = ? ORDER BY code",
        equipmentId));
    e.put("history", history(equipmentId));
    if (e.get("location_id") != null) {
      logistics.location((UUID) e.get("location_id")).ifPresent(l -> e.put("location_code", l.code()));
    }
    return e;
  }

  List<Map<String, Object>> history(UUID equipmentId) {
    return jdbc.queryForList("SELECT id, number, kind, title, status, diagnosis, report, labour_hours, total_cost, "
        + "downtime_start, downtime_end, created_at, accepted_at FROM maintenance.workorder WHERE equipment_id = ? "
        + "ORDER BY created_at DESC", equipmentId);
  }

  // ------------------------------------------------------------------ counters

  public UUID addCounter(UUID equipmentId, String code, String unit) {
    access.require("maintenance:equipment:update");
    row("equipment", equipmentId);
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO maintenance.counter (id, equipment_id, code, unit) VALUES (?, ?, ?, ?)", id,
        equipmentId, code, unit);
    return id;
  }

  /** Counter reading: never lower than the last one; counter plans reaching their threshold generate their OT. */
  public Map<String, Object> read(UUID counterId, BigDecimal value) {
    access.require("maintenance:counter:create");
    Map<String, Object> c = jdbc.queryForList("SELECT * FROM maintenance.counter WHERE id = ? FOR UPDATE", counterId)
        .stream().findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "counter",
            counterId));
    if (value == null || value.compareTo((BigDecimal) c.get("last_value")) < 0) {
      throw new BusinessException("MNT_COUNTER_DECREASING", c.get("code"), c.get("last_value"));
    }
    jdbc.update("INSERT INTO maintenance.counter_reading (id, counter_id, value, read_at, recorded_by) VALUES (?, "
        + "?, ?, "
        + "?, ?)", UUID.randomUUID(), counterId, value, Timestamp.from(Instant.now()), me());
    jdbc.update("UPDATE maintenance.counter SET last_value = ?, last_read_at = now() WHERE id = ?", value, counterId);
    for (Map<String, Object> p : jdbc.queryForList("SELECT * FROM maintenance.preventive_plan WHERE counter_id = ? AND "
        + "active AND trigger_kind = 'COUNTER' AND next_due_value <= ?", counterId, value)) {
      generate(p);
    }
    return row("counter", counterId);
  }

  // ------------------------------------------------------------------ preventive plans

  public UUID createPlan(UUID companyId, PlanCommand c) {
    access.require("maintenance:plan:create");
    if (c.operations() == null || c.operations().trim().length() < 10) {
      throw new BusinessException("MNT_OPERATIONS_REQUIRED");
    }
    boolean calendar = "CALENDAR".equals(c.trigger());
    if (calendar ? c.intervalDays() == null : c.counterId() == null || c.intervalValue() == null) {
      throw new BusinessException("MNT_PLAN_TRIGGER_INVALID", c.trigger());
    }
    BigDecimal firstValue = null;
    if (!calendar) {
      BigDecimal last = (BigDecimal) row("counter", c.counterId()).get("last_value");
      firstValue = c.firstDueValue() != null ? c.firstDueValue() : last.add(c.intervalValue());
    }
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO maintenance.preventive_plan (id, company_id, code, name, equipment_id, trigger_kind, "
        + "interval_days, counter_id, interval_value, next_due_date, next_due_value, estimated_hours, operations, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, c.code(),
        c.name(), c.equipmentId(), c.trigger(), calendar ? c.intervalDays() : null, calendar ? null : c.counterId(),
        calendar ? null : c.intervalValue(), calendar ? (c.firstDueDate() == null ? LocalDate.now().plusDays(
            c.intervalDays()) : c.firstDueDate()) : null, firstValue, c.estimatedHours() == null ? BigDecimal.ONE
            : c.estimatedHours(), c.operations(), me(), Timestamp.from(Instant.now()));
    for (PlanPart p : c.parts() == null ? List.<PlanPart>of() : c.parts()) {
      jdbc.update("INSERT INTO maintenance.plan_part (plan_id, item_id, qty) VALUES (?, ?, ?)", id, p.itemId(),
          p.qty());
    }
    audit.record("maintenance", "PreventivePlan", c.code(), "CREATE", null, Map.of("trigger", c.trigger()),
        c.operations(), companyId);
    return id;
  }

  /** Generates the calendar work orders due within the horizon (idempotent per due date); returns their ids. */
  public List<UUID> generateDue(UUID companyId) {
    access.require("maintenance:plan:update");
    return generateCalendar(companyId);
  }

  private List<UUID> generateCalendar(UUID companyId) {
    int horizon = parameters.integer("maintenance.preventive-horizon-days", companyId, 7);
    List<UUID> created = new ArrayList<>();
    for (Map<String, Object> p : jdbc.queryForList("SELECT * FROM maintenance.preventive_plan WHERE company_id = ? AND "
        + "active AND trigger_kind = 'CALENDAR' AND next_due_date <= "
        + "?", companyId, LocalDate.now().plusDays(horizon))) {
      UUID wo = generate(p);
      if (wo != null) {
        created.add(wo);
      }
    }
    return created;
  }

  /** Scheduled: calendar plans of every company. */
  @Scheduled(cron = "${erp.maintenance.preventive-cron:0 15 5 * * *}")
  public void generateAll() {
    Set<UUID> companies = new HashSet<>(jdbc.queryForList("SELECT DISTINCT company_id FROM "
        + "maintenance.preventive_plan WHERE active", UUID.class));
    companies.forEach(this::generateCalendar);
  }

  /** One work order per due date / value of a plan; the plan moves to its next due date / value. */
  private UUID generate(Map<String, Object> p) {
    boolean calendar = "CALENDAR".equals(p.get("trigger_kind"));
    UUID company = (UUID) p.get("company_id");
    LocalDate dueDate = calendar ? ((java.sql.Date) p.get("next_due_date")).toLocalDate() : LocalDate.now();
    String dueKey = calendar ? dueDate.toString() : ((BigDecimal) p.get("next_due_value")).toPlainString();
    Long exists = jdbc.queryForObject("SELECT count(*) FROM maintenance.workorder WHERE plan_id = ? AND due_key = ?",
        Long.class, p.get("id"), dueKey);
    UUID wo = null;
    if (exists == 0) {
      wo = UUID.randomUUID();
      String number = numbering.next(company, "MAINTENANCE_WO", LocalDate.now());
      Map<String, Object> e = row("equipment", (UUID) p.get("equipment_id"));
      jdbc.update("INSERT INTO maintenance.workorder (id, company_id, number, kind, equipment_id, plan_id, due_key, "
          + "priority, title, planned_date, due_date, created_by, created_at) VALUES (?, ?, ?, 'PREVENTIVE', ?, ?, "
          + "?, ?, "
          + "?, ?, ?, ?, ?)", wo, company, number, p.get("equipment_id"), p.get("id"), dueKey,
          "A".equals(e.get("criticality")) ? 1 : 2, p.get("name") + " — " + e.get("code"), dueDate, dueDate, "system",
          Timestamp.from(Instant.now()));
      for (Map<String, Object> part : jdbc.queryForList("SELECT * FROM maintenance.plan_part WHERE plan_id = ?",
          p.get("id"))) {
        jdbc.update("INSERT INTO maintenance.wo_part (id, workorder_id, item_id, qty_planned) VALUES (?, ?, ?, ?)",
            UUID.randomUUID(), wo, part.get("item_id"), part.get("qty"));
      }
      audit.record("maintenance", "WorkOrder", number, "GENERATE", null, Map.of("plan", p.get("code"), "due", dueKey),
          null, company);
    }
    if (calendar) {
      jdbc.update("UPDATE maintenance.preventive_plan SET next_due_date = next_due_date + interval_days WHERE id = ?",
          p.get("id"));
    } else {
      jdbc.update("UPDATE maintenance.preventive_plan SET next_due_value = next_due_value + interval_value WHERE id "
          + "= ?",
          p.get("id"));
    }
    return wo;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> plans(UUID companyId) {
    access.require("maintenance:plan:read");
    return jdbc.queryForList("SELECT p.*, e.code AS equipment_code, c.code AS counter_code, c.last_value AS "
        + "counter_value FROM maintenance.preventive_plan p JOIN maintenance.equipment e ON e.id = p.equipment_id LEFT "
        + "JOIN maintenance.counter c ON c.id = p.counter_id WHERE p.company_id = ? ORDER BY p.code", companyId);
  }
}
