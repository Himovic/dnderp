package dz.dnd.erp.platform.internal.iam;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SodOverrideRepository extends JpaRepository<SodOverride, UUID> {
  List<SodOverride> findByUserIdAndStatus(UUID userId, SodOverride.Status status);

  List<SodOverride> findAllByOrderByCreatedAtDesc();
}
