package dz.dnd.erp.platform.internal.views;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Saved configuration of a list screen: columns, filters, sorts (private or shared). */
@Entity
@Table(schema = "platform", name = "saved_view")
public class SavedView extends AuditableEntity {

  @Column(nullable = false)
  private String owner;
  @Column(name = "list_key", nullable = false)
  private String listKey;
  @Column(nullable = false)
  private String name;
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false)
  private Map<String, Object> definition;
  @Column(nullable = false)
  private boolean shared;
  @Column(name = "is_default", nullable = false)
  private boolean defaultView;

  protected SavedView() {
  }

  public SavedView(String owner, String listKey, String name, Map<String, Object> definition, boolean shared,
      boolean defaultView) {
    this.owner = owner;
    this.listKey = listKey;
    update(name, definition, shared, defaultView);
  }

  public final void update(String name, Map<String, Object> definition, boolean shared, boolean defaultView) {
    this.name = name;
    this.definition = definition;
    this.shared = shared;
    this.defaultView = defaultView;
  }

  public String getOwner() {
    return owner;
  }

  public String getListKey() {
    return listKey;
  }

  public String getName() {
    return name;
  }

  public Map<String, Object> getDefinition() {
    return definition;
  }

  public boolean isShared() {
    return shared;
  }

  public boolean isDefaultView() {
    return defaultView;
  }
}
