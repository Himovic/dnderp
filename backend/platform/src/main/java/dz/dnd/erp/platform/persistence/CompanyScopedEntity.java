package dz.dnd.erp.platform.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.util.UUID;

/** Business entity owned by a company (multi-company scoping, unlimited number of companies). */
@MappedSuperclass
public abstract class CompanyScopedEntity extends AuditableEntity {

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  protected CompanyScopedEntity() {
  }

  protected CompanyScopedEntity(UUID companyId) {
    this.companyId = companyId;
  }

  public UUID getCompanyId() {
    return companyId;
  }
}
