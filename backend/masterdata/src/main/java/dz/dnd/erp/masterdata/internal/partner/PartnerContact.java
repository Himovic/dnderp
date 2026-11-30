package dz.dnd.erp.masterdata.internal.partner;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(schema = "masterdata", name = "partner_contact")
public class PartnerContact {

  @Id
  private UUID id;
  @Column(name = "full_name", nullable = false)
  private String fullName;
  @Column(name = "job_title")
  private String jobTitle;
  private String phone;
  private String email;

  protected PartnerContact() {
  }

  public PartnerContact(String fullName, String jobTitle, String phone, String email) {
    this.id = UUID.randomUUID();
    this.fullName = fullName;
    this.jobTitle = jobTitle;
    this.phone = phone;
    this.email = email;
  }

  public UUID getId() {
    return id;
  }

  public String getFullName() {
    return fullName;
  }

  public String getJobTitle() {
    return jobTitle;
  }

  public String getPhone() {
    return phone;
  }

  public String getEmail() {
    return email;
  }
}
