package dz.dnd.erp.masterdata.internal.item;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Item master record. An item is unusable until its data owner validates it (DRAFT → PENDING_VALIDATION
 * → ACTIVE); a blocked item cannot be used either.
 */
@Entity
@Table(schema = "masterdata", name = "item")
public class Item extends CompanyScopedEntity {

  public enum Status { DRAFT, PENDING_VALIDATION, ACTIVE, BLOCKED }

  @Column(nullable = false)
  private String code;
  @Column(name = "name_fr", nullable = false)
  private String nameFr;
  @Column(name = "name_ar")
  private String nameAr;
  @Column(name = "family_id")
  private UUID familyId;
  @Column(name = "item_type", nullable = false)
  private String itemType;
  @Column(name = "stock_uom", nullable = false)
  private String stockUom;
  @Column(name = "sales_uom", nullable = false)
  private String salesUom;
  @Column(name = "weight_uom", nullable = false)
  private String weightUom = "KG";
  @Column(name = "catch_weight", nullable = false)
  private boolean catchWeight;
  @Column(name = "nominal_weight", precision = 18, scale = 3)
  private BigDecimal nominalWeight;
  @Column(name = "weight_tolerance_pct", precision = 9, scale = 3)
  private BigDecimal weightTolerancePct;
  @Column(name = "storage_condition", nullable = false)
  private String storageCondition = "DRY";
  @Column(name = "temp_min", precision = 6, scale = 2)
  private BigDecimal tempMin;
  @Column(name = "temp_max", precision = 6, scale = 2)
  private BigDecimal tempMax;
  @Column(name = "shelf_life_days")
  private Integer shelfLifeDays;
  @Column(name = "shelf_life_type")
  private String shelfLifeType;
  @Column(name = "lot_managed", nullable = false)
  private boolean lotManaged = true;
  @Column(name = "picking_policy", nullable = false)
  private String pickingPolicy = "FEFO";
  @Column(name = "vat_code")
  private String vatCode;
  @Column(name = "account_category")
  private String accountCategory;
  @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
  @Column(nullable = false)
  private Status status = Status.DRAFT;
  @Column(name = "submitted_by")
  private String submittedBy;
  @Column(name = "validated_by")
  private String validatedBy;
  @Column(name = "validated_at")
  private Instant validatedAt;
  @Column(name = "block_reason")
  private String blockReason;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(schema = "masterdata", name = "item_packaging", joinColumns = @JoinColumn(name = "item_id"))
  @OrderBy("levelNo")
  private List<ItemPackaging> packagings = new ArrayList<>();

  protected Item() {
  }

  public Item(UUID companyId, String code) {
    super(companyId);
    this.code = code;
  }

  /** Editable attributes (a validated item goes back through validation when edited). */
  public record Attributes(String nameFr, String nameAr, UUID familyId, String itemType, String stockUom,
      String salesUom, String weightUom, boolean catchWeight, BigDecimal nominalWeight, BigDecimal weightTolerancePct,
      String storageCondition, BigDecimal tempMin, BigDecimal tempMax, Integer shelfLifeDays, String shelfLifeType,
      boolean lotManaged, String pickingPolicy, String vatCode, String accountCategory) {
  }

  public void apply(Attributes a) {
    this.nameFr = a.nameFr();
    this.nameAr = a.nameAr();
    this.familyId = a.familyId();
    this.itemType = a.itemType();
    this.stockUom = a.stockUom();
    this.salesUom = a.salesUom() == null ? a.stockUom() : a.salesUom();
    this.weightUom = a.weightUom() == null ? "KG" : a.weightUom();
    this.catchWeight = a.catchWeight();
    this.nominalWeight = a.nominalWeight();
    this.weightTolerancePct = a.weightTolerancePct();
    this.storageCondition = a.storageCondition() == null ? "DRY" : a.storageCondition();
    this.tempMin = a.tempMin();
    this.tempMax = a.tempMax();
    this.shelfLifeDays = a.shelfLifeDays();
    this.shelfLifeType = a.shelfLifeType();
    this.lotManaged = a.lotManaged();
    this.pickingPolicy = a.pickingPolicy() == null ? "FEFO" : a.pickingPolicy();
    this.vatCode = a.vatCode();
    this.accountCategory = a.accountCategory();
    if (status == Status.ACTIVE) {
      status = Status.DRAFT;
      validatedBy = null;
      validatedAt = null;
    }
  }

  public void replacePackagings(List<ItemPackaging> list) {
    packagings.clear();
    packagings.addAll(list);
  }

  public void submit(String by) {
    this.status = Status.PENDING_VALIDATION;
    this.submittedBy = by;
  }

  public void validate(String by) {
    this.status = Status.ACTIVE;
    this.validatedBy = by;
    this.validatedAt = Instant.now();
    this.blockReason = null;
  }

  public void reject() {
    this.status = Status.DRAFT;
  }

  public void block(String reason) {
    this.status = Status.BLOCKED;
    this.blockReason = reason;
  }

  public String getCode() {
    return code;
  }

  public String getNameFr() {
    return nameFr;
  }

  public String getNameAr() {
    return nameAr;
  }

  public UUID getFamilyId() {
    return familyId;
  }

  public String getItemType() {
    return itemType;
  }

  public String getStockUom() {
    return stockUom;
  }

  public String getSalesUom() {
    return salesUom;
  }

  public String getWeightUom() {
    return weightUom;
  }

  public boolean isCatchWeight() {
    return catchWeight;
  }

  public BigDecimal getNominalWeight() {
    return nominalWeight;
  }

  public BigDecimal getWeightTolerancePct() {
    return weightTolerancePct;
  }

  public String getStorageCondition() {
    return storageCondition;
  }

  public BigDecimal getTempMin() {
    return tempMin;
  }

  public BigDecimal getTempMax() {
    return tempMax;
  }

  public Integer getShelfLifeDays() {
    return shelfLifeDays;
  }

  public String getShelfLifeType() {
    return shelfLifeType;
  }

  public boolean isLotManaged() {
    return lotManaged;
  }

  public String getPickingPolicy() {
    return pickingPolicy;
  }

  public String getVatCode() {
    return vatCode;
  }

  public String getAccountCategory() {
    return accountCategory;
  }

  public Status getStatus() {
    return status;
  }

  public String getSubmittedBy() {
    return submittedBy;
  }

  public String getValidatedBy() {
    return validatedBy;
  }

  public Instant getValidatedAt() {
    return validatedAt;
  }

  public String getBlockReason() {
    return blockReason;
  }

  public List<ItemPackaging> getPackagings() {
    return List.copyOf(packagings);
  }
}
