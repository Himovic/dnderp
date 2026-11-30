package dz.dnd.erp.platform.internal.notification;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Arrays;

@Entity
@Table(schema = "platform", name = "webhook_subscription")
public class WebhookSubscription extends AuditableEntity {

  @Column(nullable = false)
  private String name;
  @Column(nullable = false)
  private String url;
  @Column(name = "event_types", nullable = false)
  private String eventTypes;
  @Column(nullable = false)
  private String secret;
  @Column(nullable = false)
  private boolean active = true;

  protected WebhookSubscription() {
  }

  public WebhookSubscription(String name, String url, String eventTypes, String secret) {
    this.name = name;
    this.url = url;
    this.eventTypes = eventTypes;
    this.secret = secret;
  }

  public boolean accepts(String eventType) {
    return active && Arrays.stream(eventTypes.split(",")).map(String::trim)
        .anyMatch(t -> "*".equals(t) || t.equals(eventType));
  }

  public String getName() {
    return name;
  }

  public String getUrl() {
    return url;
  }

  public String getEventTypes() {
    return eventTypes;
  }

  public String getSecret() {
    return secret;
  }

  public boolean isActive() {
    return active;
  }
}
