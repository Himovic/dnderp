package dz.dnd.erp.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.sales.internal.InvoiceService;
import dz.dnd.erp.sales.internal.SalesAnalysisService;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class SalesAnalysisIT extends SalesIntegrationTest {

  @Autowired
  SalesAnalysisService analysis;

  @SuppressWarnings("unchecked")
  private static List<AuditTrail.Change> changes(Map<String, Object> m, String key) {
    return (List<AuditTrail.Change>) m.get(key);
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Map<String, Object> m, String key) {
    return (List<Map<String, Object>>) m.get(key);
  }

  /** Invoices 2 units to a new customer and validates a credit note of 1 unit; returns {customer, invoice}. */
  private UUID[] invoicedWithCreditNote() {
    UUID customer = customer("5000000");
    UUID order = order(customer, "2", null);
    salesOrders.submit(order);
    shipOrder(order);
    signDeliveries(order);
    users.as(actors.accountant());
    UUID invoice = salesInvoices.invoiceOrder(order);
    UUID line = (UUID) list(salesInvoices.get(invoice), "lines").get(0).get("id");
    UUID cn = salesInvoices.createCreditNote(invoice, "Colis refusé à la livraison (rupture du vide)",
        List.of(new InvoiceService.CreditLine(line, BigDecimal.ONE)));
    users.as(unique("daf"), "KEY_USER_FINANCE");
    salesInvoices.validateCreditNote(cn);
    users.clear();
    return new UUID[] {customer, invoice};
  }

  @Test
  @Requirement({"EXT-0133", "EXT-0134", "EXT-0135"})
  void salesAnalysisIsParameterisedReconciledWithTheLedgerAndKeptInHistory() {
    newSalesSite();
    UUID[] flow = invoicedWithCreditNote();
    BigDecimal invoiceNet = jdbc.queryForObject("SELECT net FROM sales.invoice WHERE id = ?", BigDecimal.class,
        flow[1]);
    BigDecimal creditNet = jdbc.queryForObject("SELECT net FROM sales.credit_note WHERE invoice_id = ?",
        BigDecimal.class, flow[1]);
    LocalDate today = LocalDate.now();

    // EXT-0133 creation and parameters: a saved analysis (dimension, N-1 comparison, low-margin threshold)
    String author = unique("ku-sales");
    users.as(author, "KEY_USER_SALES");
    assertThatThrownBy(() -> analysis.saveView(site.company(), new SalesAnalysisService.ViewCommand("X", "Bad",
        "COLOUR", true, null))).hasMessage("SAL_ANALYSIS_INVALID");
    Map<String, Object> view = analysis.saveView(site.company(), new SalesAnalysisService.ViewCommand("MARGE-CLI",
        "Marge par client", "CUSTOMER", true, new BigDecimal("99")));
    assertThat(analysis.views(site.company())).extracting(v -> v.get("code")).contains("MARGE-CLI");
    // a sales rep only reads analyses
    users.as(rep, "SALES_REP");
    assertThatThrownBy(() -> analysis.saveView(site.company(), new SalesAnalysisService.ViewCommand("R", "Rep",
        "ITEM", true, null))).hasMessage("ACCESS_DENIED");

    // EXT-0134 controls: revenue net of the credit note, cost of goods and margin, reconciled with class 70
    users.as(author, "KEY_USER_SALES");
    Map<String, Object> run = analysis.run(site.company(), (UUID) view.get("id"), null, today, today);
    List<Map<String, Object>> rows = list(run, "rows");
    assertThat(rows).singleElement().satisfies(r -> {
      assertThat(r.get("key")).isEqualTo(flow[0].toString());
      assertThat((String) r.get("label")).startsWith("Grossiste");
      assertThat((BigDecimal) r.get("revenue")).isEqualByComparingTo(invoiceNet.subtract(creditNet));
      assertThat((BigDecimal) r.get("creditNotes")).isEqualByComparingTo(creditNet);
      assertThat((BigDecimal) r.get("cost")).isPositive();
      assertThat((BigDecimal) r.get("margin")).isEqualByComparingTo(
          ((BigDecimal) r.get("revenue")).subtract((BigDecimal) r.get("cost")));
      assertThat((BigDecimal) r.get("qtyPrimary")).isEqualByComparingTo("2");
      assertThat((BigDecimal) r.get("qtySecondary")).isEqualByComparingTo("10");
      assertThat(r.get("lowMargin")).as("margin below the 99 % threshold of the view").isEqualTo(true);
      assertThat((BigDecimal) r.get("previousRevenue")).isEqualByComparingTo("0");
    });
    assertThat(run.get("reconciled")).isEqualTo(true);
    assertThat((BigDecimal) run.get("postedRevenue")).isEqualByComparingTo(invoiceNet.subtract(creditNet));
    assertThat((BigDecimal) run.get("difference")).isEqualByComparingTo("0");
    // other dimensions on the same data
    users.as(rep, "SALES_REP");
    Map<String, Object> byChannel = analysis.run(site.company(), null, "CHANNEL", today, today);
    // the credit note (no goods returned) lowers the revenue but not the cost: margin below the 8 % parameter
    assertThat(list(byChannel, "rows")).singleElement().satisfies(r -> {
      assertThat((BigDecimal) r.get("marginPct")).isLessThan(new BigDecimal("8"));
      assertThat(r.get("lowMargin")).isEqualTo(true);
    });
    assertThat(list(analysis.run(site.company(), null, "SALESPERSON", today, today), "rows"))
        .singleElement().satisfies(r -> assertThat(r.get("key")).isEqualTo(rep));
    PageResponse<Map<String, Object>> lines = analysis.drill(site.company(), "ITEM", cut.toString(), today, today, 0,
        20);
    assertThat(lines.totalElements()).isEqualTo(1);

    // freezing: the author cannot freeze their own run, even with both duties
    users.as(author, bothDutiesRole("sales:analysis:*"));
    UUID runId = (UUID) run.get("id");
    assertThatThrownBy(() -> analysis.freeze(runId)).hasMessage("SOD_SAL_ANALYSIS_FREEZE");
    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    assertThat(analysis.freeze(runId).get("status")).isEqualTo("FROZEN");
    assertThatThrownBy(() -> analysis.freeze(runId)).hasMessage("SAL_ANALYSIS_FROZEN");

    // violation: a revenue that differs from the ledger (line changed outside any posting) is reported and blocks
    jdbc.update("UPDATE sales.invoice_line SET net = net + 1000 WHERE invoice_id = ?", flow[1]);
    users.as(author, "KEY_USER_SALES");
    Map<String, Object> broken = analysis.run(site.company(), null, "ITEM", today, today);
    assertThat(broken.get("reconciled")).isEqualTo(false);
    assertThat((BigDecimal) broken.get("difference")).isEqualByComparingTo("1000");
    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    assertThatThrownBy(() -> analysis.freeze((UUID) broken.get("id"))).hasMessage("SAL_ANALYSIS_RECONCILED");
    jdbc.update("UPDATE sales.invoice_line SET net = net - 1000 WHERE invoice_id = ?", flow[1]);

    // EXT-0135 history: every run is kept with its rows, fingerprint, author and freeze trail
    PageResponse<Map<String, Object>> history = analysis.runs(site.company(), 0, 50);
    assertThat(history.totalElements()).isEqualTo(4);
    Map<String, Object> stored = analysis.get(runId);
    assertThat(stored.get("status")).isEqualTo("FROZEN");
    assertThat(stored.get("intact")).isEqualTo(true);
    assertThat(stored.get("runBy")).isEqualTo(author);
    assertThat(list(stored, "rows")).hasSize(1);
    assertThat(changes(stored, "history")).extracting(AuditTrail.Change::action).contains("RUN", "FREEZE");
  }

  @Test
  @Requirement("VEN-038")
  void customerHistoryShowsDocumentsBalancesAndMasterDataChanges() {
    newSalesSite();
    UUID[] flow = invoicedWithCreditNote();
    users.as(rep, "SALES_REP");
    Map<String, Object> history = analysis.customerHistory(site.company(), flow[0]);
    assertThat((String) history.get("customer")).startsWith("Grossiste");
    assertThat(list(history, "events")).extracting(e -> e.get("kind"))
        .contains("ORDER", "DELIVERY", "INVOICE", "CREDIT_NOTE");
    @SuppressWarnings("unchecked")
    Map<String, Object> totals = (Map<String, Object>) history.get("totals");
    assertThat(((Number) totals.get("invoices")).longValue()).isEqualTo(1);
    assertThat(((Number) totals.get("orders")).longValue()).isEqualTo(1);
    assertThat((BigDecimal) totals.get("credited")).isPositive();
    assertThat((BigDecimal) totals.get("outstanding")).isPositive();
    assertThat(changes(history, "masterDataChanges")).extracting(AuditTrail.Change::action).contains("CREATE", "VALIDATE");
    // a user without sales rights cannot read it
    users.as(unique("mag"), "STOREKEEPER");
    assertThatThrownBy(() -> analysis.customerHistory(site.company(), flow[0])).hasMessage("ACCESS_DENIED");
  }
}
