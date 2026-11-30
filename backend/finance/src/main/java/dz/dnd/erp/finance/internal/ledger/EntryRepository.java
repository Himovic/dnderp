package dz.dnd.erp.finance.internal.ledger;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface EntryRepository extends JpaRepository<Entry, UUID> {
  Optional<Entry> findFirstBySourceTypeAndSourceIdAndReversalOfIsNullOrderByCreatedAtDesc(String sourceType,
      String sourceId);

  Page<Entry> findByCompanyIdAndEntryDateBetweenOrderByEntryDateDescNumberDesc(UUID companyId, LocalDate from,
      LocalDate to, Pageable pageable);

  long countByPeriodIdAndStatus(UUID periodId, String status);
}
