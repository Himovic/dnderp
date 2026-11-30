package dz.dnd.erp.finance.internal.ledger;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AnalyticValueRepository extends JpaRepository<AnalyticValue, UUID> {
  java.util.List<AnalyticValue> findByAxisIdOrderByCode(UUID axisId);
  java.util.Optional<AnalyticValue> findByAxisIdAndCode(UUID axisId, String code);
}
