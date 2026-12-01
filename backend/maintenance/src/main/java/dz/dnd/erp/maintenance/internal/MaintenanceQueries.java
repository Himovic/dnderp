package dz.dnd.erp.maintenance.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Maintenance analysis (PCI 7, SCE-039): MTBF, MTTR and availability per equipment, % preventive done on time, costs
 * per equipment and cost centre (labour, parts, external services), technicians' load against their capacity.
 */
@Service
@Transactional(readOnly = true)
public class MaintenanceQueries {

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final Parameters parameters;

  MaintenanceQueries(JdbcTemplate jdbc, AccessControl access, Parameters parameters) {
    this.jdbc = jdbc;
    this.access = access;
    this.parameters = parameters;
  }

  private static Timestamp ts(LocalDate d) {
    return Timestamp.from(d.atStartOfDay(ZoneId.systemDefault()).toInstant());
  }

  /**
   * Reliability per equipment over the period: failures (corrective work orders with downtime), downtime hours,
   * MTTR = downtime / failures, MTBF = (period hours − downtime) / failures, availability.
   */
  public List<Map<String, Object>> reliability(UUID companyId, LocalDate from, LocalDate to) {
    access.require("maintenance:costing:read");
    LocalDate f = from == null ? LocalDate.now().minusDays(90) : from;
    LocalDate t = (to == null ? LocalDate.now() : to).plusDays(1);
    BigDecimal periodHours = BigDecimal.valueOf(java.time.Duration.between(f.atStartOfDay(), t.atStartOfDay())
        .toHours());
    return jdbc.queryForList("SELECT e.id, e.code, e.name, e.criticality, count(w.id) AS failures, coalesce(sum("
        + "extract(epoch FROM (coalesce(w.downtime_end, now()) - w.downtime_start)) / 3600), 0) AS downtime_hours FROM "
        + "maintenance.equipment e LEFT JOIN maintenance.workorder w ON w.equipment_id = e.id AND w.kind = "
        + "'CORRECTIVE' "
        + "AND w.downtime_start IS NOT NULL AND w.downtime_start >= ? AND w.downtime_start < ? AND w.status <> "
        + "'CANCELLED' WHERE e.company_id = ? AND e.kind IN ('EQUIPMENT', 'COMPONENT') GROUP BY e.id, e.code, e.name, "
        + "e.criticality ORDER BY e.code", ts(f), ts(t), companyId).stream().map(r -> {
          Map<String, Object> m = new LinkedHashMap<>(r);
          long failures = ((Number) r.get("failures")).longValue();
          BigDecimal down = new BigDecimal(r.get("downtime_hours").toString()).setScale(2, RoundingMode.HALF_UP);
          m.put("downtime_hours", down);
          m.put("mttr_hours", failures == 0 ? null : down.divide(BigDecimal.valueOf(failures), 2,
              RoundingMode.HALF_UP));
          m.put("mtbf_hours", failures == 0 ? null : periodHours.subtract(down).divide(BigDecimal.valueOf(failures), 2,
              RoundingMode.HALF_UP));
          m.put("availability_pct", periodHours.signum() == 0 ? null : periodHours.subtract(down).multiply(
              BigDecimal.valueOf(100)).divide(periodHours, 2, RoundingMode.HALF_UP));
          return m;
        }).toList();
  }

  /** Costs per equipment and cost centre over the period (closed or accepted work orders). */
  public List<Map<String, Object>> costs(UUID companyId, LocalDate from, LocalDate to) {
    access.require("maintenance:costing:read");
    LocalDate f = from == null ? LocalDate.now().withDayOfMonth(1) : from;
    LocalDate t = (to == null ? LocalDate.now() : to).plusDays(1);
    return jdbc.queryForList("SELECT e.code, e.name, e.cost_center, count(w.id) AS workorders, count(w.id) FILTER "
        + "(WHERE w.kind = 'PREVENTIVE') AS preventive, coalesce(sum(w.labour_hours), 0) AS hours, coalesce(sum("
        + "w.labour_cost), 0) AS labour, coalesce(sum(w.parts_cost), 0) AS parts, coalesce(sum(w.external_cost), 0) AS "
        + "external, coalesce(sum(w.total_cost), 0) AS total FROM maintenance.workorder w JOIN maintenance.equipment e "
        + "ON e.id = w.equipment_id WHERE w.company_id = ? AND w.status IN ('ACCEPTED', 'CLOSED') AND "
        + "w.submitted_at >= "
        + "? AND w.submitted_at < ? GROUP BY e.code, e.name, e.cost_center ORDER BY total DESC", companyId, ts(f),
        ts(t));
  }

  /** Indicators: % preventive done by its due date, open work orders and requests, equipment down. */
  public Map<String, Object> kpis(UUID companyId, LocalDate from, LocalDate to) {
    access.require("maintenance:workorder:read");
    LocalDate f = from == null ? LocalDate.now().minusDays(30) : from;
    LocalDate t = to == null ? LocalDate.now() : to;
    Map<String, Object> k = new LinkedHashMap<>(jdbc.queryForMap("SELECT count(*) FILTER (WHERE due_date BETWEEN ? AND "
        + "?) AS preventive_due, count(*) FILTER (WHERE due_date BETWEEN ? AND ? AND accepted_at IS NOT NULL AND "
        + "CAST(accepted_at AS DATE) <= due_date) AS preventive_on_time FROM maintenance.workorder WHERE company_id "
        + "= ? "
        + "AND kind = 'PREVENTIVE'", f, t, f, t, companyId));
    long due = ((Number) k.get("preventive_due")).longValue();
    k.put("preventive_on_time_pct", due == 0 ? null : BigDecimal.valueOf(((Number) k.get("preventive_on_time"))
        .longValue() * 100).divide(BigDecimal.valueOf(due), 1, RoundingMode.HALF_UP));
    k.putAll(jdbc.queryForMap("SELECT count(*) FILTER (WHERE status IN ('CREATED', 'RELEASED', 'IN_PROGRESS')) AS "
        + "workorders_open, count(*) FILTER (WHERE status = 'SUBMITTED') AS acceptance_pending, count(*) FILTER (WHERE "
        + "status = 'ACCEPTED') AS closing_pending FROM maintenance.workorder WHERE company_id = ?", companyId));
    k.put("requests_open", jdbc.queryForObject("SELECT count(*) FROM maintenance.request WHERE company_id = ? AND "
        + "status = 'OPEN'", Long.class, companyId));
    k.put("equipment_down", jdbc.queryForObject("SELECT count(*) FROM maintenance.equipment WHERE company_id = ? AND "
        + "status = 'DOWN'", Long.class, companyId));
    return k;
  }

  /** Technicians' planned load per day against their daily capacity (MAI-117). */
  public List<Map<String, Object>> planning(UUID companyId, LocalDate from, LocalDate to) {
    access.require("maintenance:workorder:read");
    LocalDate f = from == null ? LocalDate.now() : from;
    LocalDate t = to == null ? f.plusDays(13) : to;
    BigDecimal capacity = new BigDecimal(parameters.string("maintenance.technician-hours-per-day", companyId, "8"));
    return jdbc.queryForList("SELECT a.technician, a.work_date, sum(a.planned_hours) AS planned, string_agg(w.number, "
        + "', ' ORDER BY w.number) AS workorders FROM maintenance.wo_assignment a JOIN maintenance.workorder w ON "
        + "w.id = "
        + "a.workorder_id WHERE w.company_id = ? AND a.work_date BETWEEN ? AND ? AND w.status NOT IN ('CLOSED', "
        + "'CANCELLED') GROUP BY a.technician, a.work_date ORDER BY a.work_date, a.technician", companyId, f, t)
        .stream().map(r -> {
          Map<String, Object> m = new LinkedHashMap<>(r);
          m.put("capacity", capacity);
          m.put("overloaded", ((BigDecimal) r.get("planned")).compareTo(capacity) > 0);
          return m;
        }).toList();
  }
}
