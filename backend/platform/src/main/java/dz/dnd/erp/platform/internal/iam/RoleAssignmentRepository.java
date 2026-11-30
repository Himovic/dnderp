package dz.dnd.erp.platform.internal.iam;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface RoleAssignmentRepository extends JpaRepository<RoleAssignment, UUID> {
  List<RoleAssignment> findByUserIdAndRevokedFalse(UUID userId);

  List<RoleAssignment> findByRoleIdAndRevokedFalse(UUID roleId);

  List<RoleAssignment> findByRevokedFalse();
}
