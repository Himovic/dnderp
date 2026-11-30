package dz.dnd.erp.platform.internal.workflow;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface WorkflowDelegationRepository extends JpaRepository<WorkflowDelegation, UUID> {
  List<WorkflowDelegation> findByDelegate(String delegate);

  List<WorkflowDelegation> findByDelegatorOrDelegateOrderByValidFromDesc(String delegator, String delegate);
}
