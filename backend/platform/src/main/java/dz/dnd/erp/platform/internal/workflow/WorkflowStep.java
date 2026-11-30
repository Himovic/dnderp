package dz.dnd.erp.platform.internal.workflow;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

/**
 * Step of a circuit. Steps sharing a sequence number run in parallel. A step applies when the amount
 * is within [minAmount, maxAmount) and the optional attribute condition matches.
 */
@Entity
@Table(schema = "platform", name = "workflow_step")
public class WorkflowStep {

  @Id
  private UUID id;
  @Column(name = "sequence_no", nullable = false)
  private int sequenceNo;
  @Column(nullable = false)
  private String name;
  @Column(name = "approver_role", nullable = false)
  private String approverRole;
  @Column(name = "min_amount", precision = 20, scale = 2)
  private BigDecimal minAmount;
  @Column(name = "max_amount", precision = 20, scale = 2)
  private BigDecimal maxAmount;
  @Column(name = "condition_attribute")
  private String conditionAttribute;
  @Column(name = "condition_values")
  private String conditionValues;
  @Column(name = "escalation_hours")
  private Integer escalationHours;
  @Column(name = "escalation_role")
  private String escalationRole;

  protected WorkflowStep() {
  }

  public WorkflowStep(int sequenceNo, String name, String approverRole, BigDecimal minAmount, BigDecimal maxAmount,
      String conditionAttribute, String conditionValues, Integer escalationHours, String escalationRole) {
    this.id = UUID.randomUUID();
    this.sequenceNo = sequenceNo;
    this.name = name;
    this.approverRole = approverRole;
    this.minAmount = minAmount;
    this.maxAmount = maxAmount;
    this.conditionAttribute = conditionAttribute;
    this.conditionValues = conditionValues;
    this.escalationHours = escalationHours;
    this.escalationRole = escalationRole;
  }

  public boolean appliesTo(BigDecimal amount, Map<String, String> attributes) {
    if (minAmount != null && (amount == null || amount.compareTo(minAmount) < 0)) {
      return false;
    }
    if (maxAmount != null && amount != null && amount.compareTo(maxAmount) >= 0) {
      return false;
    }
    if (conditionAttribute != null && !conditionAttribute.isBlank()) {
      String value = attributes.get(conditionAttribute);
      return value != null && Arrays.stream(conditionValues.split(",")).map(String::trim)
          .anyMatch(v -> v.equalsIgnoreCase(value));
    }
    return true;
  }

  public UUID getId() {
    return id;
  }

  public int getSequenceNo() {
    return sequenceNo;
  }

  public String getName() {
    return name;
  }

  public String getApproverRole() {
    return approverRole;
  }

  public BigDecimal getMinAmount() {
    return minAmount;
  }

  public BigDecimal getMaxAmount() {
    return maxAmount;
  }

  public String getConditionAttribute() {
    return conditionAttribute;
  }

  public String getConditionValues() {
    return conditionValues;
  }

  public Integer getEscalationHours() {
    return escalationHours;
  }

  public String getEscalationRole() {
    return escalationRole;
  }
}
