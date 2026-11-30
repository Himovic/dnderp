package dz.dnd.erp.masterdata;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/** Read API on items for other modules (no direct table access across modules). */
public interface ItemCatalog {

  /** Item attributes needed by logistics, production, sales and finance. */
  record ItemView(UUID id, UUID companyId, String code, String nameFr, String nameAr, String type, String status,
      String stockUom, String salesUom, String weightUom, boolean catchWeight, BigDecimal nominalWeight,
      BigDecimal weightTolerancePct, String storageCondition, Integer shelfLifeDays, String shelfLifeType,
      boolean lotManaged, String pickingPolicy, String vatCode, String accountCategory) {
  }

  Optional<ItemView> find(UUID itemId);

  Optional<ItemView> findByCode(UUID companyId, String code);

  /** Throws {@code ITEM_NOT_USABLE} unless the item has been validated by its data owner (ACTIVE). */
  ItemView requireUsable(UUID itemId);

  /**
   * Validates a dual quantity against the item: for catch-weight items the real weight is mandatory and
   * must stay within the nominal weight ± tolerance (control rule {@code MD_DUAL_QTY_TOLERANCE}); for
   * fixed-weight items the weight is derived from the nominal weight when absent.
   */
  DualQuantity checkDualQuantity(UUID itemId, DualQuantity quantity);

  /** Converts a quantity of the item between units (item-specific factors first, then global ones). */
  BigDecimal convert(UUID itemId, BigDecimal quantity, String fromUom, String toUom);
}
