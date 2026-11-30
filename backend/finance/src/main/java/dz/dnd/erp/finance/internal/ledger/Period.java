package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Accounting period; modules can be closed one by one before the full closing. */
@Entity
@Table(schema = "finance", name = "period")
public class Period extends CompanyScopedEntity {

  @Column(name = "fiscal_year_id", nullable = false)
  private UUID fiscalYearId;
  @Column(nullable = false)
  private int number;
  @Column(name = "start_date", nullable = false)
  private LocalDate startDate;
  @Column(name = "end_date", nullable = false)
  private LocalDate endDate;
  @Column(nullable = false)
  private String status = "OPEN";
  @Column(name = "closed_modules", nullable = false)
  private String closedModules = "";

  protected Period() {
  }

  public Period(UUID companyId, UUID fiscalYearId, int number, LocalDate startDate, LocalDate endDate) {
    super(companyId);
    this.fiscalYearId = fiscalYearId;
    this.number = number;
    this.startDate = startDate;
    this.endDate = endDate;
  }

  public boolean isClosedFor(String module) {
    return "CLOSED".equals(status) || modules().contains(module);
  }

  public Set<String> modules() {
    Set<String> set = new LinkedHashSet<>();
    Arrays.stream(closedModules.split(",")).filter(s -> !s.isBlank()).forEach(set::add);
    return set;
  }

  public void closeModule(String module) {
    Set<String> set = modules();
    set.add(module);
    closedModules = String.join(",", set);
  }

  public void reopenModule(String module) {
    Set<String> set = modules();
    set.remove(module);
    closedModules = String.join(",", set);
  }

  public void close() {
    status = "CLOSED";
  }

  public void reopen() {
    status = "OPEN";
  }

  public boolean contains(LocalDate date) {
    return !date.isBefore(startDate) && !date.isAfter(endDate);
  }

  public UUID getFiscalYearId() {
    return fiscalYearId;
  }

  public int getNumber() {
    return number;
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
