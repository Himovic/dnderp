package dz.dnd.erp.masterdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.masterdata.internal.item.Item;
import dz.dnd.erp.masterdata.internal.item.ItemPackaging;
import dz.dnd.erp.masterdata.internal.item.ItemService;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

class ItemIT extends MasterdataIntegrationTest {

  @Autowired
  ItemService items;
  @Autowired
  ItemCatalog catalog;

  static Item.Attributes faux(UUID familyId, String name) {
    return new Item.Attributes(name, "فو فيليه", familyId, "CUT", "COL", "COL", "KG", true,
        new BigDecimal("5.000"), new BigDecimal("10"), "FRESH", new BigDecimal("0"), new BigDecimal("4"), 10, "DLC",
        true, "FEFO", "TVA19", "MARCHANDISE");
  }

  @Test
  @Requirement({"EXT-0136", "EXT-0137", "EXT-0138"})
  void itemIsUnusableUntilValidatedByTheDataOwnerWhoMustNotBeTheCreator() {
    UUID company = newCompany();
    String owner = unique("ku-stock");
    users.ensure(owner, "KEY_USER_INVENTORY");
    users.as(unique("buyer"), "BUYER");
    Item item = items.create(company, unique("FF"), faux(null, "Faux-filet de bœuf sous vide"),
        List.of(new ItemPackaging(1, "Carton", new BigDecimal("6"), "COL", null)), List.of("6130000000008"));
    assertThat(item.getStatus()).isEqualTo(Item.Status.DRAFT);
    assertThatThrownBy(() -> catalog.requireUsable(item.getId())).hasMessage("ITEM_NOT_USABLE");
    items.submit(item.getId());
    assertThatThrownBy(() -> items.validateItem(item.getId())).as("buyer lacks the validation right")
        .hasMessage("ACCESS_DENIED");

    users.as(owner);
    Item active = items.validateItem(item.getId());
    assertThat(active.getStatus()).isEqualTo(Item.Status.ACTIVE);
    assertThat(catalog.requireUsable(item.getId()).catchWeight()).isTrue();

    // A data owner who created the item cannot validate it.
    Item own = items.create(company, unique("OS"), new Item.Attributes("Os à moelle", null, null, "BY_PRODUCT",
        "KG", "KG", "KG", false, BigDecimal.ONE, null, "FRESH", null, null, 3, "DLC", true, "FEFO", null, null),
        List.of(), List.of());
    items.submit(own.getId());
    assertThatThrownBy(() -> items.validateItem(own.getId())).isInstanceOf(BusinessException.class)
        .hasMessage("SOD_MD_ITEM_VALIDATION");

    // Editing a validated item sends it back through validation.
    items.update(item.getId(), faux(null, "Faux-filet de bœuf sous vide 5 kg"), null);
    assertThat(items.get(item.getId()).getStatus()).isEqualTo(Item.Status.DRAFT);
  }

  @Test
  @Requirement(value = {"EXT-0136", "EXT-0137"}, partial = true)
  void duplicatesAreDetectedAndGtinCheckDigitsVerified() {
    UUID company = newCompany();
    users.as(unique("ku"), "KEY_USER_INVENTORY");
    items.create(company, unique("A"), faux(null, "Faux-filet de boeuf sous vide"), List.of(), List.of());
    assertThat(items.similar(company, "Faux filet boeuf sous-vide", null)).hasSize(1);
    assertThat(items.similar(company, "Petits pois surgelés 1 kg", null)).isEmpty();
    assertThatThrownBy(() -> items.create(company, unique("B"), faux(null, "Entrecôte"), List.of(),
        List.of("6130000000006"))).hasMessage("GTIN_INVALID");
  }

  @Test
  @Requirement(value = "EXT-0136", partial = true)
  void familiesFormAnUnlimitedTreeAndSearchIncludesDescendants() {
    UUID company = newCompany();
    users.as(unique("ku"), "KEY_USER_INVENTORY");
    items.createFamily(company, null, "VIANDE", "Viandes", "لحوم");
    items.createFamily(company, "VIANDE", "BOV", "Bovin", null);
    items.createFamily(company, "BOV", "ARR", "Arrière", null);
    items.createFamily(company, "ARR", "PIECE", "Pièces à griller", null);
    UUID leaf = items.familyTree(company).stream().filter(f -> f.getCode().equals("PIECE")).findFirst()
        .orElseThrow().getId();
    assertThat(items.familyTree(company)).extracting(f -> f.getDepth()).contains(3);
    items.create(company, "ENTRECOTE", faux(leaf, "Entrecôte"), List.of(), List.of());
    assertThat(items.search(company, "", null, "VIANDE", PageRequest.of(0, 10)).getContent())
        .extracting(Item::getCode).containsExactly("ENTRECOTE");
  }
}
