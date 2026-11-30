package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(schema = "finance", name = "journal")
public class Journal extends CompanyScopedEntity {

  @Column(nullable = false)
  private String code;
  @Column(nullable = false)
  private String label;
  @Column(name = "journal_type", nullable = false)
  private String journalType;
  @Column(name = "attachment_required", nullable = false)
  private boolean attachmentRequired;
  @Column(name = "attachment_threshold", precision = 20, scale = 2)
  private BigDecimal attachmentThreshold;
  @Column(name = "validation_required", nullable = false)
  private boolean validationRequired = true;
  @Column(nullable = false)
  private boolean active = true;

  protected Journal() {
  }

  public Journal(UUID companyId, String code, String label, String journalType) {
    super(companyId);
    this.code = code;
    this.label = label;
    this.journalType = journalType;
  }

  public void configure(String label, boolean attachmentRequired, BigDecimal attachmentThreshold,
      boolean validationRequired, boolean active) {
    this.label = label;
    this.attachmentRequired = attachmentRequired;
    this.attachmentThreshold = attachmentThreshold;
    this.validationRequired = validationRequired;
    this.active = active;
  }

  public String getCode() {
    return code;
  }

  public String getLabel() {
    return label;
  }

  public String getJournalType() {
    return journalType;
  }

  public boolean isAttachmentRequired() {
    return attachmentRequired;
  }

  public BigDecimal getAttachmentThreshold() {
    return attachmentThreshold;
  }

  public boolean isValidationRequired() {
    return validationRequired;
  }

  public boolean isActive() {
    return active;
  }
}
