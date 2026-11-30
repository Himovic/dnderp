package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.util.LinkedHashSet;
import java.util.Set;

/** Business role: a set of permission patterns (unlimited number of roles). */
@Entity
@Table(schema = "platform", name = "app_role")
public class AppRole extends AuditableEntity {

  @Column(nullable = false, unique = true)
  private String code;
  @Column(name = "label_fr", nullable = false)
  private String labelFr;
  @Column(name = "label_ar")
  private String labelAr;
  @Column(name = "label_en")
  private String labelEn;
  @Column(name = "system_role", nullable = false)
  private boolean systemRole;
  @Column(name = "mfa_required", nullable = false)
  private boolean mfaRequired;
  @Column(nullable = false)
  private boolean active = true;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(schema = "platform", name = "role_permission", joinColumns = @JoinColumn(name = "role_id"))
  @Column(name = "pattern")
  private Set<String> patterns = new LinkedHashSet<>();

  protected AppRole() {
  }

  public AppRole(String code, String labelFr, String labelAr, String labelEn) {
    this.code = code;
    this.labelFr = labelFr;
    this.labelAr = labelAr;
    this.labelEn = labelEn;
  }

  public void update(String labelFr, String labelAr, String labelEn, boolean mfaRequired, boolean active,
      Set<String> newPatterns) {
    this.labelFr = labelFr;
    this.labelAr = labelAr;
    this.labelEn = labelEn;
    this.mfaRequired = mfaRequired;
    this.active = active;
    this.patterns.clear();
    this.patterns.addAll(newPatterns);
  }

  public String getCode() {
    return code;
  }

  public String getLabelFr() {
    return labelFr;
  }

  public String getLabelAr() {
    return labelAr;
  }

  public String getLabelEn() {
    return labelEn;
  }

  public boolean isSystemRole() {
    return systemRole;
  }

  public boolean isMfaRequired() {
    return mfaRequired;
  }

  public boolean isActive() {
    return active;
  }

  public Set<String> getPatterns() {
    return Set.copyOf(patterns);
  }
}
