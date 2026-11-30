package dz.dnd.erp.purchasing;

import dz.dnd.erp.budget.internal.BudgetService;
import dz.dnd.erp.finance.internal.ledger.FinanceSetupService;
import dz.dnd.erp.masterdata.internal.item.Item;
import dz.dnd.erp.masterdata.internal.item.ItemService;
import dz.dnd.erp.masterdata.internal.partner.Partner;
import dz.dnd.erp.masterdata.internal.partner.PartnerService;
import dz.dnd.erp.platform.api.WorkflowService;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.platform.internal.workflow.WorkflowEngine;
import dz.dnd.erp.platform.internal.workflow.WorkflowEngine.StepCommand;
import dz.dnd.erp.purchasing.internal.InvoiceService;
import dz.dnd.erp.purchasing.internal.OrderService;
import dz.dnd.erp.purchasing.internal.ReceiptService;
import dz.dnd.erp.purchasing.internal.RequisitionService;
import dz.dnd.erp.purchasing.internal.RequisitionService.LineCommand;
import dz.dnd.erp.purchasing.internal.RequisitionService.RequisitionCommand;
import dz.dnd.erp.purchasing.internal.SourcingService;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.TestUsers;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;

/** Shared fixtures: company with finance, approval circuit, approved budget, suppliers and items. */
@SpringBootTest(classes = PurchasingTestApplication.class)
@Import({PostgresTestConfiguration.class, TestUsers.class})
@EntityScan("dz.dnd.erp")
@EnableJpaRepositories("dz.dnd.erp")
public abstract class PurchasingIntegrationTest {

  protected static final int YEAR = LocalDate.now().getYear();

  @Autowired
  protected TestUsers users;
  @Autowired
  protected OrganizationService organization;
  @Autowired
  protected FinanceSetupService setup;
  @Autowired
  protected PartnerService partners;
  @Autowired
  protected ItemService items;
  @Autowired
  protected WorkflowEngine workflow;
  @Autowired
  protected BudgetService budgets;
  @Autowired
  protected RequisitionService requisitions;
  @Autowired
  protected SourcingService sourcing;
  @Autowired
  protected OrderService orders;
  @Autowired
  protected ReceiptService receipts;
  @Autowired
  protected InvoiceService invoices;
  @Autowired
  protected JdbcTemplate jdbc;

  /** Users of one test company. */
  protected record Actors(String requester, String manager, String dfc, String buyer, String storekeeper,
      String accountant, String bap, String quality) {
  }

  protected Actors actors;

  @AfterEach
  void logout() {
    users.clear();
  }

  protected static String unique(String prefix) {
    return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
  }

  /**
   * Company with SCF chart and fiscal year, cost centre PROD, approval circuit N+1 (all), DFC from 500 000,
   * DG from 2 000 000, and an approved budget on 31 / 326 / 30 for PROD.
   */
  protected UUID newCompany(String budget31, String budget326) {
    actors = new Actors(unique("planner"), unique("manager"), unique("dfc"), unique("buyer"), unique("store"),
        unique("acc"), unique("bap"), unique("rq"));
    users.ensure(actors.manager(), "MANAGEMENT_CONTROLLER");
    users.ensure(actors.dfc(), "KEY_USER_FINANCE");
    users.ensure(actors.requester(), "PRODUCTION_PLANNER");
    users.ensure(actors.buyer(), "BUYER");
    users.ensure(actors.storekeeper(), "STOREKEEPER");
    users.ensure(actors.accountant(), "ACCOUNTANT");
    users.ensure(actors.bap(), "KEY_USER_FINANCE");
    users.ensure(actors.quality(), "QUALITY_MANAGER");
    users.as(unique("admin"), "ERP_ADMIN");
    UUID company = organization.createCompany(new OrganizationService.CompanyCommand(unique("CO"), "Société test",
        null, null, null, null, true)).getId();
    workflow.saveDefinition(company, RequisitionService.DOCUMENT_TYPE, "Approbation DA", true, List.of(
        new StepCommand(1, "N+1", "MANAGEMENT_CONTROLLER", null, null, null, null, 24, null),
        new StepCommand(2, "DFC", "KEY_USER_FINANCE", new BigDecimal("500000"), null, null, null, null, null),
        new StepCommand(3, "DG", "EXECUTIVE", new BigDecimal("2000000"), null, null, null, null, null)));
    users.as(unique("chief-acc"), "ACCOUNTANT");
    setup.initialiseCompany(company, YEAR);
    setup.addAnalyticValue(company, "CC", "PROD", "Production", null);
    String preparer = unique("cdg-a");
    users.as(preparer, "MANAGEMENT_CONTROLLER");
    UUID v = budgets.createVersion(company, YEAR, "B0", "Budget", null, null);
    budgets.saveLines(v, List.of(new BudgetService.LineCommand("31", "PROD", null, new BigDecimal(budget31)),
        new BudgetService.LineCommand("326", "PROD", null, new BigDecimal(budget326)),
        new BudgetService.LineCommand("30", "PROD", null, new BigDecimal("1000000"))));
    budgets.submit(v);
    users.as(unique("cdg-b"), "MANAGEMENT_CONTROLLER");
    budgets.approve(v);
    users.clear();
    return company;
  }

  protected UUID supplier(UUID company, String name) {
    users.as(unique("ku-fin"), "KEY_USER_FINANCE");
    String n = String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L));
    String digits = ("000000000000000" + n).substring(n.length());
    Partner p = partners.create(company, unique("F"), new Partner.Attributes(name + " " + n, "SARL",
        Set.of("SUPPLIER"), "16/00-" + digits.substring(8) + "B19", digits, null, null, null, 30, null, null, null),
        null, null).partner();
    users.as(unique("ku-fin2"), "KEY_USER_FINANCE");
    partners.validatePartner(p.getId());
    users.clear();
    return p.getId();
  }

  /** Packaging (pieces, no weight), validated by the inventory data owner. */
  protected UUID packaging(UUID company) {
    return item(company, new Item.Attributes("Film sous vide 30x40", null, null, "PACKAGING", "PCE", "PCE", "KG",
        false, new BigDecimal("0.010"), null, "DRY", null, null, null, null, false, "FIFO", "TVA19", "EMBALLAGE"));
  }

  /** Bovine carcass: catch weight (nominal 280 kg ± 25 %), lot managed, quality-controlled at receipt. */
  protected UUID carcass(UUID company) {
    return item(company, new Item.Attributes("Carcasse bovine", null, null, "CARCASS", "PCE", "PCE", "KG", true,
        new BigDecimal("280"), new BigDecimal("25"), "FRESH", BigDecimal.ZERO, new BigDecimal("4"), 10, "DLC", true,
        "FEFO", "TVA9", "MATIERE"));
  }

  private UUID item(UUID company, Item.Attributes a) {
    users.as(unique("buyer-md"), "BUYER");
    Item item = items.create(company, unique("IT"), a, List.of(), List.of());
    items.submit(item.getId());
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    items.validateItem(item.getId());
    users.clear();
    return item.getId();
  }

  protected RequisitionCommand requisition(UUID itemId, String qty, String qtySecondary, String price) {
    return new RequisitionCommand("PROD", LocalDate.now().plusDays(10), "Approvisionnement test",
        "Besoin de la ligne de conditionnement pour le mois prochain", List.of(new LineCommand(itemId, "Ligne 1",
            "Conforme à la fiche technique FT-01", new BigDecimal(qty), qtySecondary == null ? null
                : new BigDecimal(qtySecondary), new BigDecimal(price))));
  }

  /** Creates, submits and approves (manager, then DFC when required) a requisition. */
  protected UUID approvedRequisition(UUID company, RequisitionCommand c) {
    users.as(actors.requester());
    UUID id = requisitions.create(company, c);
    requisitions.submit(id);
    approvePending(id, actors.manager());
    approvePending(id, actors.dfc());
    return id;
  }

  protected void approvePending(UUID requisitionId, String approver) {
    users.as(approver);
    workflow.find(RequisitionService.DOCUMENT_TYPE, requisitionId.toString()).flatMap(i -> i.tasks().stream()
        .filter(t -> "PENDING".equals(t.status())).findFirst()).map(WorkflowService.TaskView::taskId)
        .ifPresent(task -> workflow.approve(task, "Visa"));
  }

  /** Requisition approved and ordered without consultation (below the threshold); returns the order id. */
  protected UUID order(UUID company, UUID itemId, UUID supplier, String qty, String qtySecondary, String price) {
    return order(company, supplier, requisition(itemId, qty, qtySecondary, price));
  }

  protected UUID order(UUID company, UUID supplier, RequisitionCommand c) {
    UUID da = approvedRequisition(company, c);
    users.as(actors.buyer());
    return orders.create(company, new dz.dnd.erp.purchasing.internal.OrderService.OrderCommand(da, supplier, null,
        null, null, null));
  }

  protected String status(String table, UUID id) {
    return jdbc.queryForObject("SELECT status FROM purchasing." + table + " WHERE id = ?", String.class, id);
  }

  @SuppressWarnings("unchecked")
  protected List<Map<String, Object>> lines(Map<String, Object> document) {
    return (List<Map<String, Object>>) document.get("lines");
  }

  protected UUID firstPoLine(UUID poId) {
    return jdbc.queryForObject("SELECT id FROM purchasing.po_line WHERE po_id = ? ORDER BY line_no LIMIT 1", UUID.class,
        poId);
  }
}
