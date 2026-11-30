package dz.dnd.erp.finance.internal.ledger;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PeriodRepository extends JpaRepository<Period, UUID> {
  @Query("select p from Period p where p.companyId = :company and :date between p.startDate and p.endDate")
  Optional<Period> findForDate(UUID company, LocalDate date);

  List<Period> findByFiscalYearIdOrderByNumber(UUID fiscalYearId);

  List<Period> findByCompanyIdOrderByStartDate(UUID companyId);
}
