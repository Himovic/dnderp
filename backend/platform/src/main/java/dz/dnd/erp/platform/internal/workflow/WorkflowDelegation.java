package dz.dnd.erp.platform.internal.workflow;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Dated delegation of approval rights (optionally limited to one role). */
@Entity
@Table(schema = "platform", name = "workflow_delegation")
public class WorkflowDelegation extends AuditableEntity {

  @Column(nullable = false)
  private String delegator;
  @Column(nullable = false)
  private String delegate;
  @Column(name = "role_code")
  private String roleCode;
  @Column(name = "valid_from", nullable = false)
  private LocalDate validFrom;
  @Column(name = "valid_to", nullable = false)
  private LocalDate validTo;
  private String reason;

  protected WorkflowDelegation() {
  }

  public WorkflowDelegation(String delegator, String delegate, String roleCode, LocalDate validFrom,
      LocalDate validTo, String reason) {
    this.delegator = delegator;
    this.delegate = delegate;
    this.roleCode = roleCode;
    this.validFrom = validFrom;
    this.validTo = validTo;
    this.reason = reason;
  }

  public boolean activeOn(LocalDate date) {
    return !date.isBefore(validFrom) && !date.isAfter(validTo);
  }

  public String getDelegator() {
    return delegator;
  }

  public String getDelegate() {
    return delegate;
  }

  public String getRoleCode() {
    return roleCode;
  }

  public LocalDate getValidFrom() {
    return validFrom;
  }

  public LocalDate getValidTo() {
    return validTo;
  }

  public String getReason() {
    return reason;
  }
}
