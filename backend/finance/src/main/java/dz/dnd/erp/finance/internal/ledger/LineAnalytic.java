package dz.dnd.erp.finance.internal.ledger;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** Analytic distribution of an entry line on one axis value. */
@Entity
@Table(schema = "finance", name = "entry_line_analytic")
public class LineAnalytic {

  @Id
  private UUID id;
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "line_id", nullable = false)
  private EntryLine line;
  @Column(name = "axis_code", nullable = false)
  private String axisCode;
  @Column(name = "value_code", nullable = false)
  private String valueCode;
  @Column(nullable = false, precision = 20, scale = 2)
  private BigDecimal amount;

  protected LineAnalytic() {
  }

  LineAnalytic(EntryLine line, String axisCode, String valueCode, BigDecimal amount) {
    this.id = UUID.randomUUID();
    this.line = line;
    this.axisCode = axisCode;
    this.valueCode = valueCode;
    this.amount = amount;
  }

  public String getAxisCode() {
    return axisCode;
  }

  public String getValueCode() {
    return valueCode;
  }

  public BigDecimal getAmount() {
    return amount;
  }
}
