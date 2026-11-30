package dz.dnd.erp.platform.internal.organization;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SiteRepository extends JpaRepository<Site, UUID> {
  List<Site> findByCompanyIdOrderByCode(UUID companyId);

  Optional<Site> findByCompanyIdAndCode(UUID companyId, String code);
}
