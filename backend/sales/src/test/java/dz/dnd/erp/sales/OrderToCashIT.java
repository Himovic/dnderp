package dz.dnd.erp.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.sales.internal.CollectionService;
import dz.dnd.erp.sales.internal.InvoiceService;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderToCashIT extends SalesIntegrationTest {

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Map<String, Object> m, String key) {
    return (List<Map<String, Object>>) m.get(key);
  }

  private BigDecimal books(String account) {
    return books(site.company(), account);
  }

  @Test
  @Requirement({"D02", "VEN-030", "VEN-031", "VEN-033", "VEN-034", "VEN-035", "VEN-037", "SCE-005", "SCE-006",
      "EXT-0097", "EXT-0098", "EXT-0099", "EXT-0106", "EXT-0107", "EXT-0108", "EXT-0109", "EXT-0110", "EXT-0111",
      "EXT-0118", "EXT-0119", "EXT-0121", "EXT-0122", "EXT-0123", "EXT-0124", "EXT-0125", "EXT-0126", "EXT-0130",
      "EXT-0131", "EXT-0132"})
  void orderAllocatedFefoPreparedDeliveredWithProofInvoicedAndCollected() {
    newSalesSite();
    UUID customer = customer("5000000");
    UUID order = order(customer, "4", null);
    Map<String, Object> o = salesOrders.get(order);
    // weight-priced line: 4 colis × 5 kg × 1 800 DA
    assertThat((BigDecimal) o.get("total_net")).isEqualByComparingTo("36000");
    assertThat(salesOrders.submit(order)).isEqualTo("CONFIRMED");
    assertThat(list(salesOrders.get(order), "pickLists")).hasSize(1);
    // PCI 2: the allocation is FEFO (the lot expiring first), made by the system
    assertThat(jdbc.queryForObject("SELECT count(DISTINCT lot_id) FROM inventory.reservation WHERE source_id IN "
        + "(SELECT pick_list_id::text FROM sales.allocation WHERE order_id = ?)", Long.class, order)).isEqualTo(1L);

    shipOrder(order);
    assertThat(orderStatus(order)).isEqualTo("DELIVERED");
    UUID delivery = jdbc.queryForObject("SELECT id FROM sales.delivery WHERE order_id = ?", UUID.class, order);
    // PCI 4: no invoice before the proof of delivery
    users.as(actors.accountant());
    assertThatThrownBy(() -> salesInvoices.invoiceOrder(order)).hasMessage("O2C_PCI_4_POD_REQUIRED");
    users.as(actors.storekeeper(), "STOREKEEPER");
    assertThatThrownBy(() -> deliveries.recordPod(delivery, "M. Client", null, null, null, null))
        .as("the scan of the signed delivery note is mandatory").hasMessage("O2C_PCI_4_POD_REQUIRED");
    signDeliveries(order);

    // PCI 5: the invoice is built from the delivery notes (quantities and weights delivered)
    users.as(actors.accountant());
    UUID invoice = salesInvoices.invoiceOrder(order);
    Map<String, Object> inv = salesInvoices.get(invoice);
    assertThat((BigDecimal) inv.get("net")).isEqualByComparingTo("36000");
    assertThat((BigDecimal) inv.get("vat")).isEqualByComparingTo("6840");
    assertThat(inv.get("customer_nif")).isNotNull();
    assertThat(orderStatus(order)).isEqualTo("INVOICED");
    assertThat(books("411")).isEqualByComparingTo("42840");
    assertThat(books("701")).isEqualByComparingTo("-36000");
    assertThat(books("600")).as("cost of goods posted at shipment").isPositive();

    // PCI 7: receipt by the treasurer, invoice paid and lettered
    users.as(unique("trs"), "TREASURER");
    Map<String, Object> receipt = collections.receive(site.company(), new CollectionService.ReceiptCommand(customer,
        LocalDate.now(), new BigDecimal("42840"), "TRANSFER", "512", "VIR-1", List.of(invoice)));
    assertThat(receipt.get("lettering")).isNotNull();
    assertThat(jdbc.queryForObject("SELECT status FROM sales.invoice WHERE id = ?", String.class, invoice))
        .isEqualTo("PAID");
    assertThat(books("411")).isEqualByComparingTo("0");
  }

  @Test
  @Requirement({"SCE-009", "VEN-032", "EXT-0100", "EXT-0101", "EXT-0102", "EXT-0103", "EXT-0104", "EXT-0105"})
  void priceIsTheListPriceAndADiscountAboveTheGridNeedsSalesManagement() {
    newSalesSite();
    UUID customer = customer("5000000");
    // PCI 0 violation: a manual price is refused
    users.as(rep, "SALES_REP");
    assertThatThrownBy(() -> salesOrders.create(site.company(), new SalesOrders.OrderRequest(customer, null, null, null,
        null, "PROD", List.of(new SalesOrders.OrderLine(cut, BigDecimal.ONE, null, new BigDecimal("1500"), null)))))
        .hasMessage("O2C_PCI_0_PRICE_OVERRIDE");
    // within the grid (5 %): confirmed directly
    assertThat(salesOrders.submit(order(customer, "1", "5"))).isEqualTo("CONFIRMED");
    // above the grid: pending until sales management approves; the author cannot approve
    String both = unique("both");
    users.as(both, bothDutiesRole("sales:order:*", "sales:discount:*"));
    UUID own = salesOrders.create(site.company(), new SalesOrders.OrderRequest(customer, null, null, null, null, "PROD",
        List.of(new SalesOrders.OrderLine(cut, BigDecimal.ONE, null, null, new BigDecimal("12")))));
    assertThat(salesOrders.submit(own)).isEqualTo("DISCOUNT_PENDING");
    assertThatThrownBy(() -> salesOrders.approveDiscount(own, "ok")).hasMessage("SOD_O2C_DISCOUNT_APPROVAL");
    UUID order = order(customer, "1", "12");
    assertThat(salesOrders.submit(order)).isEqualTo("DISCOUNT_PENDING");
    users.as(rep, "SALES_REP");
    assertThatThrownBy(() -> salesOrders.approveDiscount(order, "ok")).hasMessage("ACCESS_DENIED");
    users.as(unique("dir-com"), "KEY_USER_SALES");
    assertThat(salesOrders.approveDiscount(order, "Client stratégique, volume annuel")).isEqualTo("CONFIRMED");
    assertThat((BigDecimal) salesOrders.get(order).get("total_net")).isEqualByComparingTo("7920");
  }

  @Test
  @Requirement({"VEN-039", "EXT-0112", "EXT-0113", "EXT-0114"})
  void orderAboveTheCreditLimitIsBlockedAndOnlyCreditManagementReleasesIt() {
    newSalesSite();
    UUID customer = customer("20000");
    UUID order = order(customer, "4", null);
    assertThat(salesOrders.submit(order)).isEqualTo("CREDIT_BLOCKED");
    assertThat((String) salesOrders.get(order).get("block_reason")).contains("plafond");
    assertThat(salesOrders.get(order).get("pickLists")).asList().isEmpty();
    // the sales representative can never release it
    assertThatThrownBy(() -> salesOrders.releaseCredit(order, "Client connu depuis 10 ans"))
        .hasMessage("ACCESS_DENIED");
    users.as(unique("dfc"), "KEY_USER_FINANCE");
    assertThat(salesOrders.releaseCredit(order, "Garantie bancaire reçue ce jour")).isEqualTo("CONFIRMED");
    assertThat(salesOrders.get(order).get("pickLists")).asList().hasSize(1);
  }

  @Test
  @Requirement({"SCE-010", "VEN-040", "EXT-0115", "EXT-0116", "EXT-0117"})
  void shortageCreatesABackorderAllocatedWhenStockArrives() {
    newSalesSite();
    UUID customer = customer("50000000");
    UUID order = order(customer, "25", null);
    assertThat(salesOrders.submit(order)).isEqualTo("CONFIRMED");
    Map<String, Object> line = list(salesOrders.get(order), "lines").get(0);
    assertThat((BigDecimal) line.get("allocated_primary")).isEqualByComparingTo("20");
    assertThat((BigDecimal) line.get("backorder_primary")).isEqualByComparingTo("5");
    users.as(rep, "SALES_REP");
    assertThat(salesOrders.backorders(site.company())).extracting(b -> b.get("order_id")).contains(order);
    shipOrder(order);
    assertThat(orderStatus(order)).isEqualTo("PARTIALLY_DELIVERED");
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    stock.receive(new dz.dnd.erp.inventory.StockService.Receipt(site.company(), cut, unique("L3"), LocalDate.now().plusDays(20), null,
        site.loc("CF01-03"), new BigDecimal("10"), new BigDecimal("50"), new BigDecimal("50000"), "30", "AVAILABLE",
        "OPENING", "test", null, "Opening", unique("op")));
    users.as(rep, "SALES_REP");
    salesOrders.allocate(order);
    shipOrder(order);
    assertThat(orderStatus(order)).isEqualTo("DELIVERED");
    assertThat(list(salesOrders.get(order), "deliveries")).hasSize(2);
  }

  @Test
  @Requirement({"SCE-011", "VEN-036", "EXT-0127", "EXT-0128", "EXT-0129"})
  void creditNoteIsJustifiedValidatedByAnotherUserAndPosted() {
    newSalesSite();
    UUID customer = customer("5000000");
    UUID order = order(customer, "2", null);
    salesOrders.submit(order);
    shipOrder(order);
    signDeliveries(order);
    users.as(actors.accountant());
    UUID invoice = salesInvoices.invoiceOrder(order);
    UUID line = (UUID) list(salesInvoices.get(invoice), "lines").get(0).get("id");
    assertThatThrownBy(() -> salesInvoices.createCreditNote(invoice, "abîmé", List.of(new InvoiceService.CreditLine(
        line, BigDecimal.ONE)))).hasMessage("REASON_REQUIRED");
    assertThatThrownBy(() -> salesInvoices.createCreditNote(invoice, "Colis refusé à la livraison (rupture du vide)",
        List.of(new InvoiceService.CreditLine(line, new BigDecimal("3"))))).hasMessage("SAL_CREDIT_EXCEEDS_INVOICE");
    UUID cn = salesInvoices.createCreditNote(invoice, "Colis refusé à la livraison (rupture du vide)",
        List.of(new InvoiceService.CreditLine(line, BigDecimal.ONE)));
    // the accountant who created it has no validation right
    assertThatThrownBy(() -> salesInvoices.validateCreditNote(cn)).hasMessage("ACCESS_DENIED");
    // a user holding both duties still cannot validate their own credit note
    users.as(unique("both"), bothDutiesRole("sales:creditnote:*", "sales:invoice:read"));
    UUID own = salesInvoices.createCreditNote(invoice, "Erreur de poids constatée au déchargement",
        List.of(new InvoiceService.CreditLine(line, BigDecimal.ONE)));
    assertThatThrownBy(() -> salesInvoices.validateCreditNote(own)).hasMessage("SOD_O2C_CREDITNOTE");
    users.as(unique("daf"), "KEY_USER_FINANCE");
    Map<String, Object> validated = salesInvoices.validateCreditNote(cn);
    assertThat(validated.get("status")).isEqualTo("VALIDATED");
    assertThat((BigDecimal) validated.get("gross")).isEqualByComparingTo("10710");
    assertThat(books("411")).isEqualByComparingTo("10710");
  }

  @Test
  @Requirement(value = {"VEN-038", "EXT-0133", "EXT-0134", "EXT-0135"}, partial = true)
  void agedBalanceAndDunningOfOverdueInvoices() {
    newSalesSite();
    UUID customer = customer("5000000");
    UUID order = order(customer, "1", null);
    salesOrders.submit(order);
    shipOrder(order);
    signDeliveries(order);
    users.as(actors.accountant());
    UUID invoice = salesInvoices.invoiceOrder(order);
    jdbc.update("UPDATE sales.invoice SET due_date = current_date - 20 WHERE id = ?", invoice);
    // the posted entry keeps its due date (immutable): the test moves "today" through the tolerance parameter
    jdbc.update("INSERT INTO platform.parameter (id, param_key, company_id, value_type, param_value, valid_from, "
        + "created_at, created_by, updated_at, updated_by) VALUES (gen_random_uuid(), "
        + "'sales.credit.overdue-tolerance-days', ?, 'INTEGER', '-50', current_date - 1, now(), 't', now(), 't')",
        site.company());
    List<Map<String, Object>> aging = collections.aging(site.company(), null);
    assertThat(aging).singleElement().satisfies(a -> assertThat((BigDecimal) a.get("d30")).isPositive());
    assertThat(collections.runDunningNow(site.company())).isEqualTo(1);
    assertThat(collections.runDunningNow(site.company())).as("each reminder is sent once").isZero();
    // PCI 1: the overdue invoice now blocks a new order
    UUID next = order(customer, "1", null);
    assertThat(salesOrders.submit(next)).isEqualTo("CREDIT_BLOCKED");
  }
}
