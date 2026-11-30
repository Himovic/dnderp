package dz.dnd.erp.platform.internal.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "platform", name = "notification")
public class Notification {

  @Id
  private UUID id;
  @Column(nullable = false)
  private String recipient;
  @Column(nullable = false)
  private String category;
  @Column(nullable = false)
  private String title;
  private String body;
  private String link;
  @Column(name = "read_at")
  private Instant readAt;
  @Column(nullable = false)
  private boolean emailed;
  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected Notification() {
  }

  public Notification(String recipient, String category, String title, String body, String link) {
    this.id = UUID.randomUUID();
    this.recipient = recipient;
    this.category = category;
    this.title = title.length() > 300 ? title.substring(0, 300) : title;
    this.body = body != null && body.length() > 4000 ? body.substring(0, 4000) : body;
    this.link = link;
    this.createdAt = Instant.now();
  }

  public void markRead() {
    if (readAt == null) {
      readAt = Instant.now();
    }
  }

  public void markEmailed() {
    this.emailed = true;
  }

  public UUID getId() {
    return id;
  }

  public String getRecipient() {
    return recipient;
  }

  public String getCategory() {
    return category;
  }

  public String getTitle() {
    return title;
  }

  public String getBody() {
    return body;
  }

  public String getLink() {
    return link;
  }

  public Instant getReadAt() {
    return readAt;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
