package dz.dnd.erp.platform.api;

import java.util.UUID;

/** Published when an approval circuit ends (approved or rejected). */
public record WorkflowCompleted(UUID instanceId, UUID companyId, String documentType, String documentId,
    WorkflowService.Status outcome, String lastDecidedBy, String comment) {
}
