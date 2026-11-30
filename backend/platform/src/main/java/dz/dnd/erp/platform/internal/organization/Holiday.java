package dz.dnd.erp.platform.internal.organization;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

/** Public holiday; religious holidays (variable date) are entered every year. */
@Entity
@Table(schema = "platform", name = "holiday")
public class Holiday extends CompanyScopedEntity {

  @Column(name = "holiday_date", nullable = false)
  private LocalDate date;
  @Column(nullable = false)
  private String label;

  protected Holiday() {
  }

  public Holiday(UUID companyId, LocalDate date, String label) {
    super(companyId);
    this.date = date;
    this.label = label;
  }

  public LocalDate getDate() {
    return date;
  }

  public String getLabel() {
    return label;
  }
}
