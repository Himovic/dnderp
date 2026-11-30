package dz.dnd.erp.platform.internal.helpdesk;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

/** ERP support ticket with SLA (KPI "Support ERP"). */
@Entity
@Table(schema = "platform", name = "helpdesk_ticket")
public class Ticket extends AuditableEntity {

  @Column(nullable = false, unique = true)
  private String number;
  @Column(nullable = false)
  private String title;
  @Column(nullable = false)
  private String description;
  @Column(nullable = false)
  private String priority;
  @Column(nullable = false)
  private String category = "GENERAL";
  @Column(nullable = false)
  private String status = "OPEN";
  @Column(nullable = false)
  private String requester;
  private String assignee;
  @Column(name = "sla_due_at", nullable = false)
  private Instant slaDueAt;
  @Column(nullable = false)
  private boolean escalated;
  @Column(name = "resolved_at")
  private Instant resolvedAt;
  private String resolution;

  protected Ticket() {
  }

  public Ticket(String number, String title, String description, String priority, String category,
      String requester, Instant slaDueAt) {
    this.number = number;
    this.title = title;
    this.description = description;
    this.priority = priority;
    this.category = category == null ? "GENERAL" : category;
    this.requester = requester;
    this.slaDueAt = slaDueAt;
  }

  public void assign(String assignee) {
    this.assignee = assignee;
    if ("OPEN".equals(status)) {
      this.status = "IN_PROGRESS";
    }
  }

  public void resolve(String resolution) {
    this.status = "RESOLVED";
    this.resolution = resolution;
    this.resolvedAt = Instant.now();
  }

  public void close() {
    this.status = "CLOSED";
  }

  public void reopen() {
    this.status = "IN_PROGRESS";
    this.resolvedAt = null;
  }

  public void markEscalated() {
    this.escalated = true;
  }

  public boolean isOpen() {
    return !"RESOLVED".equals(status) && !"CLOSED".equals(status);
  }

  public String getNumber() {
    return number;
  }

  public String getTitle() {
    return title;
  }

  public String getDescription() {
    return description;
  }

  public String getPriority() {
    return priority;
  }

  public String getCategory() {
    return category;
  }

  public String getStatus() {
    return status;
  }

  public String getRequester() {
    return requester;
  }

  public String getAssignee() {
    return assignee;
  }

  public Instant getSlaDueAt() {
    return slaDueAt;
  }

  public boolean isEscalated() {
    return escalated;
  }

  public Instant getResolvedAt() {
    return resolvedAt;
  }

  public String getResolution() {
    return resolution;
  }
}
