package dz.dnd.erp.platform.internal.workflow;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "platform", name = "workflow_task")
public class WorkflowTask extends AuditableEntity {

  @Column(name = "instance_id", nullable = false)
  private UUID instanceId;
  @Column(name = "step_id", nullable = false)
  private UUID stepId;
  @Column(name = "sequence_no", nullable = false)
  private int sequenceNo;
  @Column(name = "step_name", nullable = false)
  private String stepName;
  @Column(name = "approver_role", nullable = false)
  private String approverRole;
  @Column(nullable = false)
  private String status = "PENDING";
  @Column(name = "due_at")
  private Instant dueAt;
  @Column(nullable = false)
  private boolean escalated;
  @Column(name = "decided_by")
  private String decidedBy;
  @Column(name = "on_behalf_of")
  private String onBehalfOf;
  @Column(name = "decided_at")
  private Instant decidedAt;
  private String comment;
  private String signature;

  protected WorkflowTask() {
  }

  public WorkflowTask(UUID instanceId, WorkflowStep step, Instant dueAt) {
    this.instanceId = instanceId;
    this.stepId = step.getId();
    this.sequenceNo = step.getSequenceNo();
    this.stepName = step.getName();
    this.approverRole = step.getApproverRole();
    this.dueAt = dueAt;
  }

  public void decide(String outcome, String by, String onBehalf, String comment, String signature) {
    this.status = outcome;
    this.decidedBy = by;
    this.onBehalfOf = onBehalf;
    this.decidedAt = Instant.now();
    this.comment = comment;
    this.signature = signature;
  }

  public void cancel() {
    this.status = "CANCELLED";
  }

  public void markEscalated() {
    this.escalated = true;
  }

  public boolean isPending() {
    return "PENDING".equals(status);
  }

  public UUID getInstanceId() {
    return instanceId;
  }

  public UUID getStepId() {
    return stepId;
  }

  public int getSequenceNo() {
    return sequenceNo;
  }

  public String getStepName() {
    return stepName;
  }

  public String getApproverRole() {
    return approverRole;
  }

  public String getStatus() {
    return status;
  }

  public Instant getDueAt() {
    return dueAt;
  }

  public boolean isEscalated() {
    return escalated;
  }

  public String getDecidedBy() {
    return decidedBy;
  }

  public String getOnBehalfOf() {
    return onBehalfOf;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }

  public String getComment() {
    return comment;
  }

  public String getSignature() {
    return signature;
  }
}
