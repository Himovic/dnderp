package dz.dnd.erp.masterdata.internal.uom;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(schema = "masterdata", name = "uom")
public class Uom extends AuditableEntity {

  @Column(nullable = false, unique = true)
  private String code;
  @Column(name = "name_fr", nullable = false)
  private String nameFr;
  @Column(name = "name_ar")
  private String nameAr;
  @Column(name = "name_en")
  private String nameEn;
  @Column(nullable = false)
  private String kind;
  @Column(nullable = false)
  private int decimals = 3;

  protected Uom() {
  }

  public Uom(String code, String nameFr, String nameAr, String nameEn, String kind, int decimals) {
    this.code = code;
    this.nameFr = nameFr;
    this.nameAr = nameAr;
    this.nameEn = nameEn;
    this.kind = kind;
    this.decimals = decimals;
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

  public String getNameEn() {
    return nameEn;
  }

  public String getKind() {
    return kind;
  }

  public int getDecimals() {
    return decimals;
  }
}
