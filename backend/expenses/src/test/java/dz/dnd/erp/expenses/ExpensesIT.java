package dz.dnd.erp.expenses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.expenses.internal.ExpenseService;
import dz.dnd.erp.expenses.internal.ExpenseService.Line;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.hr.HrIntegrationTest;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ExpensesIT extends HrIntegrationTest {

  @Autowired
  ExpenseService expenses;
  @Autowired
  Ledger ledger;

  private static final byte[] PDF = "%PDF-1.4".getBytes(StandardCharsets.UTF_8);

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
  private static UUID line(Map<String, Object> report, String category) {
    return (UUID) ((List<Map<String, Object>>) report.get("lines")).stream().filter(l -> category.equals(l.get(
        "category"))).findFirst().orElseThrow().get("id");
  }

  @Test
  @Requirement({"FIN-008"})
  @Requirement(value = {"RH-134"}, partial = true)
  void expenseReportNeedsReceiptsAndJustificationsIsApprovedByTheManagerCheckedPostedAndReimbursed() {
    newHrSite(5);
    String emp = unique("salarie");
    users.ensure(emp, "EMPLOYEE");
    activeEmployee(emp, new BigDecimal("60000"), LocalDate.of(YEAR - 1, 1, 1));
    users.as(emp);
    UUID report = expenses.create(hr.company(), "Mission Oran — salon agroalimentaire");
    expenses.addLine(report, new Line(LocalDate.now(), "HOTEL", "Hôtel 1 nuit", null, new BigDecimal("9500"),
        new BigDecimal("1516.81"), null));
    expenses.addLine(report, new Line(LocalDate.now(), "MEAL", "Dîner client", null, new BigDecimal("3000"), null,
        null));
    Map<String, Object> r = expenses.addLine(report, new Line(LocalDate.now(), "MILEAGE", "Boumerdès – Oran",
        new BigDecimal("450"), null, null, null));
    assertThat((BigDecimal) r.get("total")).isEqualByComparingTo("21500");
    // receipts above the threshold, justification of over-limit lines
    assertThatThrownBy(() -> expenses.submit(report)).hasMessage("EXP_RECEIPT_REQUIRED");
    expenses.attachReceipt(report, line(r, "HOTEL"), "hotel.pdf", "application/pdf", PDF);
    expenses.attachReceipt(report, line(r, "MEAL"), "repas.pdf", "application/pdf", PDF);
    assertThatThrownBy(() -> expenses.submit(report)).hasMessage("EXP_POLICY_EXCEEDED");
    r = expenses.removeLine(report, line(r, "MEAL"));
    r = expenses.addLine(report, new Line(LocalDate.now(), "MEAL", "Dîner client", null, new BigDecimal("3000"), null,
        "Dîner avec le directeur achats du client grossiste"));
    expenses.attachReceipt(report, line(r, "MEAL"), "repas.pdf", "application/pdf", PDF);
    assertThat(expenses.submit(report).get("status")).isEqualTo("SUBMITTED");
    // approval by the manager, never by the requester
    assertThatThrownBy(() -> expenses.approve(report, true, null)).hasMessage("ACCESS_DENIED");
    users.as(hr.manager(), "PRODUCTION_LEAD");
    assertThat(expenses.approve(report, true, "Mission validée").get("status")).isEqualTo("APPROVED");
    // accounting control and posting (expense, deductible VAT, employee account)
    users.as(unique("comptable"), "ACCOUNTANT");
    expenses.check(report);
    assertThat(books("625")).isEqualByComparingTo("19983.19");
    assertThat(books("467")).isEqualByComparingTo("-21500");
    assertThatThrownBy(() -> expenses.pay(report)).hasMessage("ACCESS_DENIED");
    users.as(unique("tresorier"), "TREASURER");
    assertThat(expenses.pay(report).get("status")).isEqualTo("PAID");
    assertThat(books("467")).isEqualByComparingTo("0");

    // segregation: the author never approves; the controller never reimburses
    String both = unique("both");
    users.ensure(both, role("expenses:report:*", "platform:dms:create"));
    activeEmployee(both, new BigDecimal("50000"), LocalDate.of(YEAR - 1, 1, 1));
    users.as(both);
    UUID own = expenses.create(hr.company(), "Déplacement");
    expenses.addLine(own, new Line(LocalDate.now(), "MILEAGE", "Aller-retour", new BigDecimal("10"), null, null,
        null));
    expenses.submit(own);
    assertThatThrownBy(() -> expenses.approve(own, true, null)).hasMessage("SOD_EXP_APPROVAL");
    users.as(hr.manager(), "PRODUCTION_LEAD");
    expenses.approve(own, true, null);
    String cp = unique("cp");
    users.as(cp, role("expenses:control:validate", "expenses:payment:create", "expenses:report:read"));
    expenses.check(own);
    assertThatThrownBy(() -> expenses.pay(own)).hasMessage("SOD_EXP_PAYMENT");
  }
}
