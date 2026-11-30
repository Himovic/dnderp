package dz.dnd.erp.masterdata.internal;

import dz.dnd.erp.masterdata.internal.item.Item;
import dz.dnd.erp.masterdata.internal.item.ItemFamily;
import dz.dnd.erp.masterdata.internal.item.ItemService;
import dz.dnd.erp.platform.api.ImportHandler;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Item import (migration): rows are matched on code; new items are created as DRAFT and still need
 * the data owner's validation. Re-importing identical rows changes nothing.
 */
@Component
class ItemImportHandler implements ImportHandler {

  private final ItemService items;

  ItemImportHandler(ItemService items) {
    this.items = items;
  }

  @Override
  public String objectType() {
    return "masterdata.item";
  }

  @Override
  public String requiredPermission() {
    return "masterdata:item:create";
  }

  @Override
  public List<Column> columns() {
    return List.of(new Column("code", true, "Code article (clé)"), new Column("name_fr", true, "Désignation FR"),
        new Column("name_ar", false, "Désignation AR"), new Column("family_code", false, "Code famille"),
        new Column("type", true, "RAW_MATERIAL, CARCASS, CUT, FINISHED, BY_PRODUCT, PACKAGING, SPARE_PART, …"),
        new Column("stock_uom", true, "Unité de stock (PCE, COL, KG…)"),
        new Column("catch_weight", false, "Poids variable (true/false)"),
        new Column("nominal_weight_kg", false, "Poids nominal par unité de stock"),
        new Column("tolerance_pct", false, "Tolérance de poids (%)"),
        new Column("storage", false, "FRESH, FROZEN, DRY, AMBIENT"),
        new Column("shelf_life_days", false, "Durée de vie (jours)"), new Column("shelf_life_type", false, "DLC/DDM"),
        new Column("picking_policy", false, "FEFO/FIFO"), new Column("vat_code", false, "Code TVA"),
        new Column("account_category", false, "Catégorie comptable"));
  }

  @Override
  public RowOutcome process(Map<String, String> row, Context context) {
    UUID company = context.companyId();
    if (company == null) {
      throw new RowRejected("companyId", "Société obligatoire pour l'import d'articles");
    }
    UUID familyId = null;
    String familyCode = blank(row.get("family_code"));
    if (familyCode != null) {
      familyId = items.familyByCode(company, familyCode).map(ItemFamily::getId)
          .orElseThrow(() -> new RowRejected("family_code", "Famille inconnue : " + familyCode));
    }
    Item.Attributes attributes;
    try {
      attributes = new Item.Attributes(row.get("name_fr"), blank(row.get("name_ar")), familyId, row.get("type"),
          row.get("stock_uom"), row.get("stock_uom"), "KG", Boolean.parseBoolean(row.get("catch_weight")),
          decimal(row.get("nominal_weight_kg")), decimal(row.get("tolerance_pct")),
          Optional.ofNullable(blank(row.get("storage"))).orElse("DRY"), null, null,
          blank(row.get("shelf_life_days")) == null ? null : Integer.valueOf(row.get("shelf_life_days").trim()),
          blank(row.get("shelf_life_type")), true, Optional.ofNullable(blank(row.get("picking_policy"))).orElse("FEFO"),
          blank(row.get("vat_code")), blank(row.get("account_category")));
    } catch (NumberFormatException e) {
      throw new RowRejected(null, "Nombre invalide : " + e.getMessage());
    }
    Optional<Item> existing = items.findByCode(company, row.get("code")).map(v -> items.get(v.id()));
    if (existing.isEmpty()) {
      items.create(company, row.get("code"), attributes, List.of(), List.of());
      return RowOutcome.CREATED;
    }
    Item item = existing.get();
    if (same(item, attributes)) {
      return RowOutcome.UNCHANGED;
    }
    items.update(item.getId(), attributes, null);
    return RowOutcome.UPDATED;
  }

  private static boolean same(Item i, Item.Attributes a) {
    return java.util.Objects.equals(i.getNameFr(), a.nameFr())
        && java.util.Objects.equals(i.getItemType(), a.itemType())
        && java.util.Objects.equals(i.getStockUom(), a.stockUom()) && i.isCatchWeight() == a.catchWeight()
        && cmp(i.getNominalWeight(), a.nominalWeight()) && cmp(i.getWeightTolerancePct(), a.weightTolerancePct())
        && java.util.Objects.equals(i.getStorageCondition(), a.storageCondition())
        && java.util.Objects.equals(i.getShelfLifeDays(), a.shelfLifeDays())
        && java.util.Objects.equals(i.getFamilyId(), a.familyId())
        && java.util.Objects.equals(i.getVatCode(), a.vatCode());
  }

  private static boolean cmp(BigDecimal x, BigDecimal y) {
    return x == null ? y == null : y != null && x.compareTo(y) == 0;
  }

  private static String blank(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }

  private static BigDecimal decimal(String s) {
    String v = blank(s);
    return v == null ? null : new BigDecimal(v.replace(',', '.'));
  }
}
