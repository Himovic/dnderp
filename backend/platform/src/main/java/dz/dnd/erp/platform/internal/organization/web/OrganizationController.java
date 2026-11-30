package dz.dnd.erp.platform.internal.organization.web;

import dz.dnd.erp.platform.internal.organization.Company;
import dz.dnd.erp.platform.internal.organization.Holiday;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.platform.internal.organization.OrganizationService.CompanyCommand;
import dz.dnd.erp.platform.internal.organization.OrganizationService.SiteCommand;
import dz.dnd.erp.platform.internal.organization.Site;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "Platform - Organisation")
class OrganizationController {

  record CompanyDto(UUID id, String code, String name, String currency, String timezone, Set<DayOfWeek> weekend,
      int fiscalYearStartMonth, boolean active) {
    static CompanyDto of(Company c) {
      return new CompanyDto(c.getId(), c.getCode(), c.getName(), c.getCurrency(), c.getTimezone(), c.weekend(),
          c.getFiscalYearStartMonth(), c.isActive());
    }
  }

  record SiteDto(UUID id, UUID companyId, String code, String name, String kind, String wilaya, String commune,
      boolean active) {
    static SiteDto of(Site s) {
      return new SiteDto(s.getId(), s.getCompanyId(), s.getCode(), s.getName(), s.getKind(), s.getWilaya(),
          s.getCommune(), s.isActive());
    }
  }

  record HolidayDto(UUID id, LocalDate date, String label) {
    static HolidayDto of(Holiday h) {
      return new HolidayDto(h.getId(), h.getDate(), h.getLabel());
    }
  }

  record HolidayCommand(LocalDate date, String label) {
  }

  private final OrganizationService service;

  OrganizationController(OrganizationService service) {
    this.service = service;
  }

  @GetMapping("/companies")
  List<CompanyDto> companies() {
    return service.listCompanies().stream().map(CompanyDto::of).toList();
  }

  @PostMapping("/companies")
  @ResponseStatus(HttpStatus.CREATED)
  CompanyDto createCompany(@RequestBody CompanyCommand cmd) {
    return CompanyDto.of(service.createCompany(cmd));
  }

  @PutMapping("/companies/{id}")
  CompanyDto updateCompany(@PathVariable UUID id, @RequestBody CompanyCommand cmd) {
    return CompanyDto.of(service.updateCompany(id, cmd));
  }

  @GetMapping("/companies/{id}/sites")
  List<SiteDto> sites(@PathVariable UUID id) {
    return service.listSites(id).stream().map(SiteDto::of).toList();
  }

  @PostMapping("/companies/{id}/sites")
  @ResponseStatus(HttpStatus.CREATED)
  SiteDto createSite(@PathVariable UUID id, @RequestBody SiteCommand cmd) {
    return SiteDto.of(service.createSite(id, cmd));
  }

  @GetMapping("/companies/{id}/holidays")
  List<HolidayDto> holidays(@PathVariable UUID id, @RequestParam int year) {
    return service.listHolidays(id, year).stream().map(HolidayDto::of).toList();
  }

  @PostMapping("/companies/{id}/holidays")
  @ResponseStatus(HttpStatus.CREATED)
  HolidayDto addHoliday(@PathVariable UUID id, @RequestBody HolidayCommand cmd) {
    return HolidayDto.of(service.addHoliday(id, cmd.date(), cmd.label()));
  }
}
