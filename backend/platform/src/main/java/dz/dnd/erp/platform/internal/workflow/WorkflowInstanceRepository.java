package dz.dnd.erp.platform.internal.workflow;

import dz.dnd.erp.platform.api.WorkflowService.Status;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface WorkflowInstanceRepository extends JpaRepository<WorkflowInstance, UUID> {
  Optional<WorkflowInstance> findFirstByDocumentTypeAndDocumentIdOrderByCreatedAtDesc(String documentType,
      String documentId);

  boolean existsByDocumentTypeAndDocumentIdAndStatus(String documentType, String documentId, Status status);
}
