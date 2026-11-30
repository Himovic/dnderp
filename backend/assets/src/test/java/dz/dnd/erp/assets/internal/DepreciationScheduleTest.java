package dz.dnd.erp.assets.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class DepreciationScheduleTest {

  static BigDecimal sum(List<DepreciationSchedule.Line> lines, int year) {
    return lines.stream().filter(l -> l.periodEnd().getYear() == year).map(DepreciationSchedule.Line::amount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  @Test
  @Requirement(value = {"FIN-011", "EXT-0034"}, partial = true)
  void linearIsProrataTemporisAndFullyDepreciates() {
    List<DepreciationSchedule.Line> lines = DepreciationSchedule.compute("LINEAR", new BigDecimal("120000.00"),
        BigDecimal.ZERO, 60, null, LocalDate.of(2026, 1, 16));
    assertThat(lines.get(0).amount()).isEqualByComparingTo("1032.26");
    assertThat(lines.get(1).amount()).isEqualByComparingTo("2000.00");
    assertThat(lines).hasSize(61);
    assertThat(lines.get(lines.size() - 1).netBookValue()).isEqualByComparingTo("0");
    assertThat(lines.get(lines.size() - 1).accumulated()).isEqualByComparingTo("120000.00");
  }

  @Test
  @Requirement(value = {"FIN-011", "EXT-0034"}, partial = true)
  void decliningUsesTheCoefficientThenSwitchesToLinear() {
    List<DepreciationSchedule.Line> lines = DepreciationSchedule.compute("DECLINING", new BigDecimal("100000.00"),
        BigDecimal.ZERO, 120, new BigDecimal("2.5"), LocalDate.of(2026, 1, 10));
    assertThat(sum(lines, 2026)).isEqualByComparingTo("25000.00");
    assertThat(sum(lines, 2027)).isEqualByComparingTo("18750.00");
    // From the year where linear on the remaining life exceeds declining, equal annuities.
    assertThat(sum(lines, 2034)).isEqualByComparingTo(sum(lines, 2035));
    assertThat(lines).hasSize(120);
    assertThat(lines.get(119).netBookValue()).isEqualByComparingTo("0");

    List<DepreciationSchedule.Line> midYear = DepreciationSchedule.compute("DECLINING", new BigDecimal("100000.00"),
        BigDecimal.ZERO, 120, new BigDecimal("2.5"), LocalDate.of(2026, 7, 1));
    assertThat(sum(midYear, 2026)).isEqualByComparingTo("12500.00");
    assertThat(DepreciationSchedule.compute("NONE", BigDecimal.TEN, BigDecimal.ZERO, 0, null,
        LocalDate.of(2026, 1, 1))).isEmpty();
  }
}
