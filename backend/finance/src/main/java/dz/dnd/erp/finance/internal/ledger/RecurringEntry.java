package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Recurring entry template (rent, subscriptions…), generated as drafts at each due date. */
@Entity
@Table(schema = "finance", name = "recurring_entry")
public class RecurringEntry extends CompanyScopedEntity {

  @Column(name = "journal_id", nullable = false)
  private UUID journalId;
  @Column(nullable = false)
  private String label;
  @Column(nullable = false)
  private String frequency;
  @Column(name = "next_date", nullable = false)
  private LocalDate nextDate;
  @Column(name = "end_date")
  private LocalDate endDate;
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false)
  private List<Map<String, Object>> lines;
  @Column(nullable = false)
  private boolean active = true;

  protected RecurringEntry() {
  }

  public RecurringEntry(UUID companyId, UUID journalId, String label, String frequency, LocalDate nextDate,
      LocalDate endDate, List<Map<String, Object>> lines) {
    super(companyId);
    this.journalId = journalId;
    this.label = label;
    this.frequency = frequency;
    this.nextDate = nextDate;
    this.endDate = endDate;
    this.lines = lines;
  }

  public void advance() {
    nextDate = switch (frequency) {
      case "QUARTERLY" -> nextDate.plusMonths(3);
      case "YEARLY" -> nextDate.plusYears(1);
      default -> nextDate.plusMonths(1);
    };
    if (endDate != null && nextDate.isAfter(endDate)) {
      active = false;
    }
  }

  public UUID getJournalId() {
    return journalId;
  }

  public String getLabel() {
    return label;
  }

  public String getFrequency() {
    return frequency;
  }

  public LocalDate getNextDate() {
    return nextDate;
  }

  public boolean isActive() {
    return active;
  }

  public List<Map<String, Object>> getLines() {
    return List.copyOf(lines);
  }
}
