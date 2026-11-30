package dz.dnd.erp.platform.internal.organization;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.OrganizationDirectory;
import dz.dnd.erp.platform.internal.common.Errors;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrganizationService implements OrganizationDirectory {

  static final String PERM_READ = "platform:organization:read";
  static final String PERM_ADMIN = "platform:organization:admin";

  private final CompanyRepository companies;
  private final SiteRepository sites;
  private final HolidayRepository holidays;
  private final AccessControl access;
  private final AuditTrail audit;

  OrganizationService(CompanyRepository companies, SiteRepository sites, HolidayRepository holidays,
      AccessControl access, AuditTrail audit) {
    this.companies = companies;
    this.sites = sites;
    this.holidays = holidays;
    this.access = access;
    this.audit = audit;
  }

  public record CompanyCommand(String code, String name, String currency, String timezone,
      Set<DayOfWeek> weekend, Integer fiscalYearStartMonth, Boolean active) {
  }

  public record SiteCommand(String code, String name, String kind, String wilaya, String commune,
      String address, Boolean active) {
  }

  public Company createCompany(CompanyCommand cmd) {
    access.require(PERM_ADMIN);
    companies.findByCode(cmd.code()).ifPresent(c -> {
      throw Errors.conflict("DUPLICATE_CODE", cmd.code());
    });
    Company company = new Company(cmd.code(), cmd.name());
    apply(company, cmd);
    companies.save(company);
    audit.record("platform", "Company", company.getId(), "CREATE", null, Map.of("code", cmd.code()));
    return company;
  }

  public Company updateCompany(UUID id, CompanyCommand cmd) {
    access.require(PERM_ADMIN);
    Company company = companies.findById(id).orElseThrow(() -> Errors.notFound("Company", id));
    Map<String, Object> before = snapshot(company);
    apply(company, cmd);
    audit.record("platform", "Company", id, "UPDATE", before, snapshot(company));
    return company;
  }

  private static void apply(Company company, CompanyCommand cmd) {
    company.update(cmd.name(), cmd.currency() == null ? "DZD" : cmd.currency(),
        cmd.timezone() == null ? "Africa/Algiers" : cmd.timezone(),
        cmd.weekend() == null ? Set.of(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY) : cmd.weekend(),
        cmd.fiscalYearStartMonth() == null ? 1 : cmd.fiscalYearStartMonth(),
        cmd.active() == null || cmd.active());
  }

  private static Map<String, Object> snapshot(Company c) {
    return Map.of("name", c.getName(), "currency", c.getCurrency(), "timezone", c.getTimezone(),
        "weekend", c.weekend().toString(), "active", c.isActive());
  }

  /** Company list for the company selector: any authenticated user (names and codes only). */
  @Transactional(readOnly = true)
  public List<Company> listCompanies() {
    return companies.findAll(org.springframework.data.domain.Sort.by("code"));
  }

  public Site createSite(UUID companyId, SiteCommand cmd) {
    access.require(PERM_ADMIN);
    companies.findById(companyId).orElseThrow(() -> Errors.notFound("Company", companyId));
    sites.findByCompanyIdAndCode(companyId, cmd.code()).ifPresent(s -> {
      throw Errors.conflict("DUPLICATE_CODE", cmd.code());
    });
    Site site = new Site(companyId, cmd.code(), cmd.name(), cmd.kind());
    site.update(cmd.name(), cmd.kind() == null ? "PLANT" : cmd.kind(), cmd.wilaya(), cmd.commune(),
        cmd.address(), cmd.active() == null || cmd.active());
    sites.save(site);
    audit.record("platform", "Site", site.getId(), "CREATE", null, Map.of("code", cmd.code()));
    return site;
  }

  @Transactional(readOnly = true)
  public List<Site> listSites(UUID companyId) {
    access.require(PERM_READ);
    return sites.findByCompanyIdOrderByCode(companyId);
  }

  public Holiday addHoliday(UUID companyId, LocalDate date, String label) {
    access.require(PERM_ADMIN);
    if (holidays.existsByCompanyIdAndDate(companyId, date)) {
      throw Errors.conflict("DUPLICATE_HOLIDAY", date);
    }
    Holiday holiday = holidays.save(new Holiday(companyId, date, label));
    audit.record("platform", "Holiday", holiday.getId(), "CREATE", null,
        Map.of("date", date.toString(), "label", label));
    return holiday;
  }

  @Transactional(readOnly = true)
  public List<Holiday> listHolidays(UUID companyId, int year) {
    access.require(PERM_READ);
    return holidays.findByCompanyIdAndDateBetweenOrderByDate(companyId, LocalDate.of(year, 1, 1),
        LocalDate.of(year, 12, 31));
  }

  // ---- OrganizationDirectory (no permission: used internally by other modules) ----

  @Override
  @Transactional(readOnly = true)
  public Optional<CompanyInfo> company(UUID id) {
    return companies.findById(id).map(OrganizationService::info);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<CompanyInfo> companyByCode(String code) {
    return companies.findByCode(code).map(OrganizationService::info);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<SiteInfo> site(UUID id) {
    return sites.findById(id).map(s -> new SiteInfo(s.getId(), s.getCompanyId(), s.getCode(), s.getName(),
        s.getKind()));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isWorkingDay(UUID companyId, LocalDate date) {
    Company company = companies.findById(companyId).orElseThrow(() -> Errors.notFound("Company", companyId));
    return !company.weekend().contains(date.getDayOfWeek())
        && !holidays.existsByCompanyIdAndDate(companyId, date);
  }

  @Override
  @Transactional(readOnly = true)
  public LocalDate addWorkingDays(UUID companyId, LocalDate from, int days) {
    LocalDate date = from;
    int remaining = days;
    while (remaining > 0) {
      date = date.plusDays(1);
      if (isWorkingDay(companyId, date)) {
        remaining--;
      }
    }
    return date;
  }

  private static CompanyInfo info(Company c) {
    return new CompanyInfo(c.getId(), c.getCode(), c.getName(), c.getCurrency(), c.getTimezone(), c.weekend(),
        c.getFiscalYearStartMonth());
  }
}
