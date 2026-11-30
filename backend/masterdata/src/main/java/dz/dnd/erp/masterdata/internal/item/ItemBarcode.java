package dz.dnd.erp.masterdata.internal.item;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(schema = "masterdata", name = "item_barcode")
public class ItemBarcode {

  @Id
  private UUID id;
  @Column(name = "item_id", nullable = false)
  private UUID itemId;
  @Column(nullable = false, unique = true)
  private String code;
  @Column(nullable = false)
  private String kind;

  protected ItemBarcode() {
  }

  public ItemBarcode(UUID itemId, String code, String kind) {
    this.id = UUID.randomUUID();
    this.itemId = itemId;
    this.code = code;
    this.kind = kind;
  }

  public UUID getItemId() {
    return itemId;
  }

  public String getCode() {
    return code;
  }

  public String getKind() {
    return kind;
  }
}
