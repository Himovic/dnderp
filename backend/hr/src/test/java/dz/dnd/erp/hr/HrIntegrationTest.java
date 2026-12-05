package dz.dnd.erp.hr;

import dz.dnd.erp.hr.internal.OrganisationService;
import dz.dnd.erp.hr.internal.TalentService;
import dz.dnd.erp.hr.internal.TimeService;
import dz.dnd.erp.purchasing.PurchasingIntegrationTest;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;

/** HR fixtures: a company with a production unit (and its manager), a grade, a position, active employees. */
public abstract class HrIntegrationTest extends PurchasingIntegrationTest {

  @Autowired
  protected OrganisationService org;
  @Autowired
  protected TimeService time;
  @Autowired
  protected TalentService talent;

  protected record HrSite(UUID company, UUID unit, String manager, UUID grade, UUID position, String hrAdmin,
      String drh) {
  }

  protected HrSite hr;

  protected HrSite newHrSite(int headcount) {
    UUID company = newCompany("5000000", "1000000");
    String manager = unique("chef");
    users.ensure(manager, "PRODUCTION_LEAD");
    String admin = unique("ku-rh");
    users.as(admin, "KEY_USER_HR");
    UUID unit = org.addOrgUnit(company, unique("PROD"), "Production", null, manager, "PROD");
    UUID grade = org.addGrade(company, unique("G5"), "Agent de maîtrise", new BigDecimal("30000"),
        new BigDecimal("90000"));
    UUID position = org.addPosition(company, unique("OPE"), "Opérateur de découpe", unit, grade, headcount);
    String drh = unique("drh");
    users.ensure(drh, "HR_MANAGER");
    hr = new HrSite(company, unit, manager, grade, position, admin, drh);
    return hr;
  }

  protected void parameter(UUID company, String key, String value) {
    jdbc.update("INSERT INTO platform.parameter (id, param_key, company_id, value_type, param_value, valid_from, "
        + "created_at, created_by, updated_at, updated_by) VALUES (gen_random_uuid(), ?, ?, 'STRING', ?, DATE "
        + "'2000-01-01', now(), 't', now(), 't')", key, company, value);
  }

  /** Active employee (complete file validated by the HR manager), hired on the given date. */
  protected UUID activeEmployee(String username, BigDecimal salary, LocalDate hired) {
    users.as(hr.hrAdmin(), "KEY_USER_HR");
    UUID e = org.createEmployee(hr.company(), new OrganisationService.EmployeeCommand(unique("M"), "Karim",
        unique("Benali"), LocalDate.of(1990, 5, 4), null, null, hr.position(), salary, "CDI", hired, null, username,
        null));
    for (String doc : new String[] {"DIPLOMA", "MEDICAL_FITNESS", "CNAS_AFFILIATION"}) {
      org.attach(e, doc, doc, doc.toLowerCase(java.util.Locale.ROOT) + ".pdf", "application/pdf",
          "%PDF-1.4".getBytes(StandardCharsets.UTF_8));
    }
    org.completeFile(e, null, null, unique("CNAS"), "00799999000123456789", null);
    users.as(hr.drh(), "HR_MANAGER");
    org.validateIntegration(e);
    users.clear();
    return e;
  }
}
