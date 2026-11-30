package dz.dnd.erp.platform.internal.config;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** Internal control (PCI) with its mode and threshold. */
@Entity
@Table(schema = "platform", name = "control_rule")
public class ControlRule extends AuditableEntity {

  @Column(nullable = false)
  private String code;
  @Column(name = "company_id")
  private UUID companyId;
  @Column(nullable = false)
  private String mode;
  @Column(precision = 20, scale = 6)
  private BigDecimal threshold;
  @Column(nullable = false)
  private String description;

  protected ControlRule() {
  }

  public ControlRule(String code, UUID companyId, String mode, BigDecimal threshold, String description) {
    this.code = code;
    this.companyId = companyId;
    this.mode = mode;
    this.threshold = threshold;
    this.description = description;
  }

  public void update(String mode, BigDecimal threshold) {
    this.mode = mode;
    this.threshold = threshold;
  }

  public String getCode() {
    return code;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getMode() {
    return mode;
  }

  public BigDecimal getThreshold() {
    return threshold;
  }

  public String getDescription() {
    return description;
  }
}
