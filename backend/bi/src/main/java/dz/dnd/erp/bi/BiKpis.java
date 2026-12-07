package dz.dnd.erp.bi;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Published API of the BI module for the other modules (assistant): monthly history of a KPI and a target proposal,
 * which is a change request applied only once validated by another user (SoD BI_KPI_CHANGE).
 */
public interface BiKpis {

  record HistoryPoint(LocalDate period, BigDecimal value) {
  }

  /** Monthly values of the last {@code months} months, oldest first (months without a snapshot are skipped). */
  List<HistoryPoint> history(UUID companyId, String code, int months);

  /** Current target of the KPI for the company (null when none). */
  BigDecimal target(UUID companyId, String code);

  /** Change request of the KPI target, other parameters unchanged; returns the request. */
  Map<String, Object> proposeTarget(UUID companyId, String code, BigDecimal target, String reason);
}
