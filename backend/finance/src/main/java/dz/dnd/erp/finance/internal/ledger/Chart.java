package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/** Chart of accounts of a company (several charts allowed, one default). */
@Entity
@Table(schema = "finance", name = "chart")
public class Chart extends CompanyScopedEntity {

  @Column(nullable = false)
  private String code;
  @Column(nullable = false)
  private String label;
  @Column(name = "is_default", nullable = false)
  private boolean defaultChart = true;

  protected Chart() {
  }

  public Chart(UUID companyId, String code, String label, boolean defaultChart) {
    super(companyId);
    this.code = code;
    this.label = label;
    this.defaultChart = defaultChart;
  }

  public String getCode() {
    return code;
  }

  public String getLabel() {
    return label;
  }

  public boolean isDefaultChart() {
    return defaultChart;
  }
}
