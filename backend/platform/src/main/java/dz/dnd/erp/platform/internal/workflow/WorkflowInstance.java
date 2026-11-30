package dz.dnd.erp.platform.internal.workflow;

import dz.dnd.erp.platform.api.WorkflowService.Status;
import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(schema = "platform", name = "workflow_instance")
public class WorkflowInstance extends AuditableEntity {

  @Column(name = "definition_id", nullable = false)
  private UUID definitionId;
  @Column(name = "company_id")
  private UUID companyId;
  @Column(name = "document_type", nullable = false)
  private String documentType;
  @Column(name = "document_id", nullable = false)
  private String documentId;
  @Column(name = "document_label")
  private String documentLabel;
  @Column(precision = 20, scale = 2)
  private BigDecimal amount;
  @JdbcTypeCode(SqlTypes.JSON)
  private Map<String, String> attributes;
  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Status status = Status.PENDING;
  @Column(nullable = false)
  private String initiator;
  @Column(name = "current_sequence")
  private Integer currentSequence;
  @Column(name = "completed_at")
  private Instant completedAt;

  protected WorkflowInstance() {
  }

  public WorkflowInstance(UUID definitionId, UUID companyId, String documentType, String documentId,
      String documentLabel, BigDecimal amount, Map<String, String> attributes, String initiator) {
    this.definitionId = definitionId;
    this.companyId = companyId;
    this.documentType = documentType;
    this.documentId = documentId;
    this.documentLabel = documentLabel;
    this.amount = amount;
    this.attributes = attributes;
    this.initiator = initiator;
  }

  public void moveTo(Integer sequence) {
    this.currentSequence = sequence;
  }

  public void complete(Status outcome) {
    this.status = outcome;
    this.completedAt = Instant.now();
    this.currentSequence = null;
  }

  public UUID getDefinitionId() {
    return definitionId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getDocumentType() {
    return documentType;
  }

  public String getDocumentId() {
    return documentId;
  }

  public String getDocumentLabel() {
    return documentLabel;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public Map<String, String> getAttributes() {
    return attributes == null ? Map.of() : Map.copyOf(attributes);
  }

  public Status getStatus() {
    return status;
  }

  public String getInitiator() {
    return initiator;
  }

  public Integer getCurrentSequence() {
    return currentSequence;
  }

  public Instant getCompletedAt() {
    return completedAt;
  }
}
