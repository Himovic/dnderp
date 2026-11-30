package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.Scope;
import dz.dnd.erp.platform.api.ScopeType;
import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

/** Role × perimeter × validity period for a user. */
@Entity
@Table(schema = "platform", name = "role_assignment")
public class RoleAssignment extends AuditableEntity {

  @Column(name = "user_id", nullable = false)
  private UUID userId;
  @Column(name = "role_id", nullable = false)
  private UUID roleId;
  @Enumerated(EnumType.STRING)
  @Column(name = "scope_type", nullable = false)
  private ScopeType scopeType = ScopeType.GLOBAL;
  @Column(name = "scope_value", nullable = false)
  private String scopeValue = "*";
  @Column(name = "valid_from", nullable = false)
  private LocalDate validFrom;
  @Column(name = "valid_to")
  private LocalDate validTo;
  @Column(name = "sod_override_id")
  private UUID sodOverrideId;
  @Column(nullable = false)
  private boolean revoked;
  @Column(name = "revoked_reason")
  private String revokedReason;

  protected RoleAssignment() {
  }

  public RoleAssignment(UUID userId, UUID roleId, Scope scope, LocalDate validFrom, LocalDate validTo,
      UUID sodOverrideId) {
    this.userId = userId;
    this.roleId = roleId;
    this.scopeType = scope.type();
    this.scopeValue = scope.value();
    this.validFrom = validFrom == null ? LocalDate.now() : validFrom;
    this.validTo = validTo;
    this.sodOverrideId = sodOverrideId;
  }

  public boolean isValidOn(LocalDate date) {
    return !revoked && !date.isBefore(validFrom) && (validTo == null || !date.isAfter(validTo));
  }

  public void revoke(String reason) {
    this.revoked = true;
    this.revokedReason = reason;
  }

  public Scope scope() {
    return new Scope(scopeType, scopeValue);
  }

  public UUID getUserId() {
    return userId;
  }

  public UUID getRoleId() {
    return roleId;
  }

  public LocalDate getValidFrom() {
    return validFrom;
  }

  public LocalDate getValidTo() {
    return validTo;
  }

  public UUID getSodOverrideId() {
    return sodOverrideId;
  }

  public boolean isRevoked() {
    return revoked;
  }

  public String getRevokedReason() {
    return revokedReason;
  }
}
