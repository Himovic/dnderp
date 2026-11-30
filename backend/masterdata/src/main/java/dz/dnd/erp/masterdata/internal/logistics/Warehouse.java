package dz.dnd.erp.masterdata.internal.logistics;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(schema = "masterdata", name = "warehouse")
public class Warehouse extends CompanyScopedEntity {

  @Column(name = "site_id", nullable = false)
  private UUID siteId;
  @Column(nullable = false)
  private String code;
  @Column(nullable = false)
  private String name;
  @Column(nullable = false)
  private String kind = "CENTRAL";
  @Column(nullable = false)
  private boolean active = true;

  protected Warehouse() {
  }

  public Warehouse(UUID companyId, UUID siteId, String code, String name, String kind) {
    super(companyId);
    this.siteId = siteId;
    this.code = code;
    this.name = name;
    this.kind = kind == null ? "CENTRAL" : kind;
  }

  public void update(String name, String kind, boolean active) {
    this.name = name;
    this.kind = kind;
    this.active = active;
  }

  public UUID getSiteId() {
    return siteId;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }

  public String getKind() {
    return kind;
  }

  public boolean isActive() {
    return active;
  }
}
