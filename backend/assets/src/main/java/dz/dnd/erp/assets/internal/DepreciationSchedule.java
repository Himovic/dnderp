package dz.dnd.erp.assets.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Monthly depreciation schedule. Linear: prorata temporis (days) on the first month, remainder on the
 * last one. Declining (SCF / Algerian tax rules): annual rate = coefficient / useful life in years,
 * applied to the opening net book value of each fiscal year from the first day of the in-service month,
 * switching to linear on the remaining life when it becomes higher.
 */
final class DepreciationSchedule {

  record Line(LocalDate periodEnd, BigDecimal amount, BigDecimal accumulated, BigDecimal netBookValue) {
  }

  private static final BigDecimal TWELVE = BigDecimal.valueOf(12);

  private DepreciationSchedule() {
  }

  static List<Line> compute(String method, BigDecimal cost, BigDecimal residual, int lifeMonths,
      BigDecimal coefficient, LocalDate inService) {
    BigDecimal base = cost.subtract(residual == null ? BigDecimal.ZERO : residual);
    if ("NONE".equals(method) || lifeMonths <= 0 || base.signum() <= 0) {
      return List.of();
    }
    List<BigDecimal> amounts = "DECLINING".equals(method) ? declining(base, lifeMonths, coefficient, inService)
        : linear(base, lifeMonths, inService);
    List<Line> lines = new ArrayList<>();
    BigDecimal accumulated = BigDecimal.ZERO;
    LocalDate month = inService.withDayOfMonth(1);
    for (BigDecimal amount : amounts) {
      accumulated = accumulated.add(amount);
      LocalDate end = month.withDayOfMonth(month.lengthOfMonth());
      lines.add(new Line(end, amount, accumulated, cost.subtract(accumulated)));
      month = month.plusMonths(1);
    }
    return lines;
  }

  static List<BigDecimal> linear(BigDecimal base, int lifeMonths, LocalDate inService) {
    BigDecimal monthly = base.divide(BigDecimal.valueOf(lifeMonths), 10, RoundingMode.HALF_UP);
    long days = ChronoUnit.DAYS.between(inService, inService.withDayOfMonth(inService.lengthOfMonth())) + 1;
    BigDecimal first = monthly.multiply(BigDecimal.valueOf(days))
        .divide(BigDecimal.valueOf(inService.lengthOfMonth()), 2, RoundingMode.HALF_UP);
    List<BigDecimal> out = new ArrayList<>();
    BigDecimal accumulated = BigDecimal.ZERO;
    BigDecimal rounded = monthly.setScale(2, RoundingMode.HALF_UP);
    for (int i = 0; accumulated.compareTo(base) < 0; i++) {
      BigDecimal amount = i == 0 ? first : rounded;
      if (accumulated.add(amount).compareTo(base) > 0 || i >= lifeMonths) {
        amount = base.subtract(accumulated);
      }
      out.add(amount);
      accumulated = accumulated.add(amount);
    }
    return out;
  }

  /** Declining schedule aligned on the calendar year of the in-service month. */
  static List<BigDecimal> declining(BigDecimal base, int lifeMonths, BigDecimal coefficient, LocalDate inService) {
    BigDecimal rate = coefficient.multiply(TWELVE).divide(BigDecimal.valueOf(lifeMonths), 10, RoundingMode.HALF_UP);
    List<BigDecimal> out = new ArrayList<>();
    BigDecimal nbv = base;
    int remaining = lifeMonths;
    int month = inService.getMonthValue();
    while (remaining > 0 && nbv.signum() > 0) {
      int monthsThisYear = Math.min(13 - month, remaining);
      BigDecimal share = BigDecimal.valueOf(monthsThisYear);
      BigDecimal decl = nbv.multiply(rate).multiply(share).divide(TWELVE, 2, RoundingMode.HALF_UP);
      BigDecimal lin = nbv.multiply(share).divide(BigDecimal.valueOf(remaining), 2, RoundingMode.HALF_UP);
      BigDecimal year = remaining == monthsThisYear ? nbv : decl.max(lin).min(nbv);
      BigDecimal monthly = year.divide(share, 2, RoundingMode.HALF_UP);
      BigDecimal spread = BigDecimal.ZERO;
      for (int i = 0; i < monthsThisYear; i++) {
        BigDecimal amount = i == monthsThisYear - 1 ? year.subtract(spread) : monthly;
        out.add(amount);
        spread = spread.add(amount);
      }
      nbv = nbv.subtract(year);
      remaining -= monthsThisYear;
      month = 1;
    }
    return out;
  }
}
