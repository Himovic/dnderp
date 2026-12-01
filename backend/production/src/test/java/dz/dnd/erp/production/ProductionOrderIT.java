package dz.dnd.erp.production;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.internal.item.Item;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.production.internal.ProductionService;
import dz.dnd.erp.production.internal.ProductionService.BomLine;
import dz.dnd.erp.production.internal.ScaleService;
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

  /** Validated cutting BOM of a carcass into cuts and bones, with 2 carcasses (560 kg) in stock. */
  private UUID cuttingBom(UUID carcass, UUID bones, String carcassLot) {
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    stock.receive(new StockService.Receipt(site.company(), carcass, carcassLot, LocalDate.now().plusDays(6), null,
        site.loc("CF01-03"), new BigDecimal("2"), new BigDecimal("560"), new BigDecimal("280000"), "31", "AVAILABLE",
        "OPENING", "test", null, "Opening", unique("op")));
    users.as(unique("ku-prod"), "KEY_USER_PRODUCTION");
    UUID bom = production.createBom(site.company(), new ProductionService.BomCommand(unique("DECOUPE"),
        "Découpe carcasse bovine", "DISASSEMBLY", carcass, BigDecimal.ONE, List.of(
            new BomLine(carcass, "INPUT", BigDecimal.ONE, null, null, true),
            new BomLine(cut, "OUTPUT", new BigDecimal("39"), new BigDecimal("0.70"), new BigDecimal("0.85"), null),
            new BomLine(bones, "BYPRODUCT", new BigDecimal("56"), new BigDecimal("0.20"), new BigDecimal("0.15"), null),
            new BomLine(null, "WASTE", BigDecimal.ZERO, new BigDecimal("0.10"), BigDecimal.ZERO, null)), List.of()));
    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    production.validateBom(bom);
    return bom;
  }

  @Test
  @Requirement({"PRO-097"})
  void subcontractingOrderIssuesComponentsToAValidatedSupplierAndCapitalisesTheServiceInTheOutputs() {
    newSalesSite();
    UUID carcass = carcass(site.company());
    UUID bones = bones();
    String carcassLot = unique("CARC");
    UUID bom = cuttingBom(carcass, bones, carcassLot);
    UUID subcontractor = supplier(site.company(), "Découpe sous-traitée");
    UUID notASupplier = customer("1000000");

    String planner = unique("plan");
    users.as(planner, "PRODUCTION_PLANNER");
    assertThatThrownBy(() -> production.createSubcontractOrder(site.company(), bom, new BigDecimal("2"), null, "PROD",
        notASupplier, new BigDecimal("15000"), null)).isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> production.createSubcontractOrder(site.company(), bom, new BigDecimal("2"), null, "PROD",
        subcontractor, null, null)).hasMessage("PRD_SERVICE_PRICE_REQUIRED");
    UUID order = production.createSubcontractOrder(site.company(), bom, new BigDecimal("2"), null, "PROD",
        subcontractor, new BigDecimal("15000"), "BC-ST-1");
    // the launch controls of an internal order apply (another user than the creator)
    assertThatThrownBy(() -> production.release(order)).hasMessage("SOD_P2PR_ORDER_LAUNCH");
    String lead = unique("lead");
    users.as(lead, "PRODUCTION_LEAD");
    production.release(order);
    users.as(actors.storekeeper(), "STOREKEEPER");
    production.consume(order, carcass, carcassLot, site.loc("CF01-03"), new BigDecimal("2"), new BigDecimal("560"));

    // outputs returned by the subcontractor: the service is accrued (408) and capitalised in their cost
    users.as(lead, "PRODUCTION_LEAD");
    production.declare(order, new ProductionService.Declaration("OUTPUT", cut, new BigDecimal("78"),
        new BigDecimal("392"), null, null));
    Map<String, Object> o = production.declare(order, new ProductionService.Declaration("OUTPUT", bones,
        new BigDecimal("112"), null, null, null));
    assertThat((BigDecimal) o.get("service_value")).isEqualByComparingTo("30000");
    assertThat(books(site.company(), "408")).isEqualByComparingTo("-30000");
    assertThat((BigDecimal) o.get("output_value")).isEqualByComparingTo("310000");
    assertThat(o.get("subcontractor_name")).asString().contains("Découpe sous-traitée");
    production.declare(order, new ProductionService.Declaration("SCRAP", null, null, new BigDecimal("56"), null,
        "Déchets de découpe chez le sous-traitant"));
    production.complete(order);
    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    production.close(order);
    assertThat(books(site.company(), "33")).isEqualByComparingTo("0");
  }

  @Autowired
  ScaleService scales;

  @Test
  @Requirement(value = {"PRO-089", "PRO-090", "QUA-101"}, partial = true)
  void weightsComeFromACalibratedScaleReadingUsedOnceAndTypedWeightsCanBeRefused() {
    newSalesSite();
    UUID carcass = carcass(site.company());
    UUID bones = bones();
    String carcassLot = unique("CARC");
    UUID bom = cuttingBom(carcass, bones, carcassLot);
    users.as(unique("ku-prod"), "KEY_USER_PRODUCTION");
    UUID scale = scales.addScale(site.company(), unique("BAL"), "Balance au sol", null, new BigDecimal("600"),
        LocalDate.now().minusYears(2), 365);
    String lead = unique("lead");
    users.as(lead, "PRODUCTION_LEAD");
    // calibration overdue: reading refused until quality records a calibration
    assertThatThrownBy(() -> scales.record(scale, new BigDecimal("570"), BigDecimal.TEN, true))
        .hasMessage("PRD_SCALE_CALIBRATION_OVERDUE");
    assertThatThrownBy(() -> scales.calibrate(scale, LocalDate.now())).hasMessage("ACCESS_DENIED");
    users.as(unique("qa"), "QUALITY_MANAGER");
    scales.calibrate(scale, LocalDate.now());
    users.as(lead, "PRODUCTION_LEAD");
    assertThatThrownBy(() -> scales.record(scale, new BigDecimal("570"), BigDecimal.TEN, false))
        .hasMessage("PRD_SCALE_READING_INVALID");
    assertThatThrownBy(() -> scales.record(scale, new BigDecimal("700"), BigDecimal.TEN, true))
        .hasMessage("PRD_SCALE_READING_INVALID");

    String planner = unique("plan");
    users.as(planner, "PRODUCTION_PLANNER");
    UUID order = production.createOrder(site.company(), bom, new BigDecimal("2"), LocalDate.now(), "PROD");
    users.as(lead, "PRODUCTION_LEAD");
    production.release(order);
    // the company requires connected weighing: a typed weight is refused
    jdbc.update("INSERT INTO platform.control_rule (id, code, company_id, mode, description, created_at, created_by, "
        + "updated_at, updated_by) VALUES (gen_random_uuid(), 'PRD_SCALE_READING_REQUIRED', ?, 'BLOCK', 'test', now(), "
        + "'test', now(), 'test')", site.company());
    users.as(actors.storekeeper(), "STOREKEEPER");
    assertThatThrownBy(() -> production.consume(order, carcass, carcassLot, site.loc("CF01-03"), new BigDecimal("2"),
        new BigDecimal("560"))).hasMessage("PRD_SCALE_READING_REQUIRED");
    UUID reading = scales.record(scale, new BigDecimal("571.5"), new BigDecimal("11.5"), true);
    Map<String, Object> o = production.consume(order, carcass, carcassLot, site.loc("CF01-03"), new BigDecimal("2"),
        new BigDecimal("999"), reading);
    assertThat((BigDecimal) o.get("input_weight")).as("the scale wins over the typed weight").isEqualByComparingTo(
        "560");
    users.as(lead, "PRODUCTION_LEAD");
    assertThatThrownBy(() -> production.declare(order, new ProductionService.Declaration("OUTPUT", cut,
        new BigDecimal("78"), new BigDecimal("390"), null, null, reading))).hasMessage("PRD_SCALE_READING_USED");
  }
}
