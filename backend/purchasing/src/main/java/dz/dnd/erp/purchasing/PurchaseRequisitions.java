package dz.dnd.erp.purchasing;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Purchasing API for other modules: a requisition proposed by the system (spare part below its reorder point,
 * subcontracting above the commitment threshold). It is created in DRAFT on behalf of the current user and then
 * follows the normal purchasing workflow (submission, budget, approvals, sourcing). The caller checks its own duties.
 */
public interface PurchaseRequisitions {

  record Line(UUID itemId, String description, String specifications, BigDecimal qtyPrimary,
      BigDecimal estimatedPrice) {
  }

  UUID propose(UUID companyId, String costCenter, String description, String justification, List<Line> lines);

  /** Number and status of a requisition. */
  java.util.Optional<String[]> numberAndStatus(UUID requisitionId);
}
