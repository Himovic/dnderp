package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Pair of incompatible permissions (BLOCK or ALERT), parameterisable. */
@Entity
@Table(schema = "platform", name = "sod_rule")
public class SodRule extends AuditableEntity {

  @Column(nullable = false, unique = true)
  private String code;
  @Column(nullable = false)
  private String process;
  @Column(nullable = false)
  private String description;
  @Column(name = "permission_a", nullable = false)
  private String permissionA;
  @Column(name = "permission_b", nullable = false)
  private String permissionB;
  @Column(nullable = false)
  private String severity = "BLOCK";
  @Column(nullable = false)
  private boolean active = true;

  protected SodRule() {
  }

  public SodRule(String code, String process, String description, String permissionA, String permissionB,
      String severity) {
    this.code = code;
    this.process = process;
    this.description = description;
    this.permissionA = permissionA;
    this.permissionB = permissionB;
    this.severity = severity;
  }

  public void update(String description, String permissionA, String permissionB, String severity,
      boolean active) {
    this.description = description;
    this.permissionA = permissionA;
    this.permissionB = permissionB;
    this.severity = severity;
    this.active = active;
  }

  public boolean isBlocking() {
    return "BLOCK".equals(severity);
  }

  public String getCode() {
    return code;
  }

  public String getProcess() {
    return process;
  }

  public String getDescription() {
    return description;
  }

  public String getPermissionA() {
    return permissionA;
  }

  public String getPermissionB() {
    return permissionB;
  }

  public String getSeverity() {
    return severity;
  }

  public boolean isActive() {
    return active;
  }
}
