package dz.dnd.erp.finance.internal.ledger;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AnalyticAxisRepository extends JpaRepository<AnalyticAxis, UUID> {
  java.util.List<AnalyticAxis> findByCompanyIdOrderByCode(UUID companyId);
  java.util.Optional<AnalyticAxis> findByCompanyIdAndCode(UUID companyId, String code);
}
