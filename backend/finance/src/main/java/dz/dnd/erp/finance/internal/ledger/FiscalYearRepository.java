package dz.dnd.erp.finance.internal.ledger;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface FiscalYearRepository extends JpaRepository<FiscalYear, UUID> {
  java.util.Optional<FiscalYear> findByCompanyIdAndCode(UUID companyId, String code);
  java.util.List<FiscalYear> findByCompanyIdOrderByStartDate(UUID companyId);
}
