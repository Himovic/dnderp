package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.Scope;
import dz.dnd.erp.platform.api.ScopeType;
import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Justified exception to a blocking SoD rule, approved by a different security administrator. */
@Entity
@Table(schema = "platform", name = "sod_override")
public class SodOverride extends AuditableEntity {

  public enum Status { PENDING, APPROVED, REJECTED, CONSUMED }

  @Column(name = "user_id", nullable = false)
  private UUID userId;
  @Column(name = "role_id", nullable = false)
  private UUID roleId;
  @Enumerated(EnumType.STRING)
  @Column(name = "scope_type", nullable = false)
  private ScopeType scopeType;
  @Column(name = "scope_value", nullable = false)
  private String scopeValue;
  @Column(name = "rule_codes", nullable = false)
  private String ruleCodes;
  @Column(nullable = false)
  private String justification;
  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Status status = Status.PENDING;
  @Column(name = "requested_by", nullable = false)
  private String requestedBy;
  @Column(name = "decided_by")
  private String decidedBy;
  @Column(name = "decided_at")
  private Instant decidedAt;
  @Column(name = "valid_to")
  private LocalDate validTo;

  protected SodOverride() {
  }

  public SodOverride(UUID userId, UUID roleId, Scope scope, String ruleCodes, String justification,
      String requestedBy, LocalDate validTo) {
    this.userId = userId;
    this.roleId = roleId;
    this.scopeType = scope.type();
    this.scopeValue = scope.value();
    this.ruleCodes = ruleCodes;
    this.justification = justification;
    this.requestedBy = requestedBy;
    this.validTo = validTo;
  }

  public void decide(boolean approve, String by) {
    this.status = approve ? Status.APPROVED : Status.REJECTED;
    this.decidedBy = by;
    this.decidedAt = Instant.now();
  }

  public void consume() {
    this.status = Status.CONSUMED;
  }

  public boolean matches(UUID user, UUID role, Scope scope) {
    return userId.equals(user) && roleId.equals(role) && scopeType == scope.type()
        && scopeValue.equals(scope.value());
  }

  public UUID getUserId() {
    return userId;
  }

  public UUID getRoleId() {
    return roleId;
  }

  public Scope scope() {
    return new Scope(scopeType, scopeValue);
  }

  public String getRuleCodes() {
    return ruleCodes;
  }

  public String getJustification() {
    return justification;
  }

  public Status getStatus() {
    return status;
  }

  public String getRequestedBy() {
    return requestedBy;
  }

  public String getDecidedBy() {
    return decidedBy;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }

  public LocalDate getValidTo() {
    return validTo;
  }
}
