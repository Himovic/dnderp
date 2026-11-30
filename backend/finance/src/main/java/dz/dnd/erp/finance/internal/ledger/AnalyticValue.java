package dz.dnd.erp.finance.internal.ledger;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(schema = "finance", name = "analytic_value")
public class AnalyticValue {

  @Id
  private UUID id;
  @Column(name = "axis_id", nullable = false)
  private UUID axisId;
  @Column(nullable = false)
  private String code;
  @Column(nullable = false)
  private String label;
  @Column(name = "parent_code")
  private String parentCode;
  @Column(nullable = false)
  private boolean active = true;

  protected AnalyticValue() {
  }

  public AnalyticValue(UUID axisId, String code, String label, String parentCode) {
    this.id = UUID.randomUUID();
    this.axisId = axisId;
    this.code = code;
    this.label = label;
    this.parentCode = parentCode;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAxisId() {
    return axisId;
  }

  public String getCode() {
    return code;
  }

  public String getLabel() {
    return label;
  }

  public String getParentCode() {
    return parentCode;
  }

  public boolean isActive() {
    return active;
  }
}
