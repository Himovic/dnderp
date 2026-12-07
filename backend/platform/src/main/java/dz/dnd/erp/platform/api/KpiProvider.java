package dz.dnd.erp.platform.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * SPI of the BI module: a business module publishes its indicators and computes them on its own tables. Calls run
 * without a user context (scheduled snapshots): implementations must not call {@link AccessControl}; the BI module
 * checks the dashboard, confidentiality and export rights.
 */
public interface KpiProvider {

  /** Units of a KPI value. */
  enum Unit { AMOUNT, PERCENT, DAYS, HOURS, COUNT, KG, RATIO }

  /**
   * Default definition of a KPI (copied once per company into the BI parameters, then administered there).
   *
   * @param higherIsBetter direction used to compare the value with the thresholds
   * @param warn vigilance threshold (null: none)
   * @param alert alert threshold (null: none)
   * @param dimensions drill-down dimensions supported by {@link #breakdown}
   * @param confidential reserved to the confidential-read permission (payroll…)
   */
  record Definition(String code, String domain, Unit unit, boolean higherIsBetter, BigDecimal warn, BigDecimal alert,
      List<String> dimensions, boolean confidential, String labelFr, String labelEn, String labelAr) {
  }

  /**
   * Query of a KPI: company, inclusive period and an optional dimension filter (drill-down from a breakdown bar).
   */
  record Query(UUID companyId, LocalDate from, LocalDate to, String dimension, String dimensionValue) {

    public Query {
      if (from == null || to == null || to.isBefore(from)) {
        throw new BusinessException("BI_PERIOD_INVALID");
      }
    }

    public boolean filtered() {
      return dimension != null && dimensionValue != null && !dimensionValue.isBlank();
    }

    public boolean filteredOn(String dim) {
      return filtered() && dim.equals(dimension);
    }
  }

  /** One bar of a breakdown: technical key (used as a filter), label, value. */
  record Point(String key, String label, BigDecimal value) {
  }

  List<Definition> definitions();

  /** Value of the KPI over the period (null when not computable, e.g. no denominator). */
  BigDecimal value(String code, Query query);

  /** Values by dimension, highest first. */
  default List<Point> breakdown(String code, String dimension, Query query) {
    return List.of();
  }

  /** Source rows of the value (documents), paginated; a {@code link} column opens the document in the UI. */
  default PageResponse<Map<String, Object>> details(String code, Query query, int page, int size) {
    return new PageResponse<>(List.of(), page, size, 0, 0);
  }
}
