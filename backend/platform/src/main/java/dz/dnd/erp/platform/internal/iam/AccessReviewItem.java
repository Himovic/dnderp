package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "platform", name = "access_review_item")
public class AccessReviewItem extends AuditableEntity {

  @Column(name = "campaign_id", nullable = false)
  private UUID campaignId;
  @Column(name = "assignment_id", nullable = false)
  private UUID assignmentId;
  @Column(nullable = false)
  private String username;
  @Column(name = "role_code", nullable = false)
  private String roleCode;
  @Column(nullable = false)
  private String scope;
  private String reviewer;
  private String conflicts;
  private String decision;
  @Column(name = "decided_by")
  private String decidedBy;
  @Column(name = "decided_at")
  private Instant decidedAt;
  private String comment;

  protected AccessReviewItem() {
  }

  public AccessReviewItem(UUID campaignId, UUID assignmentId, String username, String roleCode, String scope,
      String reviewer, String conflicts) {
    this.campaignId = campaignId;
    this.assignmentId = assignmentId;
    this.username = username;
    this.roleCode = roleCode;
    this.scope = scope;
    this.reviewer = reviewer;
    this.conflicts = conflicts;
  }

  public void decide(String decision, String by, String comment) {
    this.decision = decision;
    this.decidedBy = by;
    this.decidedAt = Instant.now();
    this.comment = comment;
  }

  public UUID getCampaignId() {
    return campaignId;
  }

  public UUID getAssignmentId() {
    return assignmentId;
  }

  public String getUsername() {
    return username;
  }

  public String getRoleCode() {
    return roleCode;
  }

  public String getScope() {
    return scope;
  }

  public String getReviewer() {
    return reviewer;
  }

  public String getConflicts() {
    return conflicts;
  }

  public String getDecision() {
    return decision;
  }

  public String getDecidedBy() {
    return decidedBy;
  }

  public String getComment() {
    return comment;
  }
}
