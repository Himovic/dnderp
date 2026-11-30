package dz.dnd.erp.platform.internal.workflow;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Approval circuit of a document type (global or company-specific). */
@Entity
@Table(schema = "platform", name = "workflow_definition")
public class WorkflowDefinition extends AuditableEntity {

  @Column(name = "company_id")
  private UUID companyId;
  @Column(name = "document_type", nullable = false)
  private String documentType;
  @Column(nullable = false)
  private String name;
  @Column(nullable = false)
  private boolean active = true;

  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @JoinColumn(name = "definition_id", nullable = false)
  @OrderBy("sequenceNo ASC")
  private List<WorkflowStep> steps = new ArrayList<>();

  protected WorkflowDefinition() {
  }

  public WorkflowDefinition(UUID companyId, String documentType, String name) {
    this.companyId = companyId;
    this.documentType = documentType;
    this.name = name;
  }

  public void replaceSteps(List<WorkflowStep> newSteps) {
    steps.clear();
    steps.addAll(newSteps);
  }

  public void setActive(boolean active) {
    this.active = active;
  }

  public void rename(String name) {
    this.name = name;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getDocumentType() {
    return documentType;
  }

  public String getName() {
    return name;
  }

  public boolean isActive() {
    return active;
  }

  public List<WorkflowStep> getSteps() {
    return List.copyOf(steps);
  }
}
