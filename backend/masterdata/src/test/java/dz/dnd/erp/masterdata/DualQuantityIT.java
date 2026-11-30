package dz.dnd.erp.masterdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.masterdata.internal.item.Item;
import dz.dnd.erp.masterdata.internal.item.ItemService;
import dz.dnd.erp.masterdata.internal.uom.UomService;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class DualQuantityIT extends MasterdataIntegrationTest {

  @Autowired
  ItemService items;
  @Autowired
  ItemCatalog catalog;
  @Autowired
  UomService uoms;

  @Test
  @Requirement({"EXT-0139", "EXT-0140"})
  @Requirement(value = "STK-061", partial = true)
  void catchWeightItemsRequireARealWeightWithinTolerance() {
    UUID company = newCompany();
    users.as(unique("ku"), "KEY_USER_INVENTORY");
    Item carton = items.create(company, unique("HACHE"), new Item.Attributes("Viande hachée carton 5 kg", null, null,
        "FINISHED", "COL", "COL", "KG", true, new BigDecimal("5"), new BigDecimal("10"), "FROZEN", new BigDecimal("-25"),
        new BigDecimal("-18"), 365, "DDM", true, "FEFO", null, null), List.of(), List.of());
    // 10 cartons, 52 kg real: within 50 kg ± 10 %
    assertThat(catalog.checkDualQuantity(carton.getId(), DualQuantity.of("10", "52")).secondary())
        .isEqualByComparingTo("52");
    assertThatThrownBy(() -> catalog.checkDualQuantity(carton.getId(), DualQuantity.of("10", "56")))
        .hasMessage("MD_DUAL_QTY_TOLERANCE");
    assertThatThrownBy(() -> catalog.checkDualQuantity(carton.getId(), DualQuantity.of("10", null)))
        .hasMessage("DUAL_QTY_WEIGHT_REQUIRED");
    assertThatThrownBy(() -> catalog.checkDualQuantity(carton.getId(), DualQuantity.of("-1", "5")))
        .hasMessage("DUAL_QTY_NEGATIVE");
  }

  @Test
  @Requirement({"EXT-0139", "EXT-0141"})
  void fixedWeightItemsDeriveTheWeightAndUnitsConvert() {
    UUID company = newCompany();
    users.as(unique("ku"), "KEY_USER_INVENTORY");
    Item peas = items.create(company, unique("PP"), new Item.Attributes("Petits pois surgelés 1 kg", null, null,
        "FINISHED", "PCE", "CRT", "KG", false, new BigDecimal("1"), null, "FROZEN", null, null, 540, "DDM", true,
        "FEFO", null, null), List.of(), List.of());
    assertThat(catalog.checkDualQuantity(peas.getId(), DualQuantity.of("12", null)).secondary())
        .isEqualByComparingTo("12");
    uoms.saveConversion("CRT", "PCE", new BigDecimal("12"), peas.getId());
    assertThat(catalog.convert(peas.getId(), new BigDecimal("3"), "CRT", "PCE")).isEqualByComparingTo("36");
    assertThat(catalog.convert(peas.getId(), new BigDecimal("24"), "PCE", "CRT")).isEqualByComparingTo("2");
    assertThat(catalog.convert(null, new BigDecimal("1.5"), "T", "KG")).isEqualByComparingTo("1500");
    assertThatThrownBy(() -> catalog.convert(peas.getId(), BigDecimal.ONE, "PCE", "L"))
        .hasMessage("UOM_CONVERSION_MISSING");
  }
}
