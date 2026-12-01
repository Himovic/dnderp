package dz.dnd.erp.production;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.internal.item.Item;
import dz.dnd.erp.production.internal.ProductionService;
import dz.dnd.erp.production.internal.ProductionService.BomLine;
import dz.dnd.erp.sales.SalesIntegrationTest;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ProductionOrderIT extends SalesIntegrationTest {

  @Autowired
  ProductionService production;

  /** By-product sold by the kilo (no catch weight). */
  protected UUID bones() {
    users.as(unique("buyer-md"), "BUYER");
    Item i = items.create(site.company(), unique("OS"), new Item.Attributes("Os de bœuf", null, null, "BY_PRODUCT",
        "KG", "KG", "KG", false, BigDecimal.ONE, null, "FRESH", BigDecimal.ZERO, new BigDecimal("4"), 3, "DLC", true,
        "FEFO", "TVA19", "SOUSPRODUIT"), List.of(), List.of());
    items.submit(i.getId());
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    items.validateItem(i.getId());
    users.clear();
    return i.getId();
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Map<String, Object> m, String key) {
    return (List<Map<String, Object>>) m.get(key);
  }

  @Test
  @Requirement({"D04", "SCE-023", "SCE-024", "SCE-025", "SCE-026", "PRO-084", "PRO-085", "PRO-086", "PRO-088",
      "PRO-089", "PRO-090", "PRO-091", "PRO-092", "PRO-093", "PRO-094", "PRO-095", "PRO-096", "EXT-0181", "EXT-0182",
      "EXT-0183", "EXT-0184", "EXT-0185", "EXT-0186", "EXT-0187", "EXT-0188", "EXT-0189", "EXT-0193", "EXT-0194",
      "EXT-0195", "EXT-0196", "EXT-0197", "EXT-0198", "EXT-0199", "EXT-0200", "EXT-0201", "EXT-0202", "EXT-0203",
      "EXT-0204", "EXT-0205", "EXT-0206", "EXT-0207", "EXT-0208", "EXT-0209", "EXT-0210", "EXT-0211", "EXT-0212",
      "EXT-0213", "EXT-0214", "EXT-0215", "EXT-0216", "EXT-0217", "EXT-0218", "EXT-0219", "EXT-0220", "EXT-0221",
      "EXT-0222", "EXT-0223", "EXT-0224", "EXT-0225"})
  void cuttingOrderIsLaunchedConsumedDeclaredInQuarantineAndClosedWithItsYieldAndVariance() {
    newSalesSite();
    UUID carcass = carcass(site.company());
    UUID bones = bones();
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    String carcassLot = unique("CARC");
    stock.receive(new StockService.Receipt(site.company(), carcass, carcassLot, LocalDate.now().plusDays(6), null,
        site.loc("CF01-03"), new BigDecimal("2"), new BigDecimal("560"), new BigDecimal("280000"), "31", "AVAILABLE",
        "OPENING", "test", null, "Opening", unique("op")));

    // BOM (inverse): validated by another user than its author; the author with both duties is refused
    String kuProd = unique("ku-prod");
    users.as(kuProd, "KEY_USER_PRODUCTION");
    UUID wc = production.addWorkcenter(site.company(), unique("DEC"), "Salle de découpe", new BigDecimal("8"),
        new BigDecimal("2500"));
    UUID bom = production.createBom(site.company(), new ProductionService.BomCommand(unique("DECOUPE"),
        "Découpe carcasse bovine", "DISASSEMBLY", carcass, BigDecimal.ONE, List.of(
            new BomLine(carcass, "INPUT", BigDecimal.ONE, null, null, true),
            new BomLine(cut, "OUTPUT", new BigDecimal("39"), new BigDecimal("0.70"), new BigDecimal("0.85"), null),
            new BomLine(bones, "BYPRODUCT", new BigDecimal("56"), new BigDecimal("0.20"), new BigDecimal("0.15"), null),
            new BomLine(null, "WASTE", BigDecimal.ZERO, new BigDecimal("0.10"), BigDecimal.ZERO, null)),
        List.of(new ProductionService.BomOperation(10, "Découpe et parage", wc, new BigDecimal("120")))));
    assertThatThrownBy(() -> production.validateBom(bom)).hasMessage("SOD_P2PR_BOM_APPROVAL");
    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    production.validateBom(bom);

    // PCI 2: creation by the planner, launch by another user; critical shortage refused
    String planner = unique("plan");
    users.as(planner, "PRODUCTION_PLANNER");
    UUID tooBig = production.createOrder(site.company(), bom, new BigDecimal("5"), LocalDate.now(), "PROD");
    UUID order = production.createOrder(site.company(), bom, new BigDecimal("2"), LocalDate.now(), "PROD");
    assertThatThrownBy(() -> production.release(order)).hasMessage("SOD_P2PR_ORDER_LAUNCH");
    String lead = unique("lead");
    users.as(lead, "PRODUCTION_LEAD");
    assertThatThrownBy(() -> production.release(tooBig)).hasMessage("PRD_MISSING_COMPONENTS");
    assertThat(production.release(order).get("status")).isEqualTo("RELEASED");

    // PCI 3: the storekeeper issues the reserved lot, weighed; posted to work in progress
    users.as(actors.storekeeper(), "STOREKEEPER");
    production.consume(order, carcass, carcassLot, site.loc("CF01-03"), new BigDecimal("2"), new BigDecimal("560"));
    assertThat(books(site.company(), "33")).isEqualByComparingTo("280000");

    // PCI 4/5: declarations by the workshop; outputs in quarantine; undeclared loss refused
    users.as(lead, "PRODUCTION_LEAD");
    Map<String, Object> o = production.declare(order, new ProductionService.Declaration("OUTPUT", cut, new BigDecimal(
        "78"), new BigDecimal("390"), null, null));
    production.declare(order, new ProductionService.Declaration("OUTPUT", bones, new BigDecimal("110"), null, null,
        null));
    production.declare(order, new ProductionService.Declaration("DOWNTIME", null, null, null, 25,
        "Panne de la scie à ruban"));
    assertThatThrownBy(() -> production.complete(order)).hasMessage("PRD_UNDECLARED_LOSS");
    production.declare(order, new ProductionService.Declaration("SCRAP", null, null, new BigDecimal("55"), null,
        "Gras et parures non valorisables"));
    o = production.complete(order);
    assertThat(o.get("status")).isEqualTo("COMPLETED");
    UUID cutLot = (UUID) list(o, "declarations").get(0).get("lot_id");
    assertThat(stock.lot(cutLot).orElseThrow().status()).as("released by quality only").isEqualTo("QUARANTINE");

    // PCI 6: financial closing by management control only; WIP cleared, variance posted
    assertThatThrownBy(() -> production.close(order)).hasMessage("ACCESS_DENIED");
    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    Map<String, Object> closed = production.close(order);
    assertThat(closed.get("status")).isEqualTo("CLOSED");
    assertThat((BigDecimal) closed.get("yield_pct")).isEqualByComparingTo("89.286");
    assertThat((BigDecimal) closed.get("standard_yield_pct")).isEqualByComparingTo("90");
    assertThat(books(site.company(), "33")).isEqualByComparingTo("0");
    assertThat(production.yields(site.company(), null, null)).extracting(y -> y.get("number"))
        .contains(closed.get("number"));

    // SCE-025: genealogy both ways
    UUID carcassLotId = stock.lotByNumber(site.company(), carcass, carcassLot).orElseThrow().id();
    assertThat(list(production.genealogy(cutLot), "upstream")).extracting(g -> g.get("lot_id")).contains(carcassLotId);
    assertThat(list(production.genealogy(carcassLotId), "downstream")).extracting(g -> g.get("lot_id"))
        .contains(cutLot);
  }
}
