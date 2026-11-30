package dz.dnd.erp.platform.internal.dms;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(schema = "platform", name = "document")
public class DocumentEntity extends AuditableEntity {

  @Column(name = "company_id")
  private UUID companyId;
  @Column(name = "entity_type", nullable = false)
  private String entityType;
  @Column(name = "entity_id", nullable = false)
  private String entityId;
  @Column(name = "doc_type", nullable = false)
  private String docType;
  @Column(nullable = false)
  private String title;
  @Column(name = "current_version", nullable = false)
  private int currentVersion = 1;
  @Column(name = "retention_until", nullable = false)
  private LocalDate retentionUntil;
  @Column(name = "legal_hold", nullable = false)
  private boolean legalHold;

  protected DocumentEntity() {
  }

  public DocumentEntity(UUID companyId, String entityType, String entityId, String docType, String title,
      LocalDate retentionUntil) {
    this.companyId = companyId;
    this.entityType = entityType;
    this.entityId = entityId;
    this.docType = docType == null ? "OTHER" : docType;
    this.title = title;
    this.retentionUntil = retentionUntil;
  }

  public int nextVersion() {
    return ++currentVersion;
  }

  public void setLegalHold(boolean legalHold) {
    this.legalHold = legalHold;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getEntityType() {
    return entityType;
  }

  public String getEntityId() {
    return entityId;
  }

  public String getDocType() {
    return docType;
  }

  public String getTitle() {
    return title;
  }

  public int getCurrentVersion() {
    return currentVersion;
  }

  public LocalDate getRetentionUntil() {
    return retentionUntil;
  }

  public boolean isLegalHold() {
    return legalHold;
  }
}
