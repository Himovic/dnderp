package dz.dnd.erp.finance;

import java.time.LocalDate;
import java.util.UUID;

/**
 * SPI: a module contributes a control to the period closing check-list (e.g. stock valuation equals
 * the stock accounts, bank accounts reconciled). A blocking failure prevents the closing.
 */
public interface ClosingCheck {

  record Result(String code, boolean passed, boolean blocking, String details) {
  }

  Result check(UUID companyId, LocalDate from, LocalDate to);
}
