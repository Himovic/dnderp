package dz.dnd.erp.platform.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.jdbc.core.JdbcTemplate;

/** Helpers of the {@link KpiProvider} implementations (SQL on the module's own tables). */
public final class KpiSupport {

  private KpiSupport() {
  }

  /** Start of the first day of the query (inclusive). */
  public static Timestamp start(KpiProvider.Query q) {
    return Timestamp.valueOf(q.from().atStartOfDay());
  }

  /** Start of the day after the last day of the query (exclusive). */
  public static Timestamp end(KpiProvider.Query q) {
    return Timestamp.valueOf(q.to().plusDays(1).atStartOfDay());
  }

  public static LocalDate dayAfter(KpiProvider.Query q) {
    return q.to().plusDays(1);
  }

  /** numerator × 100 / denominator, 2 decimals; null when the denominator is zero or missing. */
  public static BigDecimal pct(BigDecimal numerator, BigDecimal denominator) {
    if (numerator == null || denominator == null || denominator.signum() == 0) {
      return null;
    }
    return numerator.multiply(BigDecimal.valueOf(100)).divide(denominator, 2, RoundingMode.HALF_UP);
  }

  public static BigDecimal ratio(BigDecimal numerator, BigDecimal denominator) {
    if (numerator == null || denominator == null || denominator.signum() == 0) {
      return null;
    }
    return numerator.divide(denominator, 4, RoundingMode.HALF_UP);
  }

  public static BigDecimal decimal(Object o) {
    return o == null ? null : o instanceof BigDecimal b ? b : new BigDecimal(o.toString());
  }

  /** Concatenates SQL arguments. */
  public static Object[] args(Object... parts) {
    List<Object> out = new ArrayList<>();
    for (Object p : parts) {
      if (p instanceof Object[] a) {
        out.addAll(Arrays.asList(a));
      } else {
        out.add(p);
      }
    }
    return out.toArray();
  }

  /**
   * Points of a breakdown query returning columns {@code k} (key), {@code l} (label) and {@code v} (value), with an
   * optional label resolver for keys that are ids of another module (items, partners…).
   */
  public static List<KpiProvider.Point> points(JdbcTemplate jdbc, String sql, Function<String, String> label,
      Object... args) {
    return jdbc.queryForList(sql, args).stream().map(r -> {
      String key = r.get("k") == null ? "" : r.get("k").toString();
      String l = r.get("l") == null ? key : r.get("l").toString();
      return new KpiProvider.Point(key, label == null ? l : label.apply(key), decimal(r.get("v")));
    }).toList();
  }

  /** Paginated rows: {@code select} and {@code from} (FROM … WHERE …) share the same arguments. */
  public static PageResponse<Map<String, Object>> page(JdbcTemplate jdbc, String select, String from, String orderBy,
      int page, int size, Object... args) {
    long total = jdbc.queryForObject("SELECT count(*) " + from, Long.class, args);
    List<Map<String, Object>> rows = jdbc.queryForList(select + " " + from + " ORDER BY " + orderBy + " LIMIT ? "
        + "OFFSET ?",
        args(args, size, (long) page * size));
    return new PageResponse<>(rows, page, size, total, (int) ((total + size - 1) / size));
  }
}
