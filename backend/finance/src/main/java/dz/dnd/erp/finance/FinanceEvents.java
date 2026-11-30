package dz.dnd.erp.finance;

import java.time.LocalDate;
import java.util.UUID;

/** Events published by the finance module. */
public final class FinanceEvents {

  private FinanceEvents() {
  }

  /** A period was closed (all modules locked). */
  public record PeriodClosed(UUID companyId, UUID periodId, LocalDate from, LocalDate to) {
  }

  /** An entry was validated. */
  public record EntryValidated(UUID companyId, UUID entryId, String number, String sourceType, String sourceId) {
  }
}
