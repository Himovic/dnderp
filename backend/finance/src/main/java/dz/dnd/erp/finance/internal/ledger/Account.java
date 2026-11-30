package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(schema = "finance", name = "account")
public class Account extends CompanyScopedEntity {

  @Column(name = "chart_id", nullable = false)
  private UUID chartId;
  @Column(nullable = false)
  private String number;
  @Column(name = "label_fr", nullable = false)
  private String labelFr;
  @Column(name = "label_ar")
  private String labelAr;
  @Column(name = "account_class", nullable = false)
  private int accountClass;
  @Column(nullable = false)
  private String auxiliary = "NONE";
  @Column(nullable = false)
  private boolean lettering;
  @Column(name = "analytic_required", nullable = false)
  private boolean analyticRequired;
  @Column(nullable = false)
  private boolean postable = true;
  @Column(name = "group_account")
  private String groupAccount;
  @Column(nullable = false)
  private boolean active = true;

  protected Account() {
  }

  public Account(UUID companyId, UUID chartId, String number, String labelFr, String labelAr) {
    super(companyId);
    this.chartId = chartId;
    this.number = number;
    this.labelFr = labelFr;
    this.labelAr = labelAr;
    this.accountClass = Character.getNumericValue(number.charAt(0));
    if (number.startsWith("40")) {
      auxiliary = "SUPPLIER";
    } else if (number.startsWith("41")) {
      auxiliary = "CUSTOMER";
    } else if (number.startsWith("42")) {
      auxiliary = "EMPLOYEE";
    }
    this.lettering = !"NONE".equals(auxiliary);
  }

  public void configure(String labelFr, String labelAr, boolean analyticRequired, boolean lettering,
      String groupAccount, boolean active, boolean postable) {
    this.labelFr = labelFr;
    this.labelAr = labelAr;
    this.analyticRequired = analyticRequired;
    this.lettering = lettering;
    this.groupAccount = groupAccount;
    this.active = active;
    this.postable = postable;
  }

  public void setAnalyticRequired(boolean analyticRequired) {
    this.analyticRequired = analyticRequired;
  }

  public UUID getChartId() {
    return chartId;
  }

  public String getNumber() {
    return number;
  }

  public String getLabelFr() {
    return labelFr;
  }

  public String getLabelAr() {
    return labelAr;
  }

  public int getAccountClass() {
    return accountClass;
  }

  public String getAuxiliary() {
    return auxiliary;
  }

  public boolean isLettering() {
    return lettering;
  }

  public boolean isAnalyticRequired() {
    return analyticRequired;
  }

  public boolean isPostable() {
    return postable;
  }

  public String getGroupAccount() {
    return groupAccount;
  }

  public boolean isActive() {
    return active;
  }
}
