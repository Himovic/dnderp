package dz.dnd.erp.warehouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.inventory.InventoryIntegrationTest;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptCommand;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptLineCommand;
import dz.dnd.erp.testsupport.Requirement;
import dz.dnd.erp.warehouse.internal.LabelService;
import dz.dnd.erp.warehouse.internal.PickingService;
import dz.dnd.erp.warehouse.internal.PickingService.ControlEntry;
import dz.dnd.erp.warehouse.internal.PickingService.PickEntry;
import dz.dnd.erp.warehouse.internal.TaskService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class WarehouseIT extends InventoryIntegrationTest {

  @Autowired
  TaskService tasks;
  @Autowired
  PickingService picking;
  @Autowired
  LabelService labels;

  /** Receives and releases a lot; it waits on the quarantine location with an open putaway task. */
  private UUID releasedLot(UUID carcass, UUID supplier, String number, int pieces, String weight, int days) {
    return receiveCarcasses(carcass, supplier, number, pieces, weight, LocalDate.now().plusDays(days), true);
  }

  private Map<String, Object> putawayTask(UUID lot) {
    return tasks.tasks(site.company(), "PUTAWAY", "OPEN", 0, 50).content().stream()
        .filter(t -> lot.equals(t.get("lot_id"))).findFirst().orElseThrow();
  }

  @Test
  @Requirement({"SCE-017", "STK-051", "EXT-0149", "EXT-0150"})
  void receivedLotGetsAPutawayTaskToACompatibleColdRoomConfirmedByScanAndALabel() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID lot = releasedLot(carcass, supplier(site.company(), "Abattoir"), unique("P"), 3, "840", 8);
    users.as(actors.storekeeper());
    Map<String, Object> task = putawayTask(lot);
    assertThat(task.get("from_location_code")).isEqualTo("QUAR-01");
    assertThat((String) task.get("to_location_code")).as("fresh goods go to a fresh cold room").startsWith("CF01-");

    // violation: a frozen room is refused for a fresh item; nominal: the suggested location is scanned
    assertThatThrownBy(() -> tasks.confirm((UUID) task.get("id"), "CF09-01", null, null, "scan-0"))
        .hasMessage("WMS_TEMPERATURE_CLASS");
    Map<String, Object> done = tasks.confirm((UUID) task.get("id"), (String) task.get("to_location_code"), null,
        null, "scan-1");
    assertThat(done.get("status")).isEqualTo("DONE");
    assertThat(tasks.confirm((UUID) task.get("id"), "CF09-01", null, null, "scan-1").get("status"))
        .as("a re-sent confirmation is idempotent").isEqualTo("DONE");
    assertThat(qty(lot, (UUID) task.get("to_location"))).isEqualByComparingTo("3");

    // GS1-128 label: SSCC with a valid check digit, lot and weight in the element string; ZPL and PDF outputs
    Map<String, Object> label = labels.create(site.company(), new LabelService.LabelCommand(lot, new BigDecimal("3"),
        new BigDecimal("840")));
    String sscc = (String) label.get("sscc");
    assertThat(sscc).hasSize(18).startsWith("36130000");
    assertThat((String) label.get("human_readable")).startsWith("(00)" + sscc).contains("(3103)840000")
        .contains("(10)" + stock.lot(lot).orElseThrow().lotNumber());
    UUID labelId = (UUID) label.get("id");
    assertThat(labels.zpl(labelId)).contains("^BCN").contains(sscc);
    assertThat(new String(labels.pdf(labelId), StandardCharsets.ISO_8859_1)).startsWith("%PDF-1.4").endsWith("%%EOF\n");
  }

  @Test
  @Requirement({"SCE-018", "SCE-019", "SCE-020", "VEN-033", "VEN-034", "EXT-0367"})
  void pickListIsAllocatedFefoPickedByScanControlledByAnotherUserAndShippedWithItsCostPosted() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID supplier = supplier(site.company(), "Abattoir");
    String lateNumber = unique("LATE");
    String earlyNumber = unique("EARLY");
    UUID late = releasedLot(carcass, supplier, lateNumber, 3, "840", 9);
    UUID early = releasedLot(carcass, supplier, earlyNumber, 3, "840", 4);
    users.as(actors.storekeeper());
    for (UUID lot : List.of(late, early)) {
      Map<String, Object> t = putawayTask(lot);
      tasks.confirm((UUID) t.get("id"), (String) t.get("to_location_code"), null, null, null);
    }

    UUID pl = picking.createPickList(site.company(), "SalesOrder", unique("SO"), "Grossiste Centre",
        site.loc("QUAI-01"), List.of(new WarehouseOrders.PickRequestLine(carcass, new BigDecimal("2"))));
    Map<String, Object> list = picking.get(pl);
    assertThat(lines(list)).singleElement().satisfies(l -> assertThat(l.get("lot_number")).isEqualTo(earlyNumber));
    Map<String, Object> line = lines(list).get(0);
    UUID lineId = (UUID) line.get("id");
    String location = (String) line.get("location_code");

    // SCE-019: wrong location or wrong lot (later DLC) scanned is refused; the FEFO lot is picked with its weight
    assertThatThrownBy(() -> picking.pick(lineId, new PickEntry("CF01-03", earlyNumber, new BigDecimal("2"),
        new BigDecimal("560"), null))).hasMessage("WMS_WRONG_LOCATION");
    assertThatThrownBy(() -> picking.pick(lineId, new PickEntry(location, lateNumber, new BigDecimal("2"),
        new BigDecimal("560"), null))).hasMessage("WMS_WRONG_LOT");
    assertThat(picking.pick(lineId, new PickEntry(location, earlyNumber, new BigDecimal("2"), new BigDecimal("561"),
        "pick-1")).get("status")).isEqualTo("PICKED");

    // SCE-020: the picker cannot control; the controller sees no picked quantities and a difference blocks
    assertThatThrownBy(() -> picking.control(pl, List.of(new ControlEntry(lineId, earlyNumber, new BigDecimal("2"),
        new BigDecimal("561"))))).hasMessage("ACCESS_DENIED");
    String lead = unique("lead");
    users.as(lead, "WAREHOUSE_TEAM_LEAD");
    assertThat(lines(picking.get(pl)).get(0)).doesNotContainKey("picked_primary");
    assertThatThrownBy(() -> picking.control(pl, List.of(new ControlEntry(lineId, earlyNumber, new BigDecimal("1"),
        new BigDecimal("280"))))).hasMessage("WMS_CONTROL_MISMATCH");
    assertThat(picking.control(pl, List.of(new ControlEntry(lineId, earlyNumber, new BigDecimal("2"),
        new BigDecimal("561.5")))).get("status")).isEqualTo("CONTROLLED");

    BigDecimal before = stockValue(site.company(), "31");
    Map<String, Object> shipped = picking.ship(pl, "PROD");
    assertThat(shipped.get("status")).isEqualTo("SHIPPED");
    BigDecimal value = (BigDecimal) shipped.get("shipped_value");
    assertThat(value).isPositive().isEqualByComparingTo(before.subtract(stockValue(site.company(), "31")));
    assertThat(books(site.company(), "600")).isEqualByComparingTo(value);
    assertThat(stockValue(site.company(), "31")).isEqualByComparingTo(books(site.company(), "31"));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM inventory.reservation WHERE source_id = ? AND status = "
        + "'ACTIVE'", Long.class, pl.toString())).isZero();
  }

  @Test
  @Requirement({"SCE-021"})
  void crossDockedGoodsAreShippedFromTheReceivingDockWithoutPutaway() {
    newSite("5000000", "1000000");
    UUID film = packaging(site.company());
    UUID supplier = supplier(site.company(), "Emballages");
    UUID po = order(site.company(), film, supplier, "500", null, "10");
    users.as(actors.storekeeper());
    receipts.receive(po, new ReceiptCommand(null, "BL-XD", List.of(new ReceiptLineCommand(firstPoLine(po),
        new BigDecimal("500"), null, null, null, site.loc("QUAI-02")))));
    assertThat(tasks.tasks(site.company(), "PUTAWAY", "OPEN", 0, 50).content()).hasSize(1);

    UUID pl = picking.crossDock(site.company(), site.loc("QUAI-02"), "TransferOrder", unique("TO"), "Magasin",
        List.of(new WarehouseOrders.PickRequestLine(film, new BigDecimal("300"))));
    assertThat(picking.get(pl).get("cross_dock")).isEqualTo(true);
    assertThat(tasks.tasks(site.company(), "PUTAWAY", "OPEN", 0, 50).content()).as("putaway no longer needed")
        .isEmpty();
    UUID lineId = (UUID) lines(picking.get(pl)).get(0).get("id");
    picking.pick(lineId, new PickEntry("QUAI-02", "-", new BigDecimal("300"), null, null));
    users.as(unique("lead"), "WAREHOUSE_TEAM_LEAD");
    picking.control(pl, List.of(new ControlEntry(lineId, null, new BigDecimal("300"), null)));
    assertThat(picking.ship(pl, "PROD").get("status")).isEqualTo("SHIPPED");
    UUID lot = stock.lotByNumber(site.company(), film, "-").orElseThrow().id();
    assertThat(qty(lot, site.loc("QUAI-02"))).isEqualByComparingTo("200");
  }
}
