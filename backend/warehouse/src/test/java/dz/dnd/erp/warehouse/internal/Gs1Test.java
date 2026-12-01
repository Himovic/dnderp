package dz.dnd.erp.warehouse.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class Gs1Test {

  @Test
  void code128PatternsAreWellFormed() {
    assertThat(Gs1.PATTERNS).hasSize(107);
    for (int i = 0; i < 106; i++) {
      assertThat(Gs1.PATTERNS[i].chars().map(c -> c - '0').sum()).as("symbol %d", i).isEqualTo(11);
    }
    assertThat(Gs1.PATTERNS[106].chars().map(c -> c - '0').sum()).isEqualTo(13);
  }

  @Test
  @Requirement(value = {"SCE-017"}, partial = true)
  void ssccCheckDigitAndElementStringFollowGs1() {
    assertThat(Gs1.checkDigit("10614141123456789")).isEqualTo(7);
    String sscc = Gs1.sscc("3", "6130000", 42);
    assertThat(sscc).hasSize(18).startsWith("36130000").endsWith(String.valueOf(Gs1.checkDigit(sscc.substring(0,
        17))));
    String data = Gs1.elementString(sscc, LocalDate.of(2026, 12, 15), new BigDecimal("281.4"), "CARC-BOV", "L-1");
    assertThat(Gs1.humanReadable(data)).isEqualTo("(00)" + sscc + "(17)261215(3103)281400(240)CARC-BOV(10)L-1");
    List<Integer> symbols = Gs1.code128(data);
    assertThat(symbols.get(0)).isEqualTo(Gs1.START_B);
    assertThat(symbols.get(1)).as("GS1-128 starts with FNC1").isEqualTo(Gs1.FNC1);
    assertThat(symbols.get(symbols.size() - 1)).isEqualTo(Gs1.STOP);
    assertThat(symbols.stream().filter(v -> v == Gs1.FNC1)).as("FNC1 separates the variable-length 240")
        .hasSize(2);
  }
}
