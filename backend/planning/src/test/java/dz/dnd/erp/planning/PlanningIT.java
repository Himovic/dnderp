package dz.dnd.erp.planning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.masterdata.internal.item.Item;
import dz.dnd.erp.planning.internal.PlanningService;
import dz.dnd.erp.production.internal.ProductionService;
import dz.dnd.erp.sales.SalesIntegrationTest;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class PlanningIT extends SalesIntegrationTest {

  @Autowired
  PlanningService planning;
  @Autowired
  ProductionService production;

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Map<String, Object> m, String key) {
    return (List<Map<String, Object>>) m.get(key);
  }

  @Test
  @Requirement({"PRO-087", "EXT-0190", "EXT-0191", "EXT-0192"})
  void mrpProposesMakeOrdersCapacityOverloadNeedsAMotivatedOverrideAndSchedulingIsFinite() {
    newSalesSite();
    users.as(unique("buyer-md"), "BUYER");
    Item minced = items.create(site.company(), unique("HACHE"), new Item.Attributes("Haché 5 kg", null, null,
        "FINISHED", "COL", "COL", "KG", true, new BigDecimal("5"), new BigDecimal("2"), "FROZEN", null, null, 365, "DDM",
        true, "FEFO", "TVA19", "PRODUIT"), List.of(), List.of());
    items.submit(minced.getId());
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    items.validateItem(minced.getId());
    String kuProd = unique("ku-prod");
    users.as(kuProd, "KEY_USER_PRODUCTION");
    UUID wc = production.addWorkcenter(site.company(), unique("HACH"), "Hachoir", new BigDecimal("8"), null);
    UUID bom = production.createBom(site.company(), new ProductionService.BomCommand(unique("HACHAGE"), "Hachage",
        "ASSEMBLY", minced.getId(), BigDecimal.ONE, List.of(new ProductionService.BomLine(cut, "INPUT", BigDecimal.ONE,
            null, null, true)), List.of(new ProductionService.BomOperation(10, "Hachage", wc, new BigDecimal("30")))));
    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    production.validateBom(bom);

    // the sales representative formulates the need; only the planner runs and validates the MRP
    users.as(rep, "SALES_REP");
    planning.saveForecasts(site.company(), List.of(new PlanningService.ForecastLine(minced.getId(), LocalDate.now(),
        new BigDecimal("20"))));
    assertThatThrownBy(() -> planning.run(site.company(), null)).hasMessage("ACCESS_DENIED");
    users.as(unique("planner"), "PRODUCTION_PLANNER");
    UUID run = planning.run(site.company(), LocalDate.now().plusMonths(1));
    Map<String, Object> r = planning.get(run);
    assertThat(list(r, "orders")).anySatisfy(p -> {
      assertThat(p.get("kind")).isEqualTo("MAKE");
      assertThat((BigDecimal) p.get("qty")).isEqualByComparingTo("20");
      assertThat((BigDecimal) p.get("load_hours")).isEqualByComparingTo("10");
    });
    assertThat(list(r, "capacity")).anySatisfy(c -> assertThat(c.get("overloaded")).isEqualTo(true));
    // PCI 1: overload refused without a motivated override
    assertThatThrownBy(() -> planning.validate(run, null)).hasMessage("PLN_CAPACITY_EXCEEDED");
    Map<String, Object> validated = planning.validate(run, "Heures supplémentaires validées par la direction");
    assertThat(validated.get("status")).isEqualTo("VALIDATED");
    UUID firm = (UUID) list(validated, "orders").stream().filter(p -> "MAKE".equals(p.get("kind"))).findFirst()
        .orElseThrow().get("production_order_id");
    assertThat(firm).isNotNull();

    // finite-capacity scheduling: 10 h on an 8 h/day work centre spans two days
    List<Map<String, Object>> schedule = planning.schedule(site.company(), true);
    assertThat(schedule).anySatisfy(s -> {
      assertThat(s.get("order_id")).isEqualTo(firm);
      assertThat(LocalDate.parse((String) s.get("end"))).isAfter(LocalDate.parse((String) s.get("start")));
    });
  }
}
