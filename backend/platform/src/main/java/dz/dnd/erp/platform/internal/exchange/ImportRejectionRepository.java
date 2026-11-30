package dz.dnd.erp.platform.internal.exchange;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ImportRejectionRepository extends JpaRepository<ImportRejection, UUID> {
  List<ImportRejection> findByJobIdOrderByRowNumber(UUID jobId);
}
