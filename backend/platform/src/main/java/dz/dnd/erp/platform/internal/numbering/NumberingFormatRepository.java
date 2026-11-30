package dz.dnd.erp.platform.internal.numbering;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface NumberingFormatRepository extends JpaRepository<NumberingFormat, UUID> {
  Optional<NumberingFormat> findByCompanyIdAndDocumentType(UUID companyId, String documentType);

  List<NumberingFormat> findByCompanyIdOrderByDocumentType(UUID companyId);
}
