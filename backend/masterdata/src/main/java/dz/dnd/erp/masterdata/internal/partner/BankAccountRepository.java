package dz.dnd.erp.masterdata.internal.partner;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface BankAccountRepository extends JpaRepository<BankAccount, UUID> {
  List<BankAccount> findByPartnerIdOrderByEnteredAtDesc(UUID partnerId);
}
