package dz.dnd.erp.platform.internal.organization;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.platform.api.OrganizationDirectory;
import dz.dnd.erp.testsupport.Requirement;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class OrganizationIT extends PlatformIntegrationTest {

  @Autowired
  OrganizationService organization;
  @Autowired
  OrganizationDirectory directory;

  @Test
  @Requirement(value = {"STK-050", "RH-125"}, partial = true)
  void algerianCalendarSkipsFridaySaturdayAndHolidays() {
    users.as(unique("admin"), "ERP_ADMIN");
    Company company = organization.createCompany(new OrganizationService.CompanyCommand(unique("INALCA"),
        "INALCA Algérie (démo)", "DZD", "Africa/Algiers", null, 1, true));
    organization.createSite(company.getId(), new OrganizationService.SiteCommand("CORSO", "Corso", "PLANT",
        "Boumerdès", "Corso", null, true));
    organization.createSite(company.getId(), new OrganizationService.SiteCommand("BDO", "Boudouaou", "SHOP",
        "Boumerdès", "Boudouaou", null, true));
    organization.addHoliday(company.getId(), LocalDate.of(2026, 11, 1), "Fête de la Révolution");
    assertThat(organization.listSites(company.getId())).hasSize(2);
    assertThat(directory.isWorkingDay(company.getId(), LocalDate.of(2026, 11, 27))).as("Friday").isFalse();
    assertThat(directory.isWorkingDay(company.getId(), LocalDate.of(2026, 11, 29))).as("Sunday").isTrue();
    // Thu 29/10 + 2 working days: Fri/Sat skipped, Sun 1/11 is a holiday -> Mon 2/11, Tue 3/11
    assertThat(directory.addWorkingDays(company.getId(), LocalDate.of(2026, 10, 29), 2))
        .isEqualTo(LocalDate.of(2026, 11, 3));
  }
}
