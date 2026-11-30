package dz.dnd.erp.masterdata.internal.partner;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(schema = "masterdata", name = "partner_address")
public class PartnerAddress {

  @Id
  private UUID id;
  @Column(nullable = false)
  private String kind;
  @Column(nullable = false)
  private String line1;
  private String wilaya;
  private String commune;
  @Column(name = "postal_code")
  private String postalCode;
  @Column(nullable = false)
  private String country = "DZ";

  protected PartnerAddress() {
  }

  public PartnerAddress(String kind, String line1, String wilaya, String commune, String postalCode) {
    this.id = UUID.randomUUID();
    this.kind = kind == null ? "BILLING" : kind;
    this.line1 = line1;
    this.wilaya = wilaya;
    this.commune = commune;
    this.postalCode = postalCode;
  }

  public UUID getId() {
    return id;
  }

  public String getKind() {
    return kind;
  }

  public String getLine1() {
    return line1;
  }

  public String getWilaya() {
    return wilaya;
  }

  public String getCommune() {
    return commune;
  }

  public String getPostalCode() {
    return postalCode;
  }

  public String getCountry() {
    return country;
  }
}
