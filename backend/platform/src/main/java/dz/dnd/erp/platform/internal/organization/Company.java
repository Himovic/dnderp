package dz.dnd.erp.platform.internal.organization;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
@Table(schema = "platform", name = "company")
public class Company extends AuditableEntity {

  @Column(nullable = false, unique = true)
  private String code;
  @Column(nullable = false)
  private String name;
  @Column(nullable = false)
  private String currency = "DZD";
  @Column(nullable = false)
  private String timezone = "Africa/Algiers";
  @Column(name = "weekend_days", nullable = false)
  private String weekendDays = "FRIDAY,SATURDAY";
  @Column(name = "fiscal_year_start_month", nullable = false)
  private int fiscalYearStartMonth = 1;
  @Column(nullable = false)
  private String country = "DZ";
  @Column(nullable = false)
  private boolean active = true;

  protected Company() {
  }

  public Company(String code, String name) {
    this.code = code;
    this.name = name;
  }

  public Set<DayOfWeek> weekend() {
    return Arrays.stream(weekendDays.split(",")).map(String::trim).filter(s -> !s.isEmpty())
        .map(DayOfWeek::valueOf).collect(Collectors.toSet());
  }

  public void update(String name, String currency, String timezone, Set<DayOfWeek> weekend,
      int fiscalYearStartMonth, boolean active) {
    this.name = name;
    this.currency = currency;
    this.timezone = timezone;
    this.weekendDays = weekend.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    this.fiscalYearStartMonth = fiscalYearStartMonth;
    this.active = active;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }

  public String getCurrency() {
    return currency;
  }

  public String getTimezone() {
    return timezone;
  }

  public int getFiscalYearStartMonth() {
    return fiscalYearStartMonth;
  }

  public String getCountry() {
    return country;
  }

  public boolean isActive() {
    return active;
  }
}
