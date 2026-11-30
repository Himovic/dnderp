package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Arrays;
import java.util.UUID;

/** Analytic axis (cost centre, activity, site, product, order, equipment, project…), unlimited. */
@Entity
@Table(schema = "finance", name = "analytic_axis")
public class AnalyticAxis extends CompanyScopedEntity {

  @Column(nullable = false)
  private String code;
  @Column(nullable = false)
  private String label;
  @Column(name = "required_for_classes", nullable = false)
  private String requiredForClasses = "";

  protected AnalyticAxis() {
  }

  public AnalyticAxis(UUID companyId, String code, String label, String requiredForClasses) {
    super(companyId);
    this.code = code;
    this.label = label;
    this.requiredForClasses = requiredForClasses == null ? "" : requiredForClasses;
  }

  public boolean requiredFor(int accountClass) {
    return Arrays.stream(requiredForClasses.split(",")).map(String::trim)
        .anyMatch(c -> c.equals(String.valueOf(accountClass)));
  }

  public String getCode() {
    return code;
  }

  public String getLabel() {
    return label;
  }

  public String getRequiredForClasses() {
    return requiredForClasses;
  }
}
