package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

/** Periodic review of access rights (SCE-041). */
@Entity
@Table(schema = "platform", name = "access_review_campaign")
public class AccessReviewCampaign extends AuditableEntity {

  @Column(nullable = false)
  private String name;
  @Column(nullable = false)
  private String status = "OPEN";
  @Column(name = "opened_by", nullable = false)
  private String openedBy;
  @Column(name = "closed_by")
  private String closedBy;
  @Column(name = "closed_at")
  private Instant closedAt;
  private String minutes;

  protected AccessReviewCampaign() {
  }

  public AccessReviewCampaign(String name, String openedBy) {
    this.name = name;
    this.openedBy = openedBy;
  }

  public void close(String by, String minutes) {
    this.status = "CLOSED";
    this.closedBy = by;
    this.closedAt = Instant.now();
    this.minutes = minutes;
  }

  public String getName() {
    return name;
  }

  public String getStatus() {
    return status;
  }

  public String getOpenedBy() {
    return openedBy;
  }

  public String getClosedBy() {
    return closedBy;
  }

  public Instant getClosedAt() {
    return closedAt;
  }

  public String getMinutes() {
    return minutes;
  }
}
