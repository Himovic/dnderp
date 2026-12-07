package dz.dnd.erp.finance.internal.ledger;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface EntryLineRepository extends JpaRepository<EntryLine, UUID> {

  java.util.List<EntryLine> findByLetteringCode(String letteringCode);
}
