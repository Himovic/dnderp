package dz.dnd.erp.tax;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Tax computations from dated tables (no rate is hard-coded). */
public interface TaxEngine {

  /** Net / tax / gross split of a VAT computation. */
  record VatSplit(String code, BigDecimal rate, BigDecimal net, BigDecimal vat, BigDecimal gross) {
  }

  /** Applicable flat rate (percent) of a tax on a date. */
  BigDecimal rate(String taxCode, LocalDate date);

  /** Tax amount for a base: flat rate, or brackets (marginal or applied to the whole base). */
  BigDecimal compute(String taxCode, BigDecimal base, LocalDate date);

  VatSplit vatOnNet(String vatCode, BigDecimal net, LocalDate date);

  /** Stamp duty due on a cash payment ({@code STAMP_CASH}). */
  BigDecimal cashStampDuty(BigDecimal amount, LocalDate date);
}
