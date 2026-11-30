package dz.dnd.erp.finance.internal.ledger;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface RecurringEntryRepository extends JpaRepository<RecurringEntry, UUID> {
  List<RecurringEntry> findByActiveTrueAndNextDateLessThanEqual(LocalDate date);
}
