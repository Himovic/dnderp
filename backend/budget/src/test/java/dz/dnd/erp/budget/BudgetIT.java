package dz.dnd.erp.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.budget.BudgetControl.CommitmentRequest;
import dz.dnd.erp.budget.internal.BudgetService;
import dz.dnd.erp.budget.internal.BudgetService.LineCommand;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.finance.internal.ledger.FinanceSetupService;
import dz.dnd.erp.platform.internal.config.ConfigurationService;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import dz.dnd.erp.testsupport.TestUsers;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootTest(classes = BudgetTestApplication.class)
@Import({PostgresTestConfiguration.class, TestUsers.class})
@EntityScan("dz.dnd.erp")
@EnableJpaRepositories("dz.dnd.erp")
class BudgetIT {

  static final LocalDate D = LocalDate.of(2026, 5, 20);

  @Autowired
  TestUsers users;
  @Autowired
  OrganizationService organization;
  @Autowired
  FinanceSetupService setup;
  @Autowired
  Ledger ledger;
  @Autowired
  BudgetService budgets;
  @Autowired
  BudgetControl control;
  @Autowired
  ConfigurationService configuration;

  @AfterEach
  void logout() {
    users.clear();
  }

  static String unique(String prefix) {
    return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
  }

  UUID newCompany() {
    users.as(unique("admin"), "ERP_ADMIN");
    UUID company = organization.createCompany(new OrganizationService.CompanyCommand(unique("CO"), "Société test",
        null, null, null, null, true)).getId();
    users.as(unique("chief-acc"), "ACCOUNTANT");
    setup.initialiseCompany(company, 2026);
    setup.addAnalyticValue(company, "CC", "PROD", "Production", null);
    setup.addAnalyticValue(company, "CC", "MAINT", "Maintenance", null);
    users.clear();
    return company;
  }

  /** Approved reference: 602 (packaging) PROD 120 000, 615 (maintenance) 60 000 all cost centres. */
  UUID approvedBudget(UUID company) {
    String preparer = unique("cdg-a");
    users.as(preparer, "MANAGEMENT_CONTROLLER");
    UUID v = budgets.createVersion(company, 2026, "B0", "Budget initial 2026", null, null);
    budgets.saveLines(v, List.of(new LineCommand("602", "PROD", null, new BigDecimal("120000")),
        new LineCommand("615", null, null, new BigDecimal("60000"))));
    budgets.submit(v);
    assertThatThrownBy(() -> budgets.approve(v)).hasMessage("SOD_BUDGET_VALIDATION");
    users.as(unique("cdg-b"), "MANAGEMENT_CONTROLLER");
    budgets.approve(v);
    return v;
  }

  CommitmentRequest po(UUID company, String account, String cc, String amount) {
    return new CommitmentRequest(company, "purchasing", "PurchaseOrder", unique("PO"), account, cc, D,
        new BigDecimal(amount));
  }

  void consume(UUID company, String expense, String cc, String amount) {
    ledger.post(new Ledger.PostingRequest(company, "STOCK_CONSUMPTION", D, "BS-1", "Consommation", null, null,
        Map.of("value", new BigDecimal(amount)), Map.of("expenseAccount", expense, "stockAccount", "326"),
        Map.of("CC", cc), "inventory", "Issue", unique("BS")));
  }

  @Test
  @Requirement({"FIN-010", "EXT-0031", "EXT-0032", "EXT-0033"})
  void commitmentsAreControlledAgainstTheReferenceBudget() {
    UUID company = newCompany();
    approvedBudget(company);
    users.as(unique("acc"), "ACCOUNTANT");
    consume(company, "602", "PROD", "30000");

    BudgetControl.Availability a = control.availability(company, "6021", "PROD", D);
    assertThat(a.budgetLine()).isEqualTo("602");
    assertThat(a.budget()).isEqualByComparingTo("120000");
    assertThat(a.actual()).isEqualByComparingTo("30000");
    assertThat(a.available()).isEqualByComparingTo("90000");

    users.as(unique("acheteur"), "BUYER");
    CommitmentRequest first = po(company, "602", "PROD", "60000");
    assertThat(control.commit(first).warning()).isFalse();
    assertThat(control.commit(first).commitmentId()).as("idempotent on the source document").isNotNull();
    assertThatThrownBy(() -> control.commit(po(company, "602", "PROD", "50000"))).hasMessage("BUDGET_EXCEEDED");
    assertThat(control.availability(company, "602", "PROD", D).committed()).isEqualByComparingTo("60000");

    // Invoice received: the commitment is partly consumed, the actual comes from the ledger.
    control.consume(first.sourceType(), first.sourceId(), new BigDecimal("20000"));
    users.as(unique("acc"), "ACCOUNTANT");
    consume(company, "602", "PROD", "20000");
    assertThat(control.availability(company, "602", "PROD", D).available()).isEqualByComparingTo("30000");

    // Overrun authorisation: requested by the controller, granted by management (not by the requester).
    String requester = unique("cdg");
    users.as(requester, "MANAGEMENT_CONTROLLER");
    UUID overrun = budgets.requestOverride(company, 2026, "602", "PROD", new BigDecimal("50000"),
        "Hausse du prix du film barrière, contrat fournisseur renégocié");
    assertThatThrownBy(() -> budgets.decideOverride(overrun, true, "ok")).hasMessage("SOD_BUDGET_OVERRIDE");
    users.as(unique("dg"), "EXECUTIVE");
    budgets.decideOverride(overrun, true, "Validé en comité de direction");
    users.as(unique("acheteur"), "BUYER");
    assertThat(control.commit(po(company, "602", "PROD", "50000")).warning()).isFalse();

    // An account without budget line is refused (parameter budget.control.require-line).
    assertThatThrownBy(() -> control.commit(po(company, "606", "PROD", "10"))).hasMessage("BUDGET_EXCEEDED");
    // A general line (all cost centres) covers any cost centre.
    assertThat(control.commit(po(company, "615", "MAINT", "59000")).warning()).isFalse();

    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    List<Map<String, Object>> report = budgets.budgetVsActual(company, 2026, 12);
    assertThat(report).anySatisfy(r -> {
      assertThat(r.get("account_prefix")).isEqualTo("602");
      assertThat((BigDecimal) r.get("actual")).isEqualByComparingTo("50000");
      assertThat((BigDecimal) r.get("variance")).isEqualByComparingTo("70000");
    });
  }

  @Test
  @Requirement(value = {"EXT-0031", "EXT-0032"}, partial = true)
  void revisionReplacesTheReferenceAndWarnModeLetsCommitmentsThrough() {
    UUID company = newCompany();
    UUID v0 = approvedBudget(company);
    String preparer = unique("cdg");
    users.as(preparer, "MANAGEMENT_CONTROLLER");
    UUID v1 = budgets.createVersion(company, 2026, "R1", "Révision juin (+10 %)", v0, new BigDecimal("10"));
    budgets.submit(v1);
    assertThatThrownBy(() -> budgets.saveLines(v1, List.of())).hasMessage("BUDGET_VERSION_NOT_DRAFT");
    users.as(unique("cdg-2"), "MANAGEMENT_CONTROLLER");
    budgets.approve(v1);
    assertThat(budgets.versions(company, 2026)).extracting(v -> v.get("code") + ":" + v.get("status"))
        .containsExactly("B0:ARCHIVED", "R1:APPROVED");
    assertThat(control.availability(company, "602", "PROD", D).budget()).isEqualByComparingTo("132000");

    users.as(unique("admin"), "ERP_ADMIN");
    configuration.overrideForCompany("BUDGET_EXCEEDED", company, "WARN", null, "Phase de démarrage");
    users.as(unique("acheteur"), "BUYER");
    assertThat(control.commit(po(company, "602", "PROD", "200000")).warning()).isTrue();
  }
}
