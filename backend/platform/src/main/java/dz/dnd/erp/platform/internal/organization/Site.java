package dz.dnd.erp.platform.internal.organization;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(schema = "platform", name = "site")
public class Site extends CompanyScopedEntity {

  @Column(nullable = false)
  private String code;
  @Column(nullable = false)
  private String name;
  @Column(nullable = false)
  private String kind = "PLANT";
  private String wilaya;
  private String commune;
  private String address;
  @Column(nullable = false)
  private boolean active = true;

  protected Site() {
  }

  public Site(UUID companyId, String code, String name, String kind) {
    super(companyId);
    this.code = code;
    this.name = name;
    this.kind = kind == null ? "PLANT" : kind;
  }

  public void update(String name, String kind, String wilaya, String commune, String address, boolean active) {
    this.name = name;
    this.kind = kind;
    this.wilaya = wilaya;
    this.commune = commune;
    this.address = address;
    this.active = active;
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

  public String getWilaya() {
    return wilaya;
  }

  public String getCommune() {
    return commune;
  }

  public String getAddress() {
    return address;
  }

  public boolean isActive() {
    return active;
  }
}
