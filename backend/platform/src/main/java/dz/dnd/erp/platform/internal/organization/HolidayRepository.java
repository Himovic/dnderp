package dz.dnd.erp.platform.internal.organization;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface HolidayRepository extends JpaRepository<Holiday, UUID> {
  boolean existsByCompanyIdAndDate(UUID companyId, LocalDate date);

  List<Holiday> findByCompanyIdAndDateBetweenOrderByDate(UUID companyId, LocalDate from, LocalDate to);
}
