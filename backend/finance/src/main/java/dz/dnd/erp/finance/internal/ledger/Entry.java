package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Journal entry. Once VALIDATED it is immutable: corrections are made by reversal. */
@Entity
@Table(schema = "finance", name = "entry")
public class Entry extends CompanyScopedEntity {

  @Column(name = "journal_id", nullable = false)
  private UUID journalId;
  @Column(name = "period_id", nullable = false)
  private UUID periodId;
  private String number;
  @Column(name = "entry_date", nullable = false)
  private LocalDate entryDate;
  private String reference;
  @Column(nullable = false)
  private String description;
  @Column(nullable = false)
  private String status = "DRAFT";
  @Column(name = "source_module")
  private String sourceModule;
  @Column(name = "source_type")
  private String sourceType;
  @Column(name = "source_id")
  private String sourceId;
  @Column(name = "reversal_of")
  private UUID reversalOf;
  @Column(name = "reversed_by")
  private UUID reversedBy;
  @Column(name = "total_debit", nullable = false, precision = 20, scale = 2)
  private BigDecimal totalDebit = BigDecimal.ZERO;
  @Column(name = "total_credit", nullable = false, precision = 20, scale = 2)
  private BigDecimal totalCredit = BigDecimal.ZERO;
  @Column(name = "validated_by")
  private String validatedBy;
  @Column(name = "validated_at")
  private Instant validatedAt;

  @OneToMany(mappedBy = "entry", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @OrderBy("lineNo")
  private List<EntryLine> lines = new ArrayList<>();

  protected Entry() {
  }

  public Entry(UUID companyId, UUID journalId, UUID periodId, LocalDate entryDate, String reference,
      String description) {
    super(companyId);
    this.journalId = journalId;
    this.periodId = periodId;
    this.entryDate = entryDate;
    this.reference = reference;
    this.description = description;
  }

  public void source(String module, String type, String id) {
    this.sourceModule = module;
    this.sourceType = type;
    this.sourceId = id;
  }

  public void replaceLines(List<EntryLine> newLines) {
    requireDraft();
    lines.clear();
    int no = 1;
    for (EntryLine l : newLines) {
      l.attach(this, no++);
      lines.add(l);
    }
    totalDebit = lines.stream().map(EntryLine::getDebit).reduce(BigDecimal.ZERO, BigDecimal::add);
    totalCredit = lines.stream().map(EntryLine::getCredit).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  /** Reference and description of a draft (null keeps the current value). */
  public void updateHeader(String newReference, String newDescription) {
    requireDraft();
    if (newReference != null) {
      this.reference = newReference;
    }
    if (newDescription != null) {
      this.description = newDescription;
    }
  }

  public void requireDraft() {
    if (!"DRAFT".equals(status)) {
      throw new BusinessException("FIN_ENTRY_IMMUTABLE", number);
    }
  }

  public void validate(String number, String by) {
    requireDraft();
    this.number = number;
    this.status = "VALIDATED";
    this.validatedBy = by;
    this.validatedAt = Instant.now();
  }

  public void markReversalOf(UUID original) {
    this.reversalOf = original;
  }

  public void markReversedBy(UUID reversal) {
    this.reversedBy = reversal;
  }

  public boolean isValidated() {
    return "VALIDATED".equals(status);
  }

  public UUID getJournalId() {
    return journalId;
  }

  public UUID getPeriodId() {
    return periodId;
  }

  public String getNumber() {
    return number;
  }

  public LocalDate getEntryDate() {
    return entryDate;
  }

  public String getReference() {
    return reference;
  }

  public String getDescription() {
    return description;
  }

  public String getStatus() {
    return status;
  }

  public String getSourceModule() {
    return sourceModule;
  }

  public String getSourceType() {
    return sourceType;
  }

  public String getSourceId() {
    return sourceId;
  }

  public UUID getReversalOf() {
    return reversalOf;
  }

  public UUID getReversedBy() {
    return reversedBy;
  }

  public BigDecimal getTotalDebit() {
    return totalDebit;
  }

  public BigDecimal getTotalCredit() {
    return totalCredit;
  }

  public String getValidatedBy() {
    return validatedBy;
  }

  public Instant getValidatedAt() {
    return validatedAt;
  }

  public List<EntryLine> getLines() {
    return List.copyOf(lines);
  }
}
