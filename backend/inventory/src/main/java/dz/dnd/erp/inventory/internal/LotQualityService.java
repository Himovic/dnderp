package dz.dnd.erp.inventory.internal;

import dz.dnd.erp.inventory.LotQuality;
import dz.dnd.erp.inventory.StockService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@link LotQuality} for the quality modules: delegates to the lot service, which keeps every inventory control. */
@Service
@Transactional
class LotQualityService implements LotQuality {

  private final LotService lots;
  private final StockLedger ledgerStock;
  private final JdbcTemplate jdbc;

  LotQualityService(LotService lots, StockLedger ledgerStock, JdbcTemplate jdbc) {
    this.lots = lots;
    this.ledgerStock = ledgerStock;
    this.jdbc = jdbc;
  }

  @Override
  public void block(UUID lotId, String reason) {
    lots.doBlock(lotId, reason);
  }

  @Override
  public void toQuarantine(UUID lotId, String reason) {
    lots.toQuarantine(lotId, reason);
  }

  @Override
  public String release(UUID lotId, String comment) {
    return lots.release(lotId, comment);
  }

  @Override
  public void declareNonConforming(UUID lotId, String reason) {
    lots.doDeclareNonConforming(lotId, reason);
  }

  @Override
  public BigDecimal scrapAll(UUID lotId, String costCenter, String reason) {
    BigDecimal total = BigDecimal.ZERO;
    for (StockService.StockLine l : stockOf(lotId)) {
      total = total.add(lots.doScrap(lotId, l.locationId(), l.qtyPrimary(), l.qtySecondary(), costCenter, reason));
    }
    return total;
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal value(UUID lotId) {
    Map<String, Object> lot = ledgerStock.lotRow(lotId);
    UUID company = (UUID) lot.get("company_id");
    UUID item = (UUID) lot.get("item_id");
    boolean bySecondary = "SECONDARY".equals(jdbc.queryForList("SELECT basis FROM inventory.item_cost WHERE "
        + "company_id = ? AND item_id = ?", String.class, company, item).stream().findFirst().orElse("PRIMARY"));
    BigDecimal qty = BigDecimal.ZERO;
    for (StockService.StockLine l : stockOf(lotId)) {
      qty = qty.add(bySecondary && l.qtySecondary() != null ? l.qtySecondary() : l.qtyPrimary());
    }
    return ledgerStock.unitCost(company, item).multiply(qty).setScale(2, RoundingMode.HALF_UP);
  }

  @Override
  @Transactional(readOnly = true)
  public List<StockService.StockLine> stockOf(UUID lotId) {
    return jdbc.query("SELECT b.*, l.lot_number, l.expiry_date, l.status FROM inventory.stock_balance b JOIN "
        + "inventory.lot l ON l.id = b.lot_id WHERE b.lot_id = ? AND b.qty_primary > 0", (rs, i) -> line(rs, lotId),
        lotId);
  }

  private static StockService.StockLine line(java.sql.ResultSet rs, UUID lotId) throws java.sql.SQLException {
    return new StockService.StockLine(rs.getObject("item_id", UUID.class), lotId, rs.getString("lot_number"),
        rs.getObject("expiry_date", java.time.LocalDate.class), rs.getString("status"),
        rs.getObject("location_id", UUID.class), rs.getBigDecimal("qty_primary"), rs.getBigDecimal("qty_secondary"),
        rs.getBigDecimal("reserved_primary"));
  }
}
