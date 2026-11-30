package dz.dnd.erp.masterdata;

import java.time.Instant;
import java.util.UUID;

/** Domain events published by the master data module. */
public final class MasterdataEvents {

  private MasterdataEvents() {
  }

  /** An item was validated by its data owner and may now be used. */
  public record ItemActivated(UUID itemId, UUID companyId, String code, String validatedBy) {
  }

  /** A partner bank account was entered or changed (pending call-back verification). */
  public record BankAccountChanged(UUID partnerId, UUID accountId, String enteredBy, Instant at) {
  }

  /** The call-back verification of a bank account was recorded. */
  public record BankAccountVerified(UUID partnerId, UUID accountId, String verifiedBy, Instant at) {
  }
}
