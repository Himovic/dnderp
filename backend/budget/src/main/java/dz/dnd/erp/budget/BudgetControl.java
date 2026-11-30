package dz.dnd.erp.budget;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Budget control for spending modules (purchasing, maintenance…): availability on the reference budget
 * and commitments. Overruns follow the {@code BUDGET_EXCEEDED} control rule (BLOCK by default) unless an
 * approved overrun covers them.
 */
public interface BudgetControl {

  /** Budget (incl. approved overruns), actual, open commitments and availability for an account / cost centre. */
  record Availability(String budgetLine, String costCenter, BigDecimal budget, BigDecimal actual,
      BigDecimal committed, BigDecimal available) {
  }

  /** Commitment request; {@code sourceType/sourceId} identify the document (idempotent). */
  record CommitmentRequest(UUID companyId, String sourceModule, String sourceType, String sourceId, String account,
      String costCenter, LocalDate date, BigDecimal amount) {
  }

  /** Result of a commitment: {@code warning} when the rule is in WARN mode and the budget is exceeded. */
  record CommitmentResult(UUID commitmentId, boolean warning, Availability before) {
  }

  Availability availability(UUID companyId, String account, String costCenter, LocalDate date);

  CommitmentResult commit(CommitmentRequest request);

  /** The invoice consumes (part of) the commitment; the actual now comes from the ledger. */
  void consume(String sourceType, String sourceId, BigDecimal amount);

  void cancel(String sourceType, String sourceId);
}
