package dz.dnd.erp.platform.internal.workflow;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface WorkflowDefinitionRepository extends JpaRepository<WorkflowDefinition, UUID> {
  List<WorkflowDefinition> findByDocumentTypeAndActiveTrue(String documentType);

  List<WorkflowDefinition> findAllByOrderByDocumentType();
}
