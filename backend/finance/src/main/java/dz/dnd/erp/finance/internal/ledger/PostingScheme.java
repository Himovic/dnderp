package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Accounting rules of a business event type (global default or company override). */
@Entity
@Table(schema = "finance", name = "posting_scheme")
public class PostingScheme extends AuditableEntity {

  @Column(name = "company_id")
  private UUID companyId;
  @Column(name = "event_type", nullable = false)
  private String eventType;
  @Column(name = "journal_code", nullable = false)
  private String journalCode;
  @Column(nullable = false)
  private String description;
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false)
  private List<Map<String, Object>> rules;

  protected PostingScheme() {
  }

  public PostingScheme(UUID companyId, String eventType, String journalCode, String description,
      List<Map<String, Object>> rules) {
    this.companyId = companyId;
    this.eventType = eventType;
    update(journalCode, description, rules);
  }

  public final void update(String journalCode, String description, List<Map<String, Object>> rules) {
    this.journalCode = journalCode;
    this.description = description;
    this.rules = rules;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getEventType() {
    return eventType;
  }

  public String getJournalCode() {
    return journalCode;
  }

  public String getDescription() {
    return description;
  }

  public List<Map<String, Object>> getRules() {
    return List.copyOf(rules);
  }
}
