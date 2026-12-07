package dz.dnd.erp.bi.internal;

import dz.dnd.erp.bi.BiKpis;
import dz.dnd.erp.platform.api.AccessControl;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class BiKpisService implements BiKpis {

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final KpiAdminService admin;

  BiKpisService(JdbcTemplate jdbc, AccessControl access, KpiAdminService admin) {
    this.jdbc = jdbc;
    this.access = access;
    this.admin = admin;
  }

  @Override
  @Transactional(readOnly = true)
  public List<HistoryPoint> history(UUID companyId, String code, int months) {
    access.require("bi:kpi:read");
    LocalDate from = LocalDate.now().withDayOfMonth(1).minusMonths(Math.max(months, 1) - 1L);
    return jdbc.query("SELECT period, value FROM bi.snapshot WHERE company_id = ? AND kpi_code = ? AND period >= ? AND "
        + "value IS NOT NULL ORDER BY period", (rs, i) -> new HistoryPoint(rs.getObject("period", LocalDate.class),
        rs.getBigDecimal("value")), companyId, code, from);
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal target(UUID companyId, String code) {
    access.require("bi:kpi:read");
    // a KPI without target has a NULL row: no Optional/stream on the result (null elements)
    List<BigDecimal> targets = jdbc.queryForList("SELECT target FROM bi.kpi WHERE company_id = ? AND code = ?",
        BigDecimal.class, companyId, code);
    return targets.isEmpty() ? null : targets.get(0);
  }

  @Override
  @Transactional
  public Map<String, Object> proposeTarget(UUID companyId, String code, BigDecimal target, String reason) {
    Map<String, Object> current = admin.kpis(companyId).stream().filter(k -> code.equals(k.get("code"))).findFirst()
        .orElseThrow(() -> new dz.dnd.erp.platform.api.BusinessException("BI_KPI_UNKNOWN", code));
    return admin.requestChange(companyId, code, new KpiAdminService.Settings((BigDecimal) current.get("warn_threshold"),
        (BigDecimal) current.get("alert_threshold"), target, (Boolean) current.get("active"),
        (Boolean) current.get("confidential"), (String) current.get("owner_role")), reason);
  }
}
