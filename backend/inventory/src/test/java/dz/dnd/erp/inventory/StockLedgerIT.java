package dz.dnd.erp.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.platform.api.ImportHandler;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class StockLedgerIT extends InventoryIntegrationTest {

  @Autowired
  List<ImportHandler> importHandlers;

  @Test
  @Requirement({"STK-050", "STK-051", "STK-052", "STK-053", "STK-054", "STK-061", "EXT-0142", "EXT-0145",
      "EXT-0148", "EXT-0151", "EXT-0178", "EXT-0179"})
  @Requirement(value = {"SCE-017", "STK-060"}, partial = true)
  void purchaseReceiptCreatesQuarantinedDualUnitLotReleasedByQualityAndValuedLikeTheLedger() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID supplier = supplier(site.company(), "Abattoir");

    UUID lot = receiveCarcasses(carcass, supplier, unique("L"), 10, "2800", LocalDate.now().plusDays(8), false);
    StockService.LotView view = stock.lot(lot).orElseThrow();
    assertThat(view.status()).isEqualTo("QUARANTINE");
    assertThat(view.originType()).isEqualTo("PURCHASE");
    assertThat(qty(lot, site.loc("QUAR-01"))).as("quality-controlled goods wait in the quarantine zone")
        .isEqualByComparingTo("10");
    assertThat(jdbc.queryForObject("SELECT qty_secondary FROM inventory.stock_balance WHERE lot_id = ?",
        BigDecimal.class, lot)).as("real weight kept with the pieces").isEqualByComparingTo("2800");
    assertThat(stock.available(site.company(), carcass)).as("a quarantined lot is never allocatable").isEmpty();
    assertThatThrownBy(() -> stock.reserve(site.company(), carcass, BigDecimal.ONE, "Test", "1"))
        .hasMessage("INV_STOCK_INSUFFICIENT");

    // the quality decision on the receipt releases the lot; it is then put away into the cold room
    UUID rl = jdbc.queryForObject("SELECT source_id::uuid FROM inventory.movement WHERE lot_id = ? AND movement_type = "
        + "'RECEIPT'", UUID.class, lot);
    users.as(actors.quality());
    receipts.qualityDecision(rl, true, null);
    assertThat(stock.lot(lot).orElseThrow().status()).isEqualTo("AVAILABLE");
    users.as(actors.storekeeper());
    inventory.relocate(site.company(), carcass, lot, site.loc("QUAR-01"), site.loc("CF01-01"), new BigDecimal("10"),
        new BigDecimal("2800"));
    assertThat(stock.available(site.company(), carcass)).singleElement()
        .satisfies(s -> assertThat(s.locationId()).isEqualTo(site.loc("CF01-01")));

    // valuation: the stock account balance equals the CUMP stock value (closing control)
    assertThat(stockValue(site.company(), "31")).isEqualByComparingTo(books(site.company(), "31"));
    assertThat(lots.check(site.company(), LocalDate.of(YEAR, 1, 1), LocalDate.of(YEAR, 12, 31)).passed()).isTrue();
    assertThat(inventory.movements(site.company(), carcass, null, 0, 50).content()).extracting(m ->
        m.get("movement_type")).contains("RECEIPT", "STATUS", "RELOCATION");
  }

  @Test
  @Requirement({"STK-055", "EXT-0157", "EXT-0158", "EXT-0159", "SCE-018"})
  void allocationFollowsFefoAndIssuingALaterLotWithoutReservationIsRefused() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID supplier = supplier(site.company(), "Abattoir");
    UUID late = receiveCarcasses(carcass, supplier, unique("LATE"), 4, "1120", LocalDate.now().plusDays(9), true);
    UUID early = receiveCarcasses(carcass, supplier, unique("EARLY"), 4, "1120", LocalDate.now().plusDays(3), true);
    users.as(actors.storekeeper());
    for (UUID lot : List.of(late, early)) {
      inventory.relocate(site.company(), carcass, lot, site.loc("QUAR-01"), site.loc("CF01-02"), new BigDecimal("4"),
          new BigDecimal("1120"));
    }

    List<StockService.Allocation> alloc = stock.reserve(site.company(), carcass, new BigDecimal("5"), "SalesOrder",
        "SO-1");
    assertThat(alloc).extracting(StockService.Allocation::lotId).containsExactly(early, late);
    assertThat(alloc.get(0).qtyPrimary()).isEqualByComparingTo("4");

    // violation: issuing the later lot outside any reservation while an earlier one is free is refused (FEFO)
    stock.cancelReservations("SalesOrder", "SO-1");
    assertThatThrownBy(() -> stock.issue(site.company(), carcass, late, site.loc("CF01-02"), BigDecimal.ONE,
        new BigDecimal("280"), null, null, "test")).hasMessage("INV_FEFO_OVERRIDE");
    // nominal: the earliest lot can be issued; the cost leaves the stock at the average cost
    StockService.Issued issued = stock.issue(site.company(), carcass, early, site.loc("CF01-02"), BigDecimal.ONE,
        new BigDecimal("280"), null, null, "test");
    assertThat(issued.value()).isPositive();
    assertThat(qty(early, site.loc("CF01-02"))).isEqualByComparingTo("3");
  }

  @Test
  @Requirement({"STK-061", "ACH-024"})
  void qualityRejectionReturnsTheGoodsAndKeepsStockEqualToTheLedger() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID supplier = supplier(site.company(), "Abattoir");
    String number = unique("REJ");
    UUID lot = receiveCarcasses(carcass, supplier, number, 5, "1400", LocalDate.now().plusDays(8), false);
    UUID rl = jdbc.queryForObject("SELECT source_id::uuid FROM inventory.movement WHERE lot_id = ? AND movement_type = "
        + "'RECEIPT'", UUID.class, lot);
    users.as(actors.quality());
    receipts.qualityDecision(rl, false, "Température à cœur non conforme à réception");
    assertThat(qty(lot, site.loc("QUAR-01"))).isEqualByComparingTo("0");
    assertThat(stockValue(site.company(), "31")).isEqualByComparingTo("0");
    assertThat(books(site.company(), "31")).isEqualByComparingTo("0");
  }

  @Test
  @Requirement(value = {"STK-060", "EXT-0169", "EXT-0170"}, partial = true)
  void openingStockImportIsPostedAndIdempotent() {
    newSite("5000000", "1000000");
    UUID film = packaging(site.company());
    String code = jdbc.queryForObject("SELECT code FROM masterdata.item WHERE id = ?", String.class, film);
    ImportHandler handler = importHandlers.stream().filter(h -> h.objectType().equals("inventory.opening-stock"))
        .findFirst().orElseThrow();
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    Map<String, String> row = Map.of("item_code", code, "location_code", "CF01-03", "qty_primary", "1000",
        "unit_cost", "12.5", "stock_account", "326");
    ImportHandler.Context ctx = new ImportHandler.Context(site.company(), false, "ku");
    assertThat(handler.process(row, ctx)).isEqualTo(ImportHandler.RowOutcome.CREATED);
    assertThat(handler.process(row, ctx)).isEqualTo(ImportHandler.RowOutcome.UNCHANGED);
    assertThat(stockValue(site.company(), "326")).isEqualByComparingTo("12500");
    assertThat(books(site.company(), "326")).isEqualByComparingTo("12500");
    assertThat(books(site.company(), "471")).isEqualByComparingTo("-12500");
    assertThatThrownBy(() -> handler.process(Map.of("item_code", "NOPE", "location_code", "CF01-03",
        "qty_primary", "1", "unit_cost", "1"), ctx)).isInstanceOf(ImportHandler.RowRejected.class);
  }
}
