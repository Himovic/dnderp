package dz.dnd.erp.platform.api;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Companies, sites and working calendars. */
public interface OrganizationDirectory {

  record CompanyInfo(UUID id, String code, String name, String currency, String timezone,
      Set<DayOfWeek> weekend, int fiscalYearStartMonth) {
    public CompanyInfo {
      weekend = Set.copyOf(weekend);
    }
  }

  record SiteInfo(UUID id, UUID companyId, String code, String name, String kind) {
  }

  Optional<CompanyInfo> company(UUID id);

  Optional<CompanyInfo> companyByCode(String code);

  Optional<SiteInfo> site(UUID id);

  boolean isWorkingDay(UUID companyId, LocalDate date);

  /** Adds {@code days} working days (week-end and holidays excluded). */
  LocalDate addWorkingDays(UUID companyId, LocalDate from, int days);
}
