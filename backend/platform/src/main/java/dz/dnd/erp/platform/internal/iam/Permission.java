package dz.dnd.erp.platform.internal.iam;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Catalogue entry (synchronised from every module's {@code PermissionCatalog}). */
@Entity
@Table(schema = "platform", name = "permission")
public class Permission {

  @Id
  private String code;
  @Column(nullable = false)
  private String module;
  private String description;

  protected Permission() {
  }

  public Permission(String code, String module, String description) {
    this.code = code;
    this.module = module;
    this.description = description;
  }

  public void describe(String description) {
    this.description = description;
  }

  public String getCode() {
    return code;
  }

  public String getModule() {
    return module;
  }

  public String getDescription() {
    return description;
  }
}
