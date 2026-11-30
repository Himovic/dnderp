package dz.dnd.erp.finance.internal.ledger;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AccountRepository extends JpaRepository<Account, UUID> {
  java.util.Optional<Account> findByChartIdAndNumber(UUID chartId, String number);
  java.util.List<Account> findByChartIdOrderByNumber(UUID chartId);
  java.util.List<Account> findByCompanyIdOrderByNumber(UUID companyId);
}
