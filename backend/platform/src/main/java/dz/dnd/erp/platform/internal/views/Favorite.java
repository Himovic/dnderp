package dz.dnd.erp.platform.internal.views;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "platform", name = "favorite")
public class Favorite {

  @Id
  private UUID id;
  @Column(nullable = false)
  private String owner;
  @Column(name = "entity_type", nullable = false)
  private String entityType;
  @Column(name = "entity_id", nullable = false)
  private String entityId;
  @Column(nullable = false)
  private String label;
  @Column(nullable = false)
  private String link;
  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected Favorite() {
  }

  public Favorite(String owner, String entityType, String entityId, String label, String link) {
    this.id = UUID.randomUUID();
    this.owner = owner;
    this.entityType = entityType;
    this.entityId = entityId;
    this.label = label;
    this.link = link;
    this.createdAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public String getOwner() {
    return owner;
  }

  public String getEntityType() {
    return entityType;
  }

  public String getEntityId() {
    return entityId;
  }

  public String getLabel() {
    return label;
  }

  public String getLink() {
    return link;
  }
}
