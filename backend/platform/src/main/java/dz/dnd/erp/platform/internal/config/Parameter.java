package dz.dnd.erp.platform.internal.config;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

/** Dated parameter value (global when {@code companyId} is null). */
@Entity
@Table(schema = "platform", name = "parameter")
public class Parameter extends AuditableEntity {

  @Column(name = "param_key", nullable = false)
  private String key;
  @Column(name = "company_id")
  private UUID companyId;
  @Column(name = "value_type", nullable = false)
  private String valueType;
  @Column(name = "param_value", nullable = false)
  private String value;
  @Column(name = "valid_from", nullable = false)
  private LocalDate validFrom = LocalDate.of(2000, 1, 1);
  private String description;

  protected Parameter() {
  }

  public Parameter(String key, UUID companyId, String valueType, String value, LocalDate validFrom,
      String description) {
    this.key = key;
    this.companyId = companyId;
    this.valueType = valueType;
    this.value = value;
    this.validFrom = validFrom == null ? LocalDate.of(2000, 1, 1) : validFrom;
    this.description = description;
  }

  public void setValue(String value) {
    this.value = value;
  }

  public String getKey() {
    return key;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getValueType() {
    return valueType;
  }

  public String getValue() {
    return value;
  }

  public LocalDate getValidFrom() {
    return validFrom;
  }

  public String getDescription() {
    return description;
  }
}
