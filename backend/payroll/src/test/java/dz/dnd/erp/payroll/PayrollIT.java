package dz.dnd.erp.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.hr.HrIntegrationTest;
import dz.dnd.erp.payroll.internal.PayrollService;
import dz.dnd.erp.payroll.internal.PayrollService.Element;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class PayrollIT extends HrIntegrationTest {

  @Autowired
  PayrollService payroll;
  @Autowired
  Ledger ledger;

  private String role(String... patterns) {
    String code = "TEST_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
    UUID role = UUID.randomUUID();
    jdbc.update("INSERT INTO platform.app_role (id, code, label_fr, system_role, created_at, created_by, updated_at, "
        + "updated_by) VALUES (?, ?, ?, FALSE, now(), 'test', now(), 'test')", role, code, code);
    for (String p : patterns) {
      jdbc.update("INSERT INTO platform.role_permission (role_id, pattern) VALUES (?, ?)", role, p);
    }
    return code;
  }

  private BigDecimal books(String account) {
    return ledger.balance(hr.company(), account, LocalDate.of(YEAR, 1, 1), LocalDate.of(YEAR, 12, 31));
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> slip(Map<String, Object> run, UUID employee) {
    return ((List<Map<String, Object>>) run.get("payslips")).stream().filter(s -> employee.equals(s.get(
        "employee_id"))).findFirst().orElseThrow();
  }

  @Test
  @Requirement({"RH-136", "FIN-009"})
  @Requirement(value = {"EXT-0352"}, partial = true)
  void payrollIsComputedFromTheFilesCheckedValidatedByAnotherUserPostedAndPaidByTreasury() {
    newHrSite(5);
    String emp = unique("salarie");
    users.ensure(emp, "EMPLOYEE");
    UUID e1 = activeEmployee(emp, new BigDecimal("60000"), LocalDate.of(YEAR - 1, 1, 1));
    UUID e2 = activeEmployee(null, new BigDecimal("35000"), LocalDate.of(YEAR - 1, 1, 1));
    LocalDate jan = LocalDate.of(YEAR, 1, 1);
    String officer = unique("gest-paie");
    users.as(officer, "PAYROLL_OFFICER");
    payroll.addElement(hr.company(), jan, new Element(e1, "OVERTIME", BigDecimal.TEN, null, "Inventaire"));
    payroll.addElement(hr.company(), jan, new Element(e1, "BONUS", null, new BigDecimal("5000"), "Rendement"));
    // PCI 2: overtime capped
    assertThatThrownBy(() -> payroll.addElement(hr.company(), jan, new Element(e1, "OVERTIME", new BigDecimal("30"),
        null, null))).hasMessage("PAY_OVERTIME_CAP");
    // the calculator cannot validate (no right; SoD when holding both duties)
    String both = unique("both");
    users.as(both, role("payroll:run:*"));
    payroll.compute(hr.company(), jan);
    UUID janRun = jdbc.queryForObject("SELECT id FROM payroll.payroll_run WHERE company_id = ? AND period = ?",
        UUID.class, hr.company(), jan);
    assertThatThrownBy(() -> payroll.validate(janRun, null)).hasMessage("SOD_PAY_VALIDATION");
    users.as(officer, "PAYROLL_OFFICER");
    Map<String, Object> run = payroll.compute(hr.company(), jan);
    assertThatThrownBy(() -> payroll.validate(janRun, null)).hasMessage("ACCESS_DENIED");
    Map<String, Object> s1 = slip(run, e1);
    assertThat((BigDecimal) s1.get("gross")).isEqualByComparingTo("70192.41");
    assertThat((BigDecimal) s1.get("cnas_employee")).isEqualByComparingTo("6317.32");
    assertThat((BigDecimal) s1.get("irg")).isEqualByComparingTo("9544");
    assertThat((BigDecimal) s1.get("net")).isEqualByComparingTo("54331.09");
    Map<String, Object> s2 = slip(run, e2);
    assertThat((BigDecimal) s2.get("irg")).isEqualByComparingTo("1635");
    assertThat((BigDecimal) s2.get("net")).isEqualByComparingTo("30215");
    users.as(hr.drh(), "HR_MANAGER");
    assertThat(payroll.validate(janRun, null).get("status")).isEqualTo("VALIDATED");
    assertThat(books("421")).isEqualByComparingTo("-84546.09");
    assertThat(books("631")).isEqualByComparingTo("105192.41");
    // PCI 2: the transfer by treasury, never by the payroll officer
    users.as(officer, "PAYROLL_OFFICER");
    assertThatThrownBy(() -> payroll.pay(janRun)).hasMessage("ACCESS_DENIED");
    assertThat(payroll.transferFile(janRun)).contains("00799999000123456789");
    assertThat(payroll.cnasDeclaration(janRun)).contains("6317.32");
    users.as(unique("tresorier"), "TREASURER");
    assertThat(payroll.pay(janRun).get("status")).isEqualTo("PAID");
    assertThat(books("421")).isEqualByComparingTo("0");
    // self-service payslips
    users.as(emp);
    assertThat(payroll.myPayslips(hr.company())).hasSize(1);
    assertThat(payroll.payslip((UUID) s1.get("id"))).doesNotContainKey("bank_rib");

    // February: unpaid absence deducted; mass variation above 10 % needs a justification; payer distinct
    LocalDate feb = LocalDate.of(YEAR, 2, 1);
    users.as(hr.hrAdmin(), "KEY_USER_HR");
    LocalDate sunday = feb.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
    time.recordAbsence(e2, "UNJUSTIFIED", sunday, sunday.plusDays(1), "Absence");
    String both2 = unique("both2");
    users.as(both2, role("payroll:run:create", "payroll:run:read", "payroll:element:create", "payroll:payment:*"));
    payroll.addElement(hr.company(), feb, new Element(e1, "BONUS", null, new BigDecimal("40000"), "Prime annuelle"));
    Map<String, Object> febRun = payroll.compute(hr.company(), feb);
    assertThat((BigDecimal) slip(febRun, e2).get("unpaid_days")).isEqualByComparingTo("2");
    assertThat((BigDecimal) slip(febRun, e2).get("gross")).isEqualByComparingTo("31818.18");
    UUID febId = (UUID) febRun.get("id");
    users.as(hr.drh(), "HR_MANAGER");
    assertThatThrownBy(() -> payroll.validate(febId, null)).hasMessage("PAY_MASS_VARIATION");
    payroll.validate(febId, "Prime annuelle versée en février conformément à l’accord");
    users.as(both2);
    assertThatThrownBy(() -> payroll.pay(febId)).hasMessage("SOD_PAY_PAYMENT");
    // a validated payroll is closed
    assertThatThrownBy(() -> payroll.addElement(hr.company(), feb, new Element(e1, "BONUS", null, BigDecimal.ONE,
        null))).hasMessage("PAY_PERIOD_CLOSED");
  }
}
