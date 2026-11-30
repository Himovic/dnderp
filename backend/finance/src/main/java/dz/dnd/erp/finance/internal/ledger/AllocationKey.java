package dz.dnd.erp.finance.internal.ledger;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Distribution key: value code → percentage (sum 100). */
@Entity
@Table(schema = "finance", name = "allocation_key")
public class AllocationKey {

  @Id
  private UUID id;
  @Column(name = "company_id", nullable = false)
  private UUID companyId;
  @Column(nullable = false)
  private String code;
  @Column(name = "axis_code", nullable = false)
  private String axisCode;
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false)
  private Map<String, BigDecimal> distribution;

  protected AllocationKey() {
  }

  public AllocationKey(UUID companyId, String code, String axisCode, Map<String, BigDecimal> distribution) {
    this.id = UUID.randomUUID();
    this.companyId = companyId;
    this.code = code;
    this.axisCode = axisCode;
    this.distribution = distribution;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getCode() {
    return code;
  }

  public String getAxisCode() {
    return axisCode;
  }

  public Map<String, BigDecimal> getDistribution() {
    return Map.copyOf(distribution);
  }
}
