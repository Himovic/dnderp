package dz.dnd.erp.maintenance.internal;

import static dz.dnd.erp.platform.api.KpiSupport.args;

import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiSupport;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Maintenance indicators (Annexe H, SCE-039): % preventive done by its due date, MTTR, MTBF, availability (corrective
 * work orders with downtime) and costs per equipment.
 */
@Component
class MaintenanceKpis implements KpiProvider {

  private final JdbcTemplate jdbc;

  MaintenanceKpis(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<Definition> definitions() {
    List<String> eq = List.of("EQUIPMENT");
    return List.of(
        new Definition("MNT_PREVENTIVE_ON_TIME", "MAINTENANCE", Unit.PERCENT, true, new BigDecimal("90"),
            new BigDecimal("80"), eq, false, "Préventif réalisé à l'échéance", "Preventive done on time",
            "الصيانة الوقائية المنجزة في الموعد"),
        new Definition("MNT_MTTR", "MAINTENANCE", Unit.HOURS, false, new BigDecimal("4"), new BigDecimal("8"), eq,
            false, "MTTR (temps moyen de réparation)", "MTTR (mean time to repair)", "متوسط زمن الإصلاح"),
        new Definition("MNT_MTBF", "MAINTENANCE", Unit.HOURS, true, new BigDecimal("500"), new BigDecimal("200"), eq,
            false, "MTBF (temps moyen entre pannes)", "MTBF (mean time between failures)", "متوسط الزمن بين الأعطال"),
        new Definition("MNT_AVAILABILITY", "MAINTENANCE", Unit.PERCENT, true, new BigDecimal("97"),
            new BigDecimal("93"), eq, false, "Disponibilité des équipements", "Equipment availability", "إتاحة "
                + "المعدات"),
        new Definition("MNT_COST", "MAINTENANCE", Unit.AMOUNT, false, null, null, eq, false, "Coût de maintenance",
            "Maintenance cost", "تكلفة الصيانة"));
  }

  private static final String FAILURES = " FROM maintenance.workorder w JOIN maintenance.equipment e ON e.id = "
      + "w.equipment_id WHERE w.company_id = ? AND w.kind = 'CORRECTIVE' AND w.status <> 'CANCELLED' AND "
      + "w.downtime_start IS NOT NULL AND w.downtime_start >= ? AND w.downtime_start < ?";
  private static final String DOWN = "extract(epoch FROM (coalesce(w.downtime_end, now()) - w.downtime_start)) / 3600";
  private static final String PREVENTIVE = " FROM maintenance.workorder w JOIN maintenance.equipment e ON e.id = "
      + "w.equipment_id WHERE w.company_id = ? AND w.kind = 'PREVENTIVE' AND w.status <> 'CANCELLED' AND w.due_date "
      + ">= ? AND w.due_date <= ?";
  private static final String ON_TIME = "w.accepted_at IS NOT NULL AND CAST(w.accepted_at AS DATE) <= w.due_date";
  private static final String COSTS = " FROM maintenance.workorder w JOIN maintenance.equipment e ON e.id = "
      + "w.equipment_id WHERE w.company_id = ? AND w.status IN ('ACCEPTED', 'CLOSED') AND w.submitted_at >= ? AND "
      + "w.submitted_at < ?";

  private static String eq(Query q) {
    return q.filteredOn("EQUIPMENT") ? " AND e.code = ?" : "";
  }

  private static Object[] ts(Query q) {
    return args(q.companyId(), KpiSupport.start(q), KpiSupport.end(q), q.filteredOn("EQUIPMENT")
        ? new Object[] {q.dimensionValue()} : new Object[0]);
  }

  private static Object[] dates(Query q) {
    return args(q.companyId(), q.from(), q.to(), q.filteredOn("EQUIPMENT") ? new Object[] {q.dimensionValue()}
        : new Object[0]);
  }

  private static BigDecimal hours(Query q) {
    return BigDecimal.valueOf(Duration.between(q.from().atStartOfDay(), q.to().plusDays(1).atStartOfDay()).toHours());
  }

  /** Number of equipments concerned (MTBF and availability are per equipment). */
  private long equipments(Query q) {
    return jdbc.queryForObject("SELECT count(*) FROM maintenance.equipment e WHERE e.company_id = ? AND e.kind IN "
        + "('EQUIPMENT', 'COMPONENT')" + eq(q), Long.class, q.filteredOn("EQUIPMENT") ? new Object[] {q.companyId(),
        q.dimensionValue()} : new Object[] {q.companyId()});
  }

  @Override
  public BigDecimal value(String code, Query q) {
    switch (code) {
      case "MNT_PREVENTIVE_ON_TIME" -> {
        Map<String, Object> r = jdbc.queryForMap("SELECT count(*) AS n, count(*) FILTER (WHERE " + ON_TIME + ") AS ok"
            + PREVENTIVE + eq(q), dates(q));
        return KpiSupport.pct(KpiSupport.decimal(r.get("ok")), KpiSupport.decimal(r.get("n")));
      }
      case "MNT_COST" -> {
        return jdbc.queryForObject("SELECT coalesce(sum(w.total_cost), 0)" + COSTS + eq(q), BigDecimal.class, ts(q));
      }
      default -> {
        Map<String, Object> r = jdbc.queryForMap("SELECT count(*) AS failures, coalesce(sum(" + DOWN + "), 0) AS down"
            + FAILURES + eq(q), ts(q));
        long failures = ((Number) r.get("failures")).longValue();
        BigDecimal down = KpiSupport.decimal(r.get("down"));
        BigDecimal capacity = hours(q).multiply(BigDecimal.valueOf(equipments(q)));
        return switch (code) {
          case "MNT_MTTR" -> failures == 0 ? null : down.divide(BigDecimal.valueOf(failures), 2, RoundingMode.HALF_UP);
          case "MNT_MTBF" -> failures == 0 ? null : capacity.subtract(down).divide(BigDecimal.valueOf(failures), 2,
              RoundingMode.HALF_UP);
          case "MNT_AVAILABILITY" -> KpiSupport.pct(capacity.subtract(down), capacity);
          default -> null;
        };
      }
    }
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    String label = "e.code || ' — ' || e.name";
    return switch (code) {
      case "MNT_PREVENTIVE_ON_TIME" -> KpiSupport.points(jdbc, "SELECT e.code AS k, " + label + " AS l, round(count(*) "
          + "FILTER (WHERE " + ON_TIME + ") * 100.0 / count(*), 2) AS v" + PREVENTIVE + eq(q) + " GROUP BY e.code, "
          + "e.name ORDER BY 3", null, dates(q));
      case "MNT_COST" -> KpiSupport.points(jdbc, "SELECT e.code AS k, " + label + " AS l, sum(w.total_cost) AS v"
          + COSTS + eq(q) + " GROUP BY e.code, e.name ORDER BY 3 DESC", null, ts(q));
      case "MNT_MTTR" -> KpiSupport.points(jdbc, "SELECT e.code AS k, " + label + " AS l, round(sum(" + DOWN + ") / "
          + "count(*), 2) AS v" + FAILURES + eq(q) + " GROUP BY e.code, e.name ORDER BY 3 DESC", null, ts(q));
      case "MNT_MTBF", "MNT_AVAILABILITY" -> {
        BigDecimal h = hours(q);
        String v = "MNT_MTBF".equals(code) ? "round((" + h + " - sum(" + DOWN + ")) / count(*), 2)"
            : "round((" + h + " - sum(" + DOWN + ")) * 100 / " + h + ", 2)";
        yield KpiSupport.points(jdbc, "SELECT e.code AS k, " + label + " AS l, " + v + " AS v" + FAILURES + eq(q)
            + " GROUP BY e.code, e.name ORDER BY 3", null, ts(q));
      }
      default -> List.of();
    };
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    return switch (code) {
      case "MNT_PREVENTIVE_ON_TIME" -> KpiSupport.page(jdbc, "SELECT w.number, e.code AS equipment, w.due_date, "
          + "w.accepted_at, w.status, " + ON_TIME + " AS on_time, '/maintenance/workorders/' || w.id AS link",
          PREVENTIVE + eq(q), "w.due_date DESC", page, size, dates(q));
      case "MNT_COST" -> KpiSupport.page(jdbc, "SELECT w.number, e.code AS equipment, w.kind, w.labour_cost, "
          + "w.parts_cost, w.external_cost, w.total_cost, w.submitted_at, '/maintenance/workorders/' || w.id AS link",
          COSTS + eq(q), "w.total_cost DESC", page, size, ts(q));
      default -> KpiSupport.page(jdbc, "SELECT w.number, e.code AS equipment, w.downtime_start, w.downtime_end, "
          + "round(" + DOWN + ", 2) AS downtime_hours, w.status, '/maintenance/workorders/' || w.id AS link",
          FAILURES + eq(q), "w.downtime_start DESC", page, size, ts(q));
    };
  }
}
