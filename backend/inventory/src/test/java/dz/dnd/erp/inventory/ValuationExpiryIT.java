package dz.dnd.erp.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.inventory.internal.ExpiryService;
import dz.dnd.erp.inventory.internal.ValuationService;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.ImportHandler;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ValuationExpiryIT extends InventoryIntegrationTest {

  @Autowired
  ValuationService valuation;

  @Autowired
  ExpiryService expiry;

  @Autowired
  List<ImportHandler> importHandlers;

  /** Direct receipt of carcasses (4 pieces, 1120 kg, 400 000 DA) on a cold-store location. */
  private StockService.Receipt receipt(UUID item, String lot, LocalDate expiryDate, LocalDate production) {
    return new StockService.Receipt(site.company(), item, lot, expiryDate, production, site.loc("CF01-01"),
        new BigDecimal("4"), new BigDecimal("1120"), new BigDecimal("400000"), "31", "AVAILABLE", "OPENING", "test",
        null, "Test", unique("src"));
  }

  private void parameter(String key, String type, String value) {
    jdbc.update("INSERT INTO platform.parameter (id, param_key, company_id, value_type, param_value, valid_from, "
        + "created_at, created_by, updated_at, updated_by) VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, now(), 't', "
        + "now(), 't')", key, site.company(), type, value, LocalDate.now().minusDays(1));
  }

  @Test
  @Requirement("EXT-0143")
  void lotsAreControlledAtCreation() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    LocalDate today = LocalDate.now();
    users.as(actors.storekeeper());
    // nominal: a lot with consistent dates is created
    String good = unique("L");
    UUID lot = stock.receive(receipt(carcass, good, today.plusDays(8), today.minusDays(2)));
    assertThat(stock.lot(lot).orElseThrow().expiryDate()).isEqualTo(today.plusDays(8));
    // the expiry date can be derived from the production date and the shelf life of the item (10 days)
    UUID derived = stock.receive(receipt(carcass, unique("D"), null, today.minusDays(1)));
    assertThat(stock.lot(derived).orElseThrow().expiryDate()).isEqualTo(today.plusDays(9));
    // violations
    assertThatThrownBy(() -> stock.receive(receipt(carcass, unique("N"), null, null)))
        .hasMessage("INV_LOT_EXPIRY_REQUIRED");
    assertThatThrownBy(() -> stock.receive(receipt(carcass, unique("P"), today.minusDays(1), today.minusDays(11))))
        .hasMessage("INV_LOT_EXPIRED_RECEIPT");
    assertThatThrownBy(() -> stock.receive(receipt(carcass, unique("I"), today.plusDays(2), today.plusDays(3))))
        .hasMessage("INV_LOT_DATES_INVALID");
    assertThatThrownBy(() -> stock.receive(receipt(carcass, good, today.plusDays(9), null)))
        .hasMessage("INV_LOT_EXPIRY_MISMATCH");
    // the same lot with the same expiry completes the lot
    assertThat(stock.receive(receipt(carcass, good, today.plusDays(8), null))).isEqualTo(lot);
    // parameterised: lot number format and minimum remaining shelf life at receipt (50 % of 10 days)
    parameter("inventory.lot.number-pattern", "STRING", "L-[0-9]{4}");
    assertThatThrownBy(() -> stock.receive(receipt(carcass, "LOT/1", today.plusDays(8), null)))
        .hasMessage("INV_LOT_NUMBER_FORMAT");
    threshold(site.company(), "INV_LOT_SHELF_LIFE", "50");
    assertThatThrownBy(() -> stock.receive(receipt(carcass, "L-0001", today.plusDays(3), null)))
        .hasMessage("INV_LOT_SHELF_LIFE");
    assertThat(stock.receive(receipt(carcass, "L-0002", today.plusDays(6), null))).isNotNull();
  }

  @Test
  @Requirement({"EXT-0169", "EXT-0170", "EXT-0171", "STK-060"})
  void averageCostIsRevaluedUnderControlAndValuationsAreReconciledAndKept() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    // opening stock (posted): 1120 kg at 360 DA and 1120 kg at 420 DA -> CUMP 390 DA/kg
    String code = jdbc.queryForObject("SELECT code FROM masterdata.item WHERE id = ?", String.class, carcass);
    ImportHandler opening = importHandlers.stream().filter(h -> h.objectType().equals("inventory.opening-stock"))
        .findFirst().orElseThrow();
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    ImportHandler.Context ctx = new ImportHandler.Context(site.company(), false, "ku");
    opening.process(Map.of("item_code", code, "location_code", "CF01-01", "lot_number", unique("V"), "expiry_date",
        LocalDate.now().plusDays(8).toString(), "qty_primary", "4", "qty_secondary", "1120", "unit_cost", "360",
        "stock_account", "31"), ctx);
    opening.process(Map.of("item_code", code, "location_code", "CF01-02", "lot_number", unique("W"), "expiry_date",
        LocalDate.now().plusDays(9).toString(), "qty_primary", "4", "qty_secondary", "1120", "unit_cost", "420",
        "stock_account", "31"), ctx);
    // EXT-0169 parameters: CUMP on the weight of a catch-weight item, on its stock account
    Map<String, Object> cost = jdbc.queryForMap("SELECT * FROM inventory.item_cost WHERE company_id = ? AND "
        + "item_id = ?", site.company(), carcass);
    assertThat(cost.get("basis")).isEqualTo("SECONDARY");
    assertThat((BigDecimal) cost.get("quantity")).isEqualByComparingTo("2240");
    assertThat((BigDecimal) cost.get("value")).isEqualByComparingTo("873600");
    assertThat(books(site.company(), "31")).isEqualByComparingTo("873600");

    // EXT-0170 controls on a revaluation: justified, another user validates, Direction above the variance threshold
    String cdg = unique("cdg");
    users.as(cdg, "MANAGEMENT_CONTROLLER");
    assertThatThrownBy(() -> valuation.requestRevaluation(site.company(), new ValuationService.RevaluationCommand(
        carcass, new BigDecimal("380"), "trop", null))).hasMessage("REASON_REQUIRED");
    users.as(actors.storekeeper());
    assertThatThrownBy(() -> valuation.requestRevaluation(site.company(), new ValuationService.RevaluationCommand(
        carcass, new BigDecimal("380"), "Prix de cession groupe revu", null))).hasMessage("ACCESS_DENIED");
    users.as(cdg, "MANAGEMENT_CONTROLLER");
    Map<String, Object> small = valuation.requestRevaluation(site.company(), new ValuationService.RevaluationCommand(
        carcass, new BigDecimal("380"), "Prix de cession groupe revu au 1er du mois", "PROD"));
    // 873 600 / 2 240 = 390 -> 380: -22 400 DA
    assertThat((BigDecimal) small.get("delta_value")).isEqualByComparingTo("-22400");
    assertThat(small.get("status")).isEqualTo("PENDING");
    UUID smallId = (UUID) small.get("id");
    assertThatThrownBy(() -> valuation.approveRevaluation(smallId, null)).hasMessage("SOD_INV_REVALUATION");
    users.as(unique("daf"), "KEY_USER_FINANCE");
    Map<String, Object> approved = valuation.approveRevaluation(smallId, "Conforme à la note de prix");
    assertThat(approved.get("status")).isEqualTo("APPROVED");
    assertThat(approved.get("entry_number")).isNotNull();
    assertThat(books(site.company(), "31")).isEqualByComparingTo("851200");
    assertThat(stockValue(site.company(), "31")).isEqualByComparingTo("851200");
    // a large variance (> 20 %) is refused to management control and approved by the Direction
    users.as(cdg, "MANAGEMENT_CONTROLLER");
    UUID large = (UUID) valuation.requestRevaluation(site.company(), new ValuationService.RevaluationCommand(carcass,
        new BigDecimal("500"), "Réévaluation après expertise de la valeur de marché", "PROD")).get("id");
    users.as(unique("cdg2"), "MANAGEMENT_CONTROLLER");
    assertThatThrownBy(() -> valuation.approveRevaluation(large, null)).hasMessage("INV_REVALUATION_VARIANCE");
    users.as(unique("dg"), "EXECUTIVE");
    assertThat(valuation.approveRevaluation(large, "Validé en comité de direction").get("status"))
        .isEqualTo("APPROVED");
    assertThat(books(site.company(), "31")).isEqualByComparingTo("1120000");

    // valuation at a date: reconciled with the stock accounts, validated by another user
    users.as(cdg, "MANAGEMENT_CONTROLLER");
    Map<String, Object> run = valuation.run(site.company());
    assertThat(run.get("reconciled")).isEqualTo(true);
    assertThat((BigDecimal) run.get("stock_value")).isEqualByComparingTo("1120000");
    UUID runId = (UUID) run.get("id");
    assertThatThrownBy(() -> valuation.validate(runId)).hasMessage("SOD_INV_VALUATION_VALIDATION");
    users.as(unique("daf"), "KEY_USER_FINANCE");
    assertThat(valuation.validate(runId).get("status")).isEqualTo("VALIDATED");
    // violation: a stock value differing from the books cannot be validated
    jdbc.update("UPDATE inventory.item_cost SET value = value + 5000 WHERE company_id = ? AND item_id = ?",
        site.company(), carcass);
    users.as(cdg, "MANAGEMENT_CONTROLLER");
    Map<String, Object> broken = valuation.run(site.company());
    assertThat(broken.get("reconciled")).isEqualTo(false);
    users.as(unique("daf"), "KEY_USER_FINANCE");
    assertThatThrownBy(() -> valuation.validate((UUID) broken.get("id"))).hasMessage("INV_VALUATION_RECONCILED");
    jdbc.update("UPDATE inventory.item_cost SET value = value - 5000 WHERE company_id = ? AND item_id = ?",
        site.company(), carcass);

    // EXT-0171 history: every cost change, every revaluation and every valuation are kept
    PageResponse<Map<String, Object>> history = valuation.costHistory(site.company(), carcass, 0, 50);
    assertThat(history.content()).extracting(h -> h.get("cause"))
        .containsExactly("REVALUATION", "REVALUATION", "RECEIPT", "RECEIPT");
    assertThat((BigDecimal) history.content().get(0).get("unit_cost")).isEqualByComparingTo("500");
    assertThat((BigDecimal) history.content().get(1).get("unit_cost")).isEqualByComparingTo("380");
    assertThat(valuation.revaluations(site.company(), "APPROVED", 0, 10).totalElements()).isEqualTo(2);
    assertThat(valuation.valuations(site.company(), 0, 10).totalElements()).isEqualTo(2);
    Map<String, Object> stored = valuation.valuation(runId);
    assertThat(stored.get("intact")).isEqualTo(true);
    @SuppressWarnings("unchecked")
    List<AuditTrail.Change> trail = (List<AuditTrail.Change>) stored.get("history");
    assertThat(trail).extracting(AuditTrail.Change::action).contains("RUN", "VALIDATE");
    assertThat(valuation.valuationLines(runId, 0, 10).content()).singleElement()
        .satisfies(l -> assertThat((BigDecimal) l.get("unit_cost")).isEqualByComparingTo("500"));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM inventory.movement WHERE item_id = ? AND movement_type = "
        + "'REVALUATION'", Long.class, carcass)).isEqualTo(2);
  }

  @Test
  @Requirement({"EXT-0174", "EXT-0144"})
  void expiryEventsAndCorrectionsAreRecorded() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    LocalDate today = LocalDate.now();
    users.as(actors.storekeeper());
    UUID soon = stock.receive(receipt(carcass, unique("S"), today.plusDays(2), today.minusDays(7)));
    UUID stale = stock.receive(receipt(carcass, unique("X"), today.plusDays(1), today.minusDays(8)));
    // the lot expires (date moved by the test: an expired lot cannot be received)
    jdbc.update("UPDATE inventory.lot SET expiry_date = ? WHERE id = ?", today.minusDays(1), stale);

    users.as(unique("rq"), "QUALITY_MANAGER");
    assertThat(expiry.processNow(site.company())).isEqualTo(3);
    assertThat(expiry.processNow(site.company())).as("each event is recorded once").isZero();
    assertThat(stock.lot(stale).orElseThrow().status()).isEqualTo("BLOCKED");
    assertThat(expiry.history(site.company(), null, null, null, null, 0, 50).content())
        .extracting(e -> e.get("event_type")).containsExactlyInAnyOrder("ALERT", "EXPIRED", "BLOCKED");

    // correction of the expiry date: justified, within the shelf life, validated by another quality user
    String ku = unique("kuq");
    users.as(ku, "KEY_USER_QUALITY");
    assertThatThrownBy(() -> expiry.requestChange(soon, today.plusDays(5), "court")).hasMessage("REASON_REQUIRED");
    assertThatThrownBy(() -> expiry.requestChange(soon, today.plusDays(9),
        "Prolongation demandée par la production")).hasMessage("INV_EXPIRY_BEYOND_SHELF_LIFE");
    UUID change = (UUID) expiry.requestChange(soon, today.plusDays(1),
        "Rupture de la chaîne du froid constatée : DLC raccourcie").get("id");
    assertThatThrownBy(() -> expiry.approveChange(change, null)).hasMessage("SOD_INV_EXPIRY_CHANGE");
    users.as(unique("rq2"), "QUALITY_MANAGER");
    assertThat(expiry.approveChange(change, "Accord qualité").get("status")).isEqualTo("APPROVED");
    assertThat(stock.lot(soon).orElseThrow().expiryDate()).isEqualTo(today.plusDays(1));
    // the corrected date raises a new alert
    assertThat(expiry.processNow(site.company())).isEqualTo(1);
    Map<String, Object> lotHistory = expiry.lotHistory(soon);
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> events = (List<Map<String, Object>>) lotHistory.get("events");
    assertThat(events).extracting(e -> e.get("event_type")).containsExactly("ALERT", "CHANGED", "ALERT");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM inventory.movement WHERE lot_id = ? AND source_type = "
        + "'ExpiryChange'", Long.class, soon)).isEqualTo(1);
    assertThat(lots.trace(soon)).containsKey("movements");
  }
}
