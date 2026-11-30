package dz.dnd.erp.platform.internal.iam;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AppRoleRepository extends JpaRepository<AppRole, UUID> {
  Optional<AppRole> findByCode(String code);

  List<AppRole> findAllByOrderByCode();
}
