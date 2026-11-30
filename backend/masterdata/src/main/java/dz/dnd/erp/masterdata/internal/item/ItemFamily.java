package dz.dnd.erp.masterdata.internal.item;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/** Node of the item family tree (unlimited depth, materialised path {@code /ROOT/CHILD/}). */
@Entity
@Table(schema = "masterdata", name = "item_family")
public class ItemFamily extends CompanyScopedEntity {

  @Column(name = "parent_id")
  private UUID parentId;
  @Column(nullable = false)
  private String code;
  @Column(name = "name_fr", nullable = false)
  private String nameFr;
  @Column(name = "name_ar")
  private String nameAr;
  @Column(nullable = false)
  private String path;
  @Column(nullable = false)
  private int depth;

  protected ItemFamily() {
  }

  public ItemFamily(UUID companyId, ItemFamily parent, String code, String nameFr, String nameAr) {
    super(companyId);
    this.parentId = parent == null ? null : parent.getId();
    this.code = code;
    this.nameFr = nameFr;
    this.nameAr = nameAr;
    this.path = (parent == null ? "/" : parent.getPath()) + code + "/";
    this.depth = parent == null ? 0 : parent.getDepth() + 1;
  }

  public void rename(String nameFr, String nameAr) {
    this.nameFr = nameFr;
    this.nameAr = nameAr;
  }

  public UUID getParentId() {
    return parentId;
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

  public String getPath() {
    return path;
  }

  public int getDepth() {
    return depth;
  }
}
