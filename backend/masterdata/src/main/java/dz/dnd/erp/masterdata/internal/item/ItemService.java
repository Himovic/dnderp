package dz.dnd.erp.masterdata.internal.item;

import dz.dnd.erp.masterdata.DualQuantity;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.MasterdataEvents;
import dz.dnd.erp.masterdata.internal.uom.UomService;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Items, families, barcodes, creation circuit validated by the data owner, duplicates, dual quantity. */
@Service
@Transactional
public class ItemService implements ItemCatalog {

  static final Set<String> TYPES = Set.of("RAW_MATERIAL", "CARCASS", "CUT", "FINISHED", "BY_PRODUCT", "PACKAGING",
      "SPARE_PART", "SERVICE", "LIVESTOCK", "CONSUMABLE");

  private final ItemRepository items;
  private final ItemFamilyRepository families;
  private final ItemBarcodeRepository barcodes;
  private final UomService uoms;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final AuditTrail audit;
  private final CurrentUserProvider users;
  private final ApplicationEventPublisher events;

  ItemService(ItemRepository items, ItemFamilyRepository families, ItemBarcodeRepository barcodes, UomService uoms,
      AccessControl access, SegregationOfDuties sod, ControlRules rules, Parameters parameters, AuditTrail audit,
      CurrentUserProvider users, ApplicationEventPublisher events) {
    this.items = items;
    this.families = families;
    this.barcodes = barcodes;
    this.uoms = uoms;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.audit = audit;
    this.users = users;
    this.events = events;
  }

  private String me() {
    return users.require().username();
  }

  // ------------------------------------------------------------------ families

  public ItemFamily createFamily(UUID companyId, String parentCode, String code, String nameFr, String nameAr) {
    access.require("masterdata:family:create");
    if (families.findByCompanyIdAndCode(companyId, code).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", code);
    }
    ItemFamily parent = parentCode == null || parentCode.isBlank() ? null
        : families.findByCompanyIdAndCode(companyId, parentCode)
            .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "ItemFamily", parentCode));
    ItemFamily family = families.save(new ItemFamily(companyId, parent, code, nameFr, nameAr));
    audit.record("masterdata", "ItemFamily", family.getId(), "CREATE", null, Map.of("path", family.getPath()));
    return family;
  }

  /** Family lookup used by imports (no permission check: the import permission is checked by the tool). */
  @Transactional(readOnly = true)
  public Optional<ItemFamily> familyByCode(UUID companyId, String code) {
    return families.findByCompanyIdAndCode(companyId, code);
  }

  @Transactional(readOnly = true)
  public List<ItemFamily> familyTree(UUID companyId) {
    access.require("masterdata:family:read");
    return families.findByCompanyIdOrderByPath(companyId);
  }

  // ------------------------------------------------------------------ items

  public Item create(UUID companyId, String code, Item.Attributes attributes, List<ItemPackaging> packagings,
      List<String> gtins) {
    access.require("masterdata:item:create");
    if (items.findByCompanyIdAndCode(companyId, code).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", code);
    }
    validate(attributes);
    Item item = new Item(companyId, code);
    item.apply(attributes);
    item.replacePackagings(packagings == null ? List.of() : packagings);
    items.save(item);
    addBarcodes(item, gtins);
    audit.record("masterdata", "Item", item.getId().toString(), "CREATE", null, snapshot(item), null, companyId);
    return item;
  }

  public Item update(UUID id, Item.Attributes attributes, List<ItemPackaging> packagings) {
    access.require("masterdata:item:update");
    Item item = get(id);
    validate(attributes);
    Map<String, Object> before = snapshot(item);
    item.apply(attributes);
    if (packagings != null) {
      item.replacePackagings(packagings);
    }
    audit.record("masterdata", "Item", id.toString(), "UPDATE", before, snapshot(item), null, item.getCompanyId());
    return item;
  }

  private void validate(Item.Attributes a) {
    if (a.nameFr() == null || a.nameFr().isBlank()) {
      throw new BusinessException("ITEM_NAME_REQUIRED");
    }
    if (!TYPES.contains(a.itemType())) {
      throw new BusinessException("ITEM_TYPE_INVALID", a.itemType());
    }
    for (String uom : new String[] {a.stockUom(), a.salesUom(), a.weightUom()}) {
      if (uom != null && !uoms.exists(uom)) {
        throw new BusinessException("UOM_UNKNOWN", uom);
      }
    }
    if (a.catchWeight() && (a.nominalWeight() == null || a.nominalWeight().signum() <= 0)) {
      throw new BusinessException("ITEM_NOMINAL_WEIGHT_REQUIRED");
    }
    if (a.shelfLifeDays() != null && a.shelfLifeType() == null) {
      throw new BusinessException("ITEM_SHELF_LIFE_TYPE_REQUIRED");
    }
  }

  private void addBarcodes(Item item, List<String> gtins) {
    if (gtins == null) {
      return;
    }
    for (String gtin : gtins) {
      if (!Gs1.isValidGtin(gtin)) {
        throw new BusinessException("GTIN_INVALID", gtin);
      }
      if (barcodes.findByCode(gtin).isPresent()) {
        throw new BusinessException(HttpStatus.CONFLICT, "GTIN_ALREADY_USED", gtin);
      }
      barcodes.save(new ItemBarcode(item.getId(), gtin, "GTIN" + gtin.length()));
    }
  }

  /** Similar existing items (trigram similarity on the French name) to warn before creating duplicates. */
  @Transactional(readOnly = true)
  public List<Item> similar(UUID companyId, String name, UUID exclude) {
    access.require("masterdata:item:read");
    double threshold = parameters.decimal("masterdata.item.duplicate.similarity", companyId, new BigDecimal("0.45"))
        .doubleValue();
    return items.findAllById(items.similarNames(companyId, name, threshold,
        exclude == null ? new UUID(0, 0) : exclude));
  }

  /** Submission for validation by the creator (create right) or an editor. */
  public Item submit(UUID id) {
    if (!access.has("masterdata:item:create")) {
      access.require("masterdata:item:update");
    }
    Item item = get(id);
    if (item.getStatus() != Item.Status.DRAFT) {
      throw new BusinessException(HttpStatus.CONFLICT, "ITEM_STATUS_INVALID", item.getStatus());
    }
    item.submit(me());
    audit.record("masterdata", "Item", id.toString(), "SUBMIT", null, Map.of("status", item.getStatus().name()),
        null, item.getCompanyId());
    return item;
  }

  /** Data owner validation: requires {@code masterdata:item:validate}; the creator cannot validate. */
  public Item validateItem(UUID id) {
    access.require("masterdata:item:validate");
    Item item = get(id);
    if (item.getStatus() != Item.Status.PENDING_VALIDATION) {
      throw new BusinessException(HttpStatus.CONFLICT, "ITEM_STATUS_INVALID", item.getStatus());
    }
    sod.assertDistinct("MD_ITEM_VALIDATION", item.getCreatedBy(), me());
    sod.assertDistinct("MD_ITEM_VALIDATION", item.getSubmittedBy(), me());
    item.validate(me());
    audit.record("masterdata", "Item", id.toString(), "VALIDATE", Map.of("status", "PENDING_VALIDATION"),
        Map.of("status", "ACTIVE"), null, item.getCompanyId());
    events.publishEvent(new MasterdataEvents.ItemActivated(id, item.getCompanyId(), item.getCode(), me()));
    return item;
  }

  public Item reject(UUID id, String reason) {
    access.require("masterdata:item:validate");
    Item item = get(id);
    item.reject();
    audit.record("masterdata", "Item", id.toString(), "REJECT", null, Map.of("status", "DRAFT"), reason,
        item.getCompanyId());
    return item;
  }

  public Item block(UUID id, String reason) {
    access.require("masterdata:item:validate");
    if (reason == null || reason.isBlank()) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Item item = get(id);
    String before = item.getStatus().name();
    item.block(reason);
    audit.record("masterdata", "Item", id.toString(), "BLOCK", Map.of("status", before), Map.of("status", "BLOCKED"),
        reason, item.getCompanyId());
    return item;
  }

  @Transactional(readOnly = true)
  public Page<Item> search(UUID companyId, String q, Item.Status status, String familyCode, Pageable pageable) {
    access.require("masterdata:item:read");
    Collection<UUID> familyIds = null;
    if (familyCode != null && !familyCode.isBlank()) {
      ItemFamily root = families.findByCompanyIdAndCode(companyId, familyCode)
          .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "ItemFamily", familyCode));
      familyIds = families.findByCompanyIdAndPathStartingWith(companyId, root.getPath()).stream()
          .map(ItemFamily::getId).toList();
    }
    String query = q == null ? "" : q;
    return familyIds == null ? items.search(companyId, query, status, pageable)
        : items.searchInFamilies(companyId, query, status, familyIds, pageable);
  }

  @Transactional(readOnly = true)
  public Item get(UUID id) {
    return items.findById(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Item", id));
  }

  @Transactional(readOnly = true)
  public List<ItemBarcode> barcodesOf(UUID itemId) {
    return barcodes.findByItemId(itemId);
  }

  private static Map<String, Object> snapshot(Item i) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("nameFr", i.getNameFr());
    m.put("type", i.getItemType());
    m.put("stockUom", i.getStockUom());
    m.put("catchWeight", i.isCatchWeight());
    m.put("nominalWeight", String.valueOf(i.getNominalWeight()));
    m.put("tolerancePct", String.valueOf(i.getWeightTolerancePct()));
    m.put("storage", i.getStorageCondition());
    m.put("shelfLifeDays", String.valueOf(i.getShelfLifeDays()));
    m.put("status", i.getStatus().name());
    return m;
  }

  // ------------------------------------------------------------------ ItemCatalog

  @Override
  @Transactional(readOnly = true)
  public Optional<ItemView> find(UUID itemId) {
    return items.findById(itemId).map(ItemService::view);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<ItemView> findByCode(UUID companyId, String code) {
    return items.findByCompanyIdAndCode(companyId, code).map(ItemService::view);
  }

  @Override
  @Transactional(readOnly = true)
  public ItemView requireUsable(UUID itemId) {
    Item item = get(itemId);
    if (item.getStatus() != Item.Status.ACTIVE) {
      throw new BusinessException("ITEM_NOT_USABLE", item.getCode(), item.getStatus());
    }
    return view(item);
  }

  @Override
  @Transactional(readOnly = true)
  public DualQuantity checkDualQuantity(UUID itemId, DualQuantity quantity) {
    Item item = get(itemId);
    if (quantity.primary().signum() < 0 || (quantity.secondary() != null && quantity.secondary().signum() < 0)) {
      throw new BusinessException("DUAL_QTY_NEGATIVE");
    }
    BigDecimal nominal = item.getNominalWeight();
    if (!item.isCatchWeight()) {
      if (quantity.secondary() == null && nominal != null) {
        return new DualQuantity(quantity.primary(), quantity.primary().multiply(nominal));
      }
      return quantity;
    }
    if (quantity.secondary() == null) {
      throw new BusinessException("DUAL_QTY_WEIGHT_REQUIRED", item.getCode());
    }
    if (quantity.primary().signum() == 0) {
      return quantity;
    }
    BigDecimal expected = quantity.primary().multiply(nominal);
    BigDecimal deviationPct = quantity.secondary().subtract(expected).abs()
        .multiply(BigDecimal.valueOf(100)).divide(expected, 3, RoundingMode.HALF_UP);
    BigDecimal tolerance = item.getWeightTolerancePct() == null ? BigDecimal.ZERO : item.getWeightTolerancePct();
    rules.enforce("MD_DUAL_QTY_TOLERANCE", item.getCompanyId(), deviationPct.compareTo(tolerance) > 0,
        item.getCode(), quantity.secondary().toPlainString(), expected.setScale(3, RoundingMode.HALF_UP)
            .toPlainString(), tolerance.toPlainString());
    return quantity;
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal convert(UUID itemId, BigDecimal quantity, String fromUom, String toUom) {
    return uoms.convert(itemId, quantity, fromUom, toUom);
  }

  static ItemView view(Item i) {
    return new ItemView(i.getId(), i.getCompanyId(), i.getCode(), i.getNameFr(), i.getNameAr(), i.getItemType(),
        i.getStatus().name(), i.getStockUom(), i.getSalesUom(), i.getWeightUom(), i.isCatchWeight(),
        i.getNominalWeight(), i.getWeightTolerancePct(), i.getStorageCondition(), i.getShelfLifeDays(),
        i.getShelfLifeType(), i.isLotManaged(), i.getPickingPolicy(), i.getVatCode(), i.getAccountCategory());
  }
}
