package dz.dnd.erp.quality.internal;

import static dz.dnd.erp.platform.api.KpiSupport.args;

import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiSupport;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Quality indicators (Annexe H): number and cost of non-conformities, lot release lead time. */
@Component
class QualityKpis implements KpiProvider {

  private final JdbcTemplate jdbc;

  QualityKpis(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<Definition> definitions() {
    List<String> dims = List.of("SEVERITY", "SOURCE");
    return List.of(
        new Definition("QUA_NC_COUNT", "QUALITY", Unit.COUNT, false, new BigDecimal("10"), new BigDecimal("20"), dims,
            false, "Non-conformités déclarées", "Declared non-conformities", "حالات عدم المطابقة المصرح بها"),
        new Definition("QUA_NC_COST", "QUALITY", Unit.AMOUNT, false, null, null, dims, false,
            "Coût des non-conformités", "Cost of non-conformities", "تكلفة عدم المطابقة"),
        new Definition("QUA_RELEASE_DAYS", "QUALITY", Unit.DAYS, false, new BigDecimal("2"), new BigDecimal("4"),
            List.of("ORIGIN"), false, "Délai de libération des lots", "Lot release lead time", "مدة الإفراج عن الحصص"));
  }

  private static final String NC = " FROM quality.nonconformity n WHERE n.company_id = ? AND n.declared_at >= ? AND "
      + "n.declared_at < ?";
  private static final String COST = "coalesce(n.scrap_value, n.value_estimate, 0)";
  private static final String RELEASES = " FROM quality.inspection i WHERE i.company_id = ? AND i.decided_at >= ? AND "
      + "i.decided_at < ? AND i.status IN ('ACCEPTED', 'REJECTED', 'DEROGATION')";
  private static final String DAYS = "extract(epoch FROM (i.decided_at - i.created_at)) / 86400";

  private static String filter(Query q) {
    if (q.filteredOn("SEVERITY")) {
      return " AND n.severity = ?";
    }
    if (q.filteredOn("SOURCE")) {
      return " AND n.source = ?";
    }
    return q.filteredOn("ORIGIN") ? " AND i.origin = ?" : "";
  }

  private static Object[] a(Query q) {
    return args(q.companyId(), KpiSupport.start(q), KpiSupport.end(q), q.filtered() && List.of("SEVERITY", "SOURCE",
        "ORIGIN").contains(q.dimension()) ? new Object[] {q.dimensionValue()} : new Object[0]);
  }

  @Override
  public BigDecimal value(String code, Query q) {
    return switch (code) {
      case "QUA_NC_COUNT" -> jdbc.queryForObject("SELECT count(*)" + NC + filter(q), BigDecimal.class, a(q));
      case "QUA_NC_COST" -> jdbc.queryForObject("SELECT coalesce(sum(" + COST + "), 0)" + NC + filter(q),
          BigDecimal.class, a(q));
      case "QUA_RELEASE_DAYS" -> jdbc.queryForObject("SELECT round(avg(" + DAYS + "), 2)" + RELEASES + filter(q),
          BigDecimal.class, a(q));
      default -> null;
    };
  }

  @Override
  public List<Point> breakdown(String code, String dimension, Query q) {
    return switch (code) {
      case "QUA_NC_COUNT", "QUA_NC_COST" -> KpiSupport.points(jdbc, "SELECT " + ("SOURCE".equals(dimension)
          ? "n.source" : "n.severity") + " AS k, " + ("QUA_NC_COUNT".equals(code) ? "count(*)" : "sum(" + COST + ")")
          + " AS v" + NC + filter(q) + " GROUP BY 1 ORDER BY 2 DESC", null, a(q));
      case "QUA_RELEASE_DAYS" -> KpiSupport.points(jdbc, "SELECT i.origin AS k, round(avg(" + DAYS + "), 2) AS v"
          + RELEASES + filter(q) + " GROUP BY 1 ORDER BY 2 DESC", null, a(q));
      default -> List.of();
    };
  }

  @Override
  public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
    if ("QUA_RELEASE_DAYS".equals(code)) {
      return KpiSupport.page(jdbc, "SELECT i.number, i.lot_number, i.origin, i.status, i.created_at, i.decided_at, "
          + "round(" + DAYS + ", 2) AS days, '/quality/inspections/' || i.id AS link", RELEASES + filter(q),
          "i.decided_at DESC", page, size, a(q));
    }
    return KpiSupport.page(jdbc, "SELECT n.number, n.title, n.source, n.severity, n.status, n.lot_number, "
        + COST + " AS cost, n.declared_at, '/quality/nonconformities/' || n.id AS link", NC + filter(q),
        "n.declared_at DESC", page, size, a(q));
  }
}
