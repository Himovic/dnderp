package dz.dnd.erp.platform.internal.dms;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface DocumentVersionRepository extends JpaRepository<DocumentVersion, UUID> {
  Optional<DocumentVersion> findByDocumentIdAndVersionNo(UUID documentId, int versionNo);

  List<DocumentVersion> findByDocumentIdOrderByVersionNoDesc(UUID documentId);
}
