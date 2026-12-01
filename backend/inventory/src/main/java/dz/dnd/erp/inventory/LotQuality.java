package dz.dnd.erp.inventory;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Quality status of lots for the quality modules (Q2R). Block, isolation and approved destruction do not check the
 * caller's inventory permissions: the quality workflows enforce their own duties (who declares, who decides, finance
 * and Direction approvals — PCI 3/4); reasons, the double validation of releases and the release guards still apply.
 */
public interface LotQuality {

  /** Blocks a lot (it leaves every allocation). */
  void block(UUID lotId, String reason);

  /** One release validation (caller's permissions checked); returns the status after the call. */
  String release(UUID lotId, String comment);

  /** Non-conforming lot: isolated in the NC zone of its warehouse. */
  void declareNonConforming(UUID lotId, String reason);

  /** Disposition decided (use as is, rework, downgrade): back to quarantine, to be released normally. */
  void toQuarantine(UUID lotId, String reason);

  /** Scraps all the stock of the lot after the quality approvals (posted); returns the value removed. */
  BigDecimal scrapAll(UUID lotId, String costCenter, String reason);

  /** Current stock value of the lot (all locations). */
  BigDecimal value(UUID lotId);

  /** Stock lines of the lot (all locations). */
  List<StockService.StockLine> stockOf(UUID lotId);
}
