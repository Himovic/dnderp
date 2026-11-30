package dz.dnd.erp.platform.internal.exchange;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface ImportJobRepository extends JpaRepository<ImportJob, UUID> {
  Page<ImportJob> findAllByOrderByStartedAtDesc(Pageable pageable);
}
