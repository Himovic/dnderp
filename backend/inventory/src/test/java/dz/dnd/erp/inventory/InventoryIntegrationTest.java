package dz.dnd.erp.inventory;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.inventory.internal.CountService;
import dz.dnd.erp.inventory.internal.InventoryQueries;
import dz.dnd.erp.inventory.internal.LotService;
import dz.dnd.erp.inventory.internal.TransferService;
import dz.dnd.erp.masterdata.internal.logistics.LogisticsService;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.purchasing.PurchasingIntegrationTest;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptCommand;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptLineCommand;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Stock fixtures: a company with a cold-store warehouse (dock QUAI-01.., fresh cold room CF01-*, frozen room
 * CF09-*, quarantine QUAR-01, NC isolation NC-01) and a shop warehouse (MAG-01..), plus purchase receipts.
 */
public abstract class InventoryIntegrationTest extends PurchasingIntegrationTest {

  @Autowired
  protected StockService stock;
  @Autowired
  protected LotService lots;
  @Autowired
  protected TransferService transfers;
  @Autowired
  protected CountService counts;
  @Autowired
  protected InventoryQueries inventory;
  @Autowired
  protected LogisticsService logistics;
  @Autowired
  protected Ledger ledger;

  /** Logistics organisation of a test company; locations by code. */
  protected record Site(UUID company, UUID coldStore, UUID shop, Map<String, UUID> locations) {
    public UUID loc(String code) {
      return locations.get(code);
    }
  }

  protected Site site;

  protected Site newSite(String budget31, String budget326) {
    UUID company = newCompany(budget31, budget326);
    users.as(unique("admin"), "ERP_ADMIN");
    UUID plant = organization.createSite(company, new OrganizationService.SiteCommand(unique("PL"), "Usine", "PLANT",
        "Boumerdès", "Corso", null, true)).getId();
    UUID shopSite = organization.createSite(company, new OrganizationService.SiteCommand(unique("MAG"), "Magasin",
        "SHOP", "Boumerdès", "Corso", null, true)).getId();
    users.as(unique("ku-wh"), "KEY_USER_WAREHOUSE");
    UUID cf = logistics.createWarehouse(plant, "CF", "Chambres froides", "CENTRAL").getId();
    UUID shop = logistics.createWarehouse(shopSite, "MAG", "Magasin", "SHOP").getId();
    Map<String, UUID> loc = new HashMap<>();
    zone(loc, cf, "QUAI", "DOCK", "FRESH", 2);
    zone(loc, cf, "CF01", "STORAGE", "FRESH", 3);
    zone(loc, cf, "CF09", "STORAGE", "FROZEN", 2);
    zone(loc, cf, "QUAR", "QUARANTINE", "FRESH", 1);
    zone(loc, cf, "NC", "NC_ISOLATION", "FRESH", 1);
    zone(loc, shop, "MAG", "SHOP", "FRESH", 2);
    users.clear();
    site = new Site(company, cf, shop, loc);
    return site;
  }

  private void zone(Map<String, UUID> loc, UUID warehouse, String code, String kind, String temp, int n) {
    UUID z = logistics.createZone(warehouse, code, code, kind, temp, null, null, null).getId();
    for (int i = 1; i <= n; i++) {
      String c = code + "-0" + i;
      loc.put(c, logistics.createLocation(z, c, null, null, null, 1, new BigDecimal("1000"), null).getId());
    }
  }

  /**
   * Purchase receipt of catch-weight carcasses with a lot (quality-controlled: received in quarantine), then
   * accepted by quality. Returns the lot id.
   */
  protected UUID receiveCarcasses(UUID carcass, UUID supplier, String lot, int pieces, String weight,
      LocalDate expiry, boolean accept) {
    UUID po = order(site.company(), carcass, supplier, String.valueOf(pieces), weight, "10");
    users.as(actors.storekeeper());
    UUID line = firstPoLine(po);
    UUID receipt = receipts.receive(po, new ReceiptCommand(null, "BL-" + lot, List.of(new ReceiptLineCommand(line,
        new BigDecimal(pieces), new BigDecimal(weight), lot, expiry, null))));
    if (accept) {
      UUID rl = jdbc.queryForObject("SELECT id FROM purchasing.receipt_line WHERE receipt_id = ?", UUID.class,
          receipt);
      users.as(actors.quality());
      receipts.qualityDecision(rl, true, null);
    }
    users.clear();
    return stock.lotByNumber(site.company(), carcass, lot).orElseThrow().id();
  }

  /** Stock quantity of a lot at a location. */
  protected BigDecimal qty(UUID lotId, UUID locationId) {
    return jdbc.queryForList("SELECT qty_primary FROM inventory.stock_balance WHERE lot_id = ? AND location_id = ?",
        BigDecimal.class, lotId, locationId).stream().findFirst().orElse(BigDecimal.ZERO);
  }

  protected BigDecimal stockValue(UUID company, String account) {
    return jdbc.queryForObject("SELECT coalesce(sum(value), 0) FROM inventory.item_cost WHERE company_id = ? AND "
        + "stock_account = ?", BigDecimal.class, company, account);
  }

  protected BigDecimal books(UUID company, String account) {
    return ledger.balance(company, account, LocalDate.of(YEAR, 1, 1), LocalDate.of(YEAR, 12, 31));
  }

  /** Company-specific threshold of a control rule. */
  protected void threshold(UUID company, String code, String value) {
    jdbc.update("INSERT INTO platform.control_rule (id, code, company_id, mode, threshold, description, created_at, "
        + "created_by, updated_at, updated_by) VALUES (gen_random_uuid(), ?, ?, 'BLOCK', ?, 'test', now(), 'test', "
        + "now(), 'test')", code, company, new BigDecimal(value));
  }
}
