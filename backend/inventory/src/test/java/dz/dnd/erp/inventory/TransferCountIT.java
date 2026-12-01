package dz.dnd.erp.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.inventory.internal.CountService.CountEntry;
import dz.dnd.erp.inventory.internal.TransferService.ReceivedLine;
import dz.dnd.erp.inventory.internal.TransferService.TransferLine;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransferCountIT extends InventoryIntegrationTest {

  private UUID storedLot(UUID carcass, String number, int pieces, String weight) {
    UUID lot = receiveCarcasses(carcass, supplier(site.company(), "Abattoir"), number, pieces, weight,
        LocalDate.now().plusDays(8), true);
    users.as(actors.storekeeper());
    inventory.relocate(site.company(), carcass, lot, site.loc("QUAR-01"), site.loc("CF01-01"),
        new BigDecimal(pieces), new BigDecimal(weight));
    users.clear();
    return lot;
  }

  @Test
  @Requirement({"STK-056", "SCE-013", "EXT-0160", "EXT-0161", "EXT-0162"})
  void interSiteTransferIsShippedFefoReceivedAndATransitLossIsPostedWithItsReason() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID lot = storedLot(carcass, unique("TR"), 6, "1680");
    users.as(actors.storekeeper());
    assertThatThrownBy(() -> transfers.create(site.company(), site.coldStore(), site.loc("CF01-02"), null,
        List.of(new TransferLine(carcass, BigDecimal.ONE)))).hasMessage("INV_TRANSFER_SAME_WAREHOUSE");
    UUID t = transfers.create(site.company(), site.coldStore(), site.loc("MAG-01"), "16-123-45",
        List.of(new TransferLine(carcass, new BigDecimal("4"))));
    Map<String, Object> shipped = transfers.ship(t);
    assertThat(shipped.get("status")).isEqualTo("IN_TRANSIT");
    assertThat(qty(lot, site.loc("CF01-01"))).isEqualByComparingTo("2");
    UUID line = (UUID) lines(shipped).get(0).get("id");
    BigDecimal shippedWeight = (BigDecimal) lines(shipped).get(0).get("shipped_secondary");
    assertThat(shippedWeight).isEqualByComparingTo("1120");

    // SoD INV_TRANSFER_RECEIPT: the shipper does not confirm the receipt; the shop storekeeper does
    assertThatThrownBy(() -> transfers.receive(t, List.of(), "PROD", null)).hasMessage("SOD_INV_TRANSFER_RECEIPT");
    users.as(unique("shop-store"), "STOREKEEPER");
    // violation: a shortage on receipt without a reason is refused
    assertThatThrownBy(() -> transfers.receive(t, List.of(new ReceivedLine(line, new BigDecimal("3"),
        new BigDecimal("840"))), "PROD", null)).hasMessage("INV_TRANSIT_LOSS_REASON_REQUIRED");
    BigDecimal before = stockValue(site.company(), "31");
    Map<String, Object> received = transfers.receive(t, List.of(new ReceivedLine(line, new BigDecimal("3"),
        new BigDecimal("840"))), "PROD", "Une carcasse endommagée au déchargement");
    assertThat(received.get("status")).isEqualTo("RECEIVED");
    assertThat(qty(lot, site.loc("MAG-01"))).isEqualByComparingTo("3");
    BigDecimal loss = before.subtract(stockValue(site.company(), "31"));
    assertThat(loss).isPositive();
    assertThat(books(site.company(), "603")).isEqualByComparingTo(loss);
    assertThat(stockValue(site.company(), "31")).isEqualByComparingTo(books(site.company(), "31"));
  }

  @Test
  @Requirement({"STK-057", "STK-059", "STK-063", "SCE-014", "EXT-0163", "EXT-0164", "EXT-0165", "EXT-0166",
      "EXT-0167", "EXT-0168"})
  void blindCycleCountIsValidatedByAnotherUserAndTheDifferenceIsPosted() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID lot = storedLot(carcass, unique("CC"), 5, "1400");
    // the controller organises the count, the storekeeper counts blind
    String organiser = unique("cdg-org");
    users.as(organiser, "MANAGEMENT_CONTROLLER");
    UUID session = counts.open(site.company(), site.coldStore(), "CF01", "CYCLE", true);
    users.as(actors.storekeeper());
    Map<String, Object> sheet = counts.get(session);
    assertThat(sheet.get("blindHidden")).isEqualTo(true);
    assertThat(lines(sheet)).singleElement().satisfies(l -> assertThat(l).doesNotContainKey("expected_primary"));
    UUID lineId = (UUID) lines(sheet).get(0).get("id");
    counts.record(session, List.of(new CountEntry(lineId, null, null, null, new BigDecimal("4"),
        new BigDecimal("1120"), "T1")));

    // SoD INV_ADJUSTMENT: the organiser of the count cannot validate its differences, another controller does
    assertThatThrownBy(() -> counts.validate(session, "PROD")).as("the storekeeper has no validation right")
        .hasMessage("ACCESS_DENIED");
    users.as(organiser, "MANAGEMENT_CONTROLLER");
    assertThatThrownBy(() -> counts.validate(session, "PROD")).hasMessage("SOD_INV_ADJUSTMENT");
    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    Map<String, Object> result = counts.validate(session, "PROD");
    assertThat(result.get("adjustedLines")).isEqualTo(1);
    assertThat(qty(lot, site.loc("CF01-01"))).isEqualByComparingTo("4");
    BigDecimal net = (BigDecimal) result.get("netValue");
    assertThat(net).isNegative();
    assertThat(books(site.company(), "603")).isEqualByComparingTo(net.negate());
    assertThat(stockValue(site.company(), "31")).isEqualByComparingTo(books(site.company(), "31"));
    assertThatThrownBy(() -> counts.record(session, List.of())).hasMessage("INV_COUNT_CLOSED");
  }

  @Test
  @Requirement({"STK-058", "SCE-022"})
  void annualCountSynchronisedFromMobileIsIdempotentAndLargeDifferencesNeedTheDirection() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    String number = unique("AN");
    storedLot(carcass, number, 5, "1400");
    users.as(actors.storekeeper());
    UUID session = counts.open(site.company(), site.coldStore(), null, "ANNUAL", true);
    UUID lineId = (UUID) lines(counts.get(session)).get(0).get("id");
    // offline terminal: the same batch synchronised twice is applied once; a lot found elsewhere is added
    List<CountEntry> batch = List.of(new CountEntry(lineId, null, null, null, new BigDecimal("5"),
        new BigDecimal("1400"), "TERM1-1"), new CountEntry(null, carcass, number, site.loc("CF01-03"),
        new BigDecimal("1"), new BigDecimal("280"), "TERM1-2"));
    assertThat(counts.record(session, batch)).containsEntry("applied", 2).containsEntry("duplicates", 0);
    assertThat(counts.record(session, batch)).containsEntry("applied", 0).containsEntry("duplicates", 2);
    assertThat(lines(counts.get(session))).hasSize(2);

    // INV_ADJUSTMENT_VALUE: above the (lowered) company threshold the controller is refused, the Direction validates
    threshold(site.company(), "INV_ADJUSTMENT_VALUE", "1000");
    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    assertThatThrownBy(() -> counts.validate(session, "PROD")).hasMessage("INV_ADJUSTMENT_VALUE");
    users.as(unique("dg"), "EXECUTIVE");
    assertThat((BigDecimal) counts.validate(session, "PROD").get("netValue")).isPositive();
  }
}
