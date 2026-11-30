package dz.dnd.erp.finance.internal.ledger;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AllocationKeyRepository extends JpaRepository<AllocationKey, UUID> {
  java.util.Optional<AllocationKey> findByCompanyIdAndCode(UUID companyId, String code);
}
