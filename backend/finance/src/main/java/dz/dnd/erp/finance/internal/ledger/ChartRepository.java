package dz.dnd.erp.finance.internal.ledger;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ChartRepository extends JpaRepository<Chart, UUID> {
  java.util.List<Chart> findByCompanyId(UUID companyId);
  java.util.Optional<Chart> findFirstByCompanyIdAndDefaultChartTrue(UUID companyId);
}
