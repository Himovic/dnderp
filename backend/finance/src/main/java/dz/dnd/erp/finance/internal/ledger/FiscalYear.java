package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(schema = "finance", name = "fiscal_year")
public class FiscalYear extends CompanyScopedEntity {

  @Column(nullable = false)
  private String code;
  @Column(name = "start_date", nullable = false)
  private LocalDate startDate;
  @Column(name = "end_date", nullable = false)
  private LocalDate endDate;
  @Column(nullable = false)
  private String status = "OPEN";

  protected FiscalYear() {
  }

  public FiscalYear(UUID companyId, String code, LocalDate startDate, LocalDate endDate) {
    super(companyId);
    this.code = code;
    this.startDate = startDate;
    this.endDate = endDate;
  }

  public void close() {
    this.status = "CLOSED";
  }

  public boolean isClosed() {
    return "CLOSED".equals(status);
  }

  public String getCode() {
    return code;
  }

  public LocalDate getStartDate() {
    return startDate;
  }

  public LocalDate getEndDate() {
    return endDate;
  }

  public String getStatus() {
    return status;
  }
}
