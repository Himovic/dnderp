package dz.dnd.erp.platform.internal.workflow;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface WorkflowTaskRepository extends JpaRepository<WorkflowTask, UUID> {
  List<WorkflowTask> findByInstanceIdOrderBySequenceNoAscCreatedAtAsc(UUID instanceId);

  Page<WorkflowTask> findByStatusAndApproverRoleIn(String status, Collection<String> roles, Pageable pageable);

  List<WorkflowTask> findByStatusAndEscalatedFalseAndDueAtBefore(String status, Instant now);
}
