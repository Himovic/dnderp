package dz.dnd.erp.platform.internal.iam;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** "Preparer ≠ validator" rule applied at execution time; can be deactivated by security admins. */
@Entity
@Table(schema = "platform", name = "sod_execution_rule")
public class SodExecutionRule {

  @Id
  private String code;
  @Column(nullable = false)
  private String process;
  @Column(nullable = false)
  private String description;
  @Column(nullable = false)
  private boolean active = true;

  protected SodExecutionRule() {
  }

  public SodExecutionRule(String code, String process, String description) {
    this.code = code;
    this.process = process;
    this.description = description;
  }

  public void setActive(boolean active) {
    this.active = active;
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

  public boolean isActive() {
    return active;
  }
}
