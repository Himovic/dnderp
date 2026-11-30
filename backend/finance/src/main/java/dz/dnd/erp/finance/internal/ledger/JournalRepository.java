package dz.dnd.erp.finance.internal.ledger;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface JournalRepository extends JpaRepository<Journal, UUID> {
  java.util.Optional<Journal> findByCompanyIdAndCode(UUID companyId, String code);
  java.util.List<Journal> findByCompanyIdOrderByCode(UUID companyId);
}
