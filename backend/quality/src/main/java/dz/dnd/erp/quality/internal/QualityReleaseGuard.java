package dz.dnd.erp.quality.internal;

import dz.dnd.erp.inventory.LotReleaseGuard;
import dz.dnd.erp.platform.api.ControlRules;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Q2R PCI 2: a lot is released (inventory release or receipt acceptance) only when its record is complete, i.e. every
 * inspection of the lot is accepted or accepted by derogation (rule {@code QUA_INSPECTION_NOT_ACCEPTED}).
 */
@Component
class QualityReleaseGuard implements LotReleaseGuard {

  private final JdbcTemplate jdbc;
  private final ControlRules rules;

  QualityReleaseGuard(JdbcTemplate jdbc, ControlRules rules) {
    this.jdbc = jdbc;
    this.rules = rules;
  }

  @Override
  public void beforeRelease(UUID companyId, UUID lotId, String lotNumber) {
    List<String> pending = jdbc.queryForList("SELECT number || ' (' || status || ')' FROM quality.inspection WHERE "
        + "lot_id = ? AND status NOT IN ('ACCEPTED', 'DEROGATION')", String.class, lotId);
    rules.enforce("QUA_INSPECTION_NOT_ACCEPTED", companyId, !pending.isEmpty(), lotNumber, String.join(", ",
        pending));
  }
}
