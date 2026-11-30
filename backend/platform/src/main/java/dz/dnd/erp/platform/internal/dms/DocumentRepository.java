package dz.dnd.erp.platform.internal.dms;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface DocumentRepository extends JpaRepository<DocumentEntity, UUID> {
  List<DocumentEntity> findByEntityTypeAndEntityIdOrderByCreatedAt(String entityType, String entityId);

  boolean existsByEntityTypeAndEntityIdAndDocType(String entityType, String entityId, String docType);
}
