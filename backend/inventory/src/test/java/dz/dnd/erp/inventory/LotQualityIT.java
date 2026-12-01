package dz.dnd.erp.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LotQualityIT extends InventoryIntegrationTest {

  private UUID storedLot(UUID carcass, UUID supplier, String number, LocalDate expiry) {
    UUID lot = receiveCarcasses(carcass, supplier, number, 4, "1120", expiry, true);
    users.as(actors.storekeeper());
    inventory.relocate(site.company(), carcass, lot, site.loc("QUAR-01"), site.loc("CF01-01"), new BigDecimal("4"),
        new BigDecimal("1120"));
    users.clear();
    return lot;
  }

  @Test
  @Requirement({"SCE-015", "EXT-0154", "EXT-0155", "EXT-0156", "EXT-0152", "EXT-0153"})
  void blockedLotLeavesItsAllocationsAndReleaseNeedsTwoDistinctQualityValidators() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID lot = storedLot(carcass, supplier(site.company(), "Abattoir"), unique("B"), LocalDate.now().plusDays(8));
    users.as(actors.storekeeper());
    stock.reserve(site.company(), carcass, new BigDecimal("2"), "SalesOrder", "SO-B");

    // Q2R PCI 2: logistics has no right on the quality status
    assertThatThrownBy(() -> lots.block(lot, "Suspicion de rupture de la chaîne du froid")).hasMessage("ACCESS_DENIED");
    String agent = unique("qa-agent");
    users.as(agent, "QUALITY_MANAGER");
    lots.block(lot, "Suspicion de rupture de la chaîne du froid");
    assertThat(stock.lot(lot).orElseThrow().status()).isEqualTo("BLOCKED");
    assertThat(jdbc.queryForObject("SELECT status FROM inventory.reservation WHERE source_id = 'SO-B'", String.class))
        .as("a blocked lot leaves every allocation").isEqualTo("CANCELLED");
    assertThat(stock.available(site.company(), carcass)).isEmpty();
    assertThatThrownBy(() -> stock.issue(site.company(), carcass, lot, site.loc("CF01-01"), BigDecimal.ONE,
        new BigDecimal("280"), null, null, "x")).hasMessage("INV_LOT_NOT_AVAILABLE");

    // Q2R PCI 3: the agent who isolated the lot does not decide its fate
    assertThatThrownBy(() -> lots.release(lot, "ok")).hasMessage("SOD_Q2R_ISOLATION_DECISION");
    String qa1 = unique("qa1");
    users.as(qa1, "QUALITY_MANAGER");
    assertThat(lots.release(lot, "Analyses conformes")).isEqualTo("BLOCKED_RELEASE_PENDING");
    assertThat(stock.lot(lot).orElseThrow().status()).as("one validation is not enough").isEqualTo("BLOCKED");
    assertThatThrownBy(() -> lots.release(lot, "encore moi")).hasMessage("SOD_Q2R_RELEASE_DOUBLE_VALIDATION");
    users.as(unique("qa2"), "KEY_USER_QUALITY");
    assertThat(lots.release(lot, "Contre-visa")).isEqualTo("AVAILABLE");
    assertThat(stock.available(site.company(), carcass)).hasSize(1);
  }

  @Test
  @Requirement({"STK-062", "SCE-016", "EXT-0172", "EXT-0173", "EXT-0146", "EXT-0147"})
  void lotsCloseToExpiryAreListedAndExpiredLotsAreNotAllocatable() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID supplier = supplier(site.company(), "Abattoir");
    String soon = unique("SOON");
    UUID near = storedLot(carcass, supplier, soon, LocalDate.now().plusDays(2));
    storedLot(carcass, supplier, unique("FAR"), LocalDate.now().plusDays(9));
    users.as(actors.storekeeper());
    List<Map<String, Object>> expiring = lots.expiring(site.company(), 5);
    assertThat(expiring).extracting(m -> m.get("lot_number")).containsExactly(soon);
    assertThat(((Number) expiring.get(0).get("days_left")).intValue()).isEqualTo(2);

    // a minimum remaining shelf life (parameter) excludes the lot from allocation
    jdbc.update("INSERT INTO platform.parameter (id, param_key, company_id, value_type, param_value, valid_from, "
        + "created_at, created_by, updated_at, updated_by) VALUES (gen_random_uuid(), 'inventory.min-remaining-days', ?, "
        + "'INTEGER', '3', ?, now(), 't', now(), 't')", site.company(), LocalDate.now().minusDays(1));
    assertThat(stock.available(site.company(), carcass)).extracting(StockService.StockLine::lotId)
        .doesNotContain(near);
  }

  @Test
  @Requirement({"D03", "STK-054", "EXT-0175", "EXT-0176", "EXT-0177", "PRO-092"})
  void lotTraceShowsOriginMovementsAndDownstreamDocumentsAndScrapAboveThresholdIsReservedToDirection() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID lot = storedLot(carcass, supplier(site.company(), "Abattoir"), unique("T"), LocalDate.now().plusDays(8));
    users.as(actors.storekeeper());
    stock.reserve(site.company(), carcass, BigDecimal.ONE, "SalesOrder", "SO-T");
    stock.issue(site.company(), carcass, lot, site.loc("CF01-01"), BigDecimal.ONE, new BigDecimal("281"),
        "SalesOrder", "SO-T", "Livraison");

    // scrap: above the threshold (company rule lowered to 1 000 DA) only the Direction can destroy
    threshold(site.company(), "INV_SCRAP_THRESHOLD", "1000");
    assertThatThrownBy(() -> lots.scrap(lot, site.loc("CF01-01"), BigDecimal.ONE, new BigDecimal("280"), "PROD",
        "Emballage percé, produit souillé")).hasMessage("INV_SCRAP_THRESHOLD");
    users.as(unique("dg"), "EXECUTIVE");
    BigDecimal value = lots.scrap(lot, site.loc("CF01-01"), BigDecimal.ONE, new BigDecimal("280"), "PROD",
        "Emballage percé, produit souillé");
    assertThat(value).isPositive();
    assertThat(books(site.company(), "603")).isEqualByComparingTo(value);

    users.as(actors.quality());
    Map<String, Object> trace = lots.trace(lot);
    assertThat(trace.get("origin_type")).isEqualTo("PURCHASE");
    assertThat(trace.get("origin_ref")).asString().isNotBlank();
    assertThat(list(trace, "movements")).extracting(m -> m.get("movement_type"))
        .contains("RECEIPT", "STATUS", "RELOCATION", "ISSUE", "SCRAP");
    assertThat(list(trace, "downstream")).extracting(m -> m.get("source_id")).contains("SO-T");
  }

  @Test
  @Requirement({"QUA-101"})
  @Requirement(value = {"EXT-0151"}, partial = true)
  void nonConformingLotIsIsolatedInTheNcZone() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID lot = storedLot(carcass, supplier(site.company(), "Abattoir"), unique("NC"), LocalDate.now().plusDays(8));
    users.as(actors.quality());
    lots.declareNonConforming(lot, "Contamination détectée au contrôle de surface");
    assertThat(stock.lot(lot).orElseThrow().status()).isEqualTo("NC");
    assertThat(qty(lot, site.loc("NC-01"))).isEqualByComparingTo("4");
    assertThat(qty(lot, site.loc("CF01-01"))).isEqualByComparingTo("0");
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Map<String, Object> m, String key) {
    return (List<Map<String, Object>>) m.get(key);
  }
}
