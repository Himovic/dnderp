package dz.dnd.erp.platform.internal.iam;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface PermissionRepository extends JpaRepository<Permission, String> {
  List<Permission> findAllByOrderByCode();
}
