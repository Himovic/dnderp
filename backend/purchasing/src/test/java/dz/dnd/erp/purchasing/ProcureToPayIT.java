package dz.dnd.erp.purchasing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.budget.BudgetControl;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.purchasing.internal.InvoiceService.InvoiceCommand;
import dz.dnd.erp.purchasing.internal.InvoiceService.InvoiceLineCommand;
import dz.dnd.erp.purchasing.internal.OrderService.OrderCommand;
import dz.dnd.erp.purchasing.internal.OrderService.OrderLineCommand;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptCommand;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptLineCommand;
import dz.dnd.erp.purchasing.internal.RequisitionService;
import dz.dnd.erp.purchasing.internal.RequisitionService.RequisitionCommand;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ProcureToPayIT extends PurchasingIntegrationTest {

  @Autowired
  Ledger ledger;
  @Autowired
  BudgetControl budget;

  static LocalDate yearStart() {
    return LocalDate.of(YEAR, 1, 1);
  }

  static LocalDate yearEnd() {
    return LocalDate.of(YEAR, 12, 31);
  }

  @Test
  @Requirement({"ACH-020", "ACH-022", "ACH-024", "ACH-025", "ACH-026", "SCE-001", "SCE-003",
      "EXT-0046", "EXT-0049", "EXT-0050", "EXT-0051", "EXT-0058", "EXT-0059", "EXT-0064", "EXT-0065", "EXT-0066",
      "EXT-0067", "EXT-0068", "EXT-0069", "EXT-0073", "EXT-0074", "EXT-0075"})
  void requisitionApprovedOrderedReceivedInTwoDeliveriesInvoicedAndPosted() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    UUID supplier = supplier(company, "Emballages");

    // PCI 0/1: requisition by the department, approval by N+1 (the requester cannot approve it)
    users.as(actors.requester());
    UUID da = requisitions.create(company, requisition(film, "1000", null, "50"));
    requisitions.submit(da);
    assertThat(status("requisition", da)).isEqualTo("SUBMITTED");
    UUID task = workflow.find(RequisitionService.DOCUMENT_TYPE, da.toString()).orElseThrow().tasks().get(0).taskId();
    assertThatThrownBy(() -> workflow.approve(task, "moi")).as("the requester is not an approver")
        .hasMessage("WORKFLOW_NOT_APPROVER");
    approvePending(da, actors.manager());
    assertThat(status("requisition", da)).isEqualTo("APPROVED");
    BudgetControl.Availability committed = budget.availability(company, "326", "PROD", LocalDate.now());
    assertThat(committed.committed()).isEqualByComparingTo("50000");

    // PCI 3: order chained to the approved requisition, within the tolerance
    users.as(actors.buyer());
    assertThatThrownBy(() -> orders.create(company, new OrderCommand(da, supplier, null, null, null,
        List.of(new OrderLineCommand(lines(requisitions.get(da)).get(0).get("id") instanceof UUID u ? u : null,
            null, null, new BigDecimal("60"), null))))).hasMessage("PCI_P2P_3_PO_EXCEEDS_REQUISITION");
    UUID po = orders.create(company, new OrderCommand(da, supplier, null, null, LocalDate.now().plusDays(5), null));
    assertThat(status("requisition", da)).isEqualTo("ORDERED");
    Map<String, Object> order = orders.get(po);
    assertThat((BigDecimal) order.get("total_net")).isEqualByComparingTo("50000");

    // PCI 4: receipt by the storekeeper (partial, then the back-order recorded late -> warning)
    users.as(actors.storekeeper());
    UUID line = firstPoLine(po);
    UUID r1 = receipts.receive(po, new ReceiptCommand(Instant.now().minus(Duration.ofHours(2)), "BL-1",
        List.of(new ReceiptLineCommand(line, new BigDecimal("600"), null, null, null, null))));
    assertThat(status("purchase_order", po)).isEqualTo("PARTIALLY_RECEIVED");
    assertThat(receipts.get(r1).get("late_warning")).isNull();
    assertThat(orders.backorders(company, 0, 50).content()).singleElement()
        .satisfies(b -> assertThat((BigDecimal) b.get("remaining")).isEqualByComparingTo("400"));
    assertThatThrownBy(() -> receipts.receive(po, new ReceiptCommand(null, "BL-X",
        List.of(new ReceiptLineCommand(line, new BigDecimal("401"), null, null, null, null)))))
        .hasMessage("PUR_OVER_RECEIPT");
    UUID r2 = receipts.receive(po, new ReceiptCommand(Instant.now().minus(Duration.ofHours(30)), "BL-2",
        List.of(new ReceiptLineCommand(line, new BigDecimal("400"), null, null, null, null))));
    assertThat((String) receipts.get(r2).get("late_warning")).contains("30 h");
    assertThat(status("purchase_order", po)).isEqualTo("RECEIVED");
    assertThat(ledger.balance(company, "326", yearStart(), yearEnd())).isEqualByComparingTo("50000");
    assertThat(ledger.balance(company, "408", yearStart(), yearEnd())).isEqualByComparingTo("-50000");

    // PCI 5: invoice within the 1 % tolerance, BAP by the finance key user, posted and payable
    users.as(actors.accountant());
    UUID inv = invoices.record(po, new InvoiceCommand("FAC-" + UUID.randomUUID(), LocalDate.now(), null,
        List.of(new InvoiceLineCommand(line, new BigDecimal("1000"), null, new BigDecimal("50.40"))), null));
    assertThat(invoices.get(inv).get("match_status")).isEqualTo("MATCHED");
    assertThatThrownBy(() -> invoices.approve(inv)).as("the accountant cannot give the BAP")
        .hasMessage("ACCESS_DENIED");
    users.as(actors.bap());
    Map<String, Object> approved = invoices.approve(inv);
    assertThat(approved.get("status")).isEqualTo("APPROVED");
    assertThat(ledger.balance(company, "408", yearStart(), yearEnd())).isEqualByComparingTo("0");
    assertThat(ledger.balance(company, "608", yearStart(), yearEnd())).isEqualByComparingTo("400");
    assertThat(ledger.partnerBalance(company, supplier, "SUPPLIER", yearEnd())).isEqualByComparingTo("-59976.00");
    assertThat(ledger.openItems(company, supplier, "SUPPLIER")).as("408 accruals lettered, only the payable is open")
        .extracting(Ledger.OpenItem::account).containsOnly("401");
    assertThat(budget.availability(company, "326", "PROD", LocalDate.now()).committed())
        .as("commitment consumed by the invoice").isEqualByComparingTo("0");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM purchasing.price_history WHERE item_id = ?", Long.class, film))
        .isEqualTo(2);
  }

  @Test
  @Requirement({"EXT-0048", "EXT-0060"})
  void requisitionAndOrderHistoryIsInTheChainedAuditLog() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    UUID supplier = supplier(company, "Emballages");
    UUID po = order(company, film, supplier, "10", null, "50");
    String poNumber = jdbc.queryForObject("SELECT number FROM purchasing.purchase_order WHERE id = ?", String.class, po);
    String daNumber = jdbc.queryForObject("SELECT r.number FROM purchasing.requisition r JOIN purchasing.purchase_order o "
        + "ON o.requisition_id = r.id WHERE o.id = ?", String.class, po);
    users.as(actors.buyer());
    orders.cancel(po, "Besoin couvert par un transfert inter-sites");
    assertThat(jdbc.queryForList("SELECT action FROM platform.audit_log WHERE module = 'purchasing' AND entity_id = ? "
        + "AND company_id = ? ORDER BY seq", String.class, daNumber, company))
        .containsExactly("CREATE", "SUBMIT", "APPROVE");
    assertThat(jdbc.queryForList("SELECT action || ':' || actor FROM platform.audit_log WHERE module = 'purchasing' "
        + "AND entity_id = ? AND company_id = ? ORDER BY seq", String.class, poNumber, company))
        .containsExactly("ISSUE:" + actors.buyer(), "CANCEL:" + actors.buyer());
    assertThat(jdbc.queryForObject("SELECT reason FROM platform.audit_log WHERE entity_id = ? AND company_id = ? "
        + "AND action = 'CANCEL'", String.class, poNumber, company)).contains("transfert");
  }

  @Test
  @Requirement({"EXT-0047", "SCE-001"})
  void pci0RequisitionNeedsCostCentreJustificationAndSpecifications() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    users.as(actors.requester());
    RequisitionCommand ok = requisition(film, "10", null, "50");
    assertThatThrownBy(() -> requisitions.create(company, new RequisitionCommand("XXX", null, "d",
        ok.justification(), ok.lines()))).hasMessage("FIN_ANALYTIC_VALUE_UNKNOWN");
    assertThatThrownBy(() -> requisitions.create(company, new RequisitionCommand("PROD", null, "d", "court",
        ok.lines()))).hasMessage("PCI_P2P_0_JUSTIFICATION_REQUIRED");
    assertThatThrownBy(() -> requisitions.create(company, new RequisitionCommand("PROD", null, "d",
        ok.justification(), List.of(new RequisitionService.LineCommand(film, null, " ", BigDecimal.ONE, null,
            BigDecimal.TEN))))).hasMessage("PCI_P2P_0_SPECIFICATIONS_REQUIRED");
    assertThat(requisitions.create(company, ok)).isNotNull();
  }

  @Test
  @Requirement({"FIN-010", "EXT-0049", "EXT-0050"})
  void pci1ApprovalAboveDfcThresholdAndBudgetCommitmentIsBlocking() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    // 1 200 000 > 500 000: N+1 then DFC; the 326 budget is only 1 000 000
    users.as(actors.requester());
    UUID da = requisitions.create(company, requisition(film, "24000", null, "50"));
    requisitions.submit(da);
    approvePending(da, actors.manager());
    assertThat(status("requisition", da)).isEqualTo("SUBMITTED");
    assertThatThrownBy(() -> approvePending(da, actors.dfc())).hasMessage("BUDGET_EXCEEDED");
    assertThat(status("requisition", da)).isEqualTo("SUBMITTED");
    // Nominal: within budget the DFC approval commits the budget
    UUID small = approvedRequisition(company, requisition(film, "12000", null, "50"));
    assertThat(status("requisition", small)).isEqualTo("APPROVED");
    assertThat(budget.availability(company, "326", "PROD", LocalDate.now()).committed())
        .isEqualByComparingTo("600000");
  }

  @Test
  @Requirement({"ACH-021", "SCE-002", "EXT-0052", "EXT-0053", "EXT-0054", "EXT-0055", "EXT-0056", "EXT-0057"})
  void pci2ConsultationNeedsThreeQuotesAboveThresholdAndADecision() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    UUID s1 = supplier(company, "Sahel");
    UUID s2 = supplier(company, "Atlas");
    UUID s3 = supplier(company, "Tell");
    UUID da = approvedRequisition(company, requisition(film, "4000", null, "50"));
    users.as(actors.buyer());
    assertThatThrownBy(() -> orders.create(company, new OrderCommand(da, s1, null, null, null, null)))
        .as("200 000 DA requires a consultation").hasMessage("PCI_P2P_2_MIN_QUOTES");
    UUID rfq = sourcing.createRfq(da, LocalDate.now().plusDays(7));
    UUID line = (UUID) lines(requisitions.get(da)).get(0).get("id");
    assertThatThrownBy(() -> sourcing.addQuote(rfq, quote(s1, line, "49", false)))
        .hasMessage("PCI_P2P_2_CONFLICT_DECLARATION_REQUIRED");
    sourcing.addQuote(rfq, quote(s1, line, "49", true));
    UUID q2 = sourcing.addQuote(rfq, quote(s2, line, "47.5", true));
    assertThatThrownBy(() -> sourcing.award(rfq, q2, "Moins-disant à qualité égale"))
        .hasMessage("PCI_P2P_2_MIN_QUOTES");
    sourcing.addQuote(rfq, quote(s3, line, "52", true));
    Map<String, Object> comparison = sourcing.award(rfq, q2, "Moins-disant à qualité égale, délai 5 jours");
    assertThat(comparison.get("status")).isEqualTo("AWARDED");
    assertThat(lines(Map.of("lines", comparison.get("quotes"))).get(0).get("supplier_id")).isEqualTo(s2);
    assertThatThrownBy(() -> orders.create(company, new OrderCommand(da, s1, rfq, null, null, null)))
        .hasMessage("PUR_SUPPLIER_NOT_AWARDED");
    UUID po = orders.create(company, new OrderCommand(da, s2, rfq, null, null, null));
    assertThat((BigDecimal) orders.get(po).get("total_net")).isEqualByComparingTo("190000");
  }

  private static dz.dnd.erp.purchasing.internal.SourcingService.QuoteCommand quote(UUID supplier, UUID line,
      String price, boolean declared) {
    return new dz.dnd.erp.purchasing.internal.SourcingService.QuoteCommand(supplier, "DEV-" + price, LocalDate.now(),
        5, LocalDate.now().plusDays(30), declared, Map.of(line, new BigDecimal(price)), null);
  }

  @Test
  @Requirement({"EXT-0058", "EXT-0059"})
  void pci3NoOrderWithoutApprovedRequisition() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    UUID supplier = supplier(company, "Emballages");
    users.as(actors.requester());
    UUID da = requisitions.create(company, requisition(film, "10", null, "50"));
    requisitions.submit(da);
    users.as(actors.buyer());
    assertThatThrownBy(() -> orders.create(company, new OrderCommand(da, supplier, null, null, null, null)))
        .hasMessage("PCI_P2P_3_PO_WITHOUT_REQUISITION");
    assertThatThrownBy(() -> orders.create(company, new OrderCommand(null, supplier, null, null, null, null)))
        .hasMessage("PCI_P2P_3_PO_WITHOUT_REQUISITION");
    approvePending(da, actors.manager());
    users.as(actors.buyer());
    assertThat(orders.create(company, new OrderCommand(da, supplier, null, null, null, null))).isNotNull();
  }

  @Test
  @Requirement({"ACH-026", "SCE-004", "EXT-0076", "EXT-0077", "EXT-0078", "EXT-0079", "EXT-0080", "EXT-0081"})
  void pci5PriceDeviationAboveThresholdBlocksTheBapUntilAcceptedOrCredited() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    UUID supplier = supplier(company, "Emballages");
    UUID po = order(company, film, supplier, "1000", null, "50");
    UUID line = firstPoLine(po);
    users.as(actors.storekeeper());
    receipts.receive(po, new ReceiptCommand(null, "BL", List.of(new ReceiptLineCommand(line, new BigDecimal("1000"),
        null, null, null, null))));

    users.as(actors.accountant());
    String number = "FAC-" + UUID.randomUUID();
    UUID inv = invoices.record(po, new InvoiceCommand(number, LocalDate.now(), null,
        List.of(new InvoiceLineCommand(line, new BigDecimal("1000"), null, new BigDecimal("51.50"))), null));
    assertThat(invoices.get(inv).get("match_status")).isEqualTo("EXCEPTION");
    assertThatThrownBy(() -> invoices.record(po, new InvoiceCommand(number, LocalDate.now(), null,
        List.of(new InvoiceLineCommand(line, BigDecimal.ONE, null, BigDecimal.ONE)), null)))
        .hasMessage("PUR_INVOICE_DUPLICATE");
    users.as(actors.bap());
    assertThatThrownBy(() -> invoices.approve(inv)).hasMessage("PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED");

    // Treatment: credit note of the price difference, then BAP
    users.as(actors.accountant());
    UUID cn = invoices.creditNote(inv, new dz.dnd.erp.purchasing.internal.InvoiceService.CreditNoteCommand(
        "AV-" + UUID.randomUUID(), LocalDate.now(), Map.of(line, new BigDecimal("1500")),
        "Ristourne obtenue sur l’écart de prix du film"));
    users.as(actors.bap());
    invoices.approve(cn);
    assertThat(invoices.get(inv).get("exception_approved_by")).asString().startsWith("AVOIR");
    invoices.approve(inv);
    assertThat(ledger.balance(company, "608", yearStart(), yearEnd())).isEqualByComparingTo("0");
    assertThat(ledger.partnerBalance(company, supplier, "SUPPLIER", yearEnd())).isEqualByComparingTo("-59500.00");
  }

  @Test
  @Requirement({"EXT-0077", "SCE-004"})
  void pci5ExceptionAcceptedByAnotherUserWithAReason() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    UUID supplier = supplier(company, "Emballages");
    UUID po = order(company, film, supplier, "100", null, "50");
    UUID line = firstPoLine(po);
    users.as(actors.storekeeper());
    receipts.receive(po, new ReceiptCommand(null, "BL", List.of(new ReceiptLineCommand(line, new BigDecimal("60"),
        null, null, null, null))));
    users.as(actors.accountant());
    UUID tooMany = invoices.record(po, new InvoiceCommand("FQ-" + UUID.randomUUID(), LocalDate.now(), null,
        List.of(new InvoiceLineCommand(line, new BigDecimal("100"), null, new BigDecimal("50"))), null));
    users.as(actors.bap());
    assertThatThrownBy(() -> invoices.approve(tooMany)).hasMessage("PCI_P2P_5_QTY_NOT_RECEIVED");
    users.as(actors.accountant());
    invoices.cancel(tooMany, "Facture rejetée : quantité non livrée");
    UUID inv = invoices.record(po, new InvoiceCommand("FP-" + UUID.randomUUID(), LocalDate.now(), null,
        List.of(new InvoiceLineCommand(line, new BigDecimal("60"), null, new BigDecimal("52"))), null));
    assertThatThrownBy(() -> invoices.acceptException(inv, "Hausse de prix acceptée")).hasMessage("ACCESS_DENIED");
    users.as(actors.bap());
    assertThatThrownBy(() -> invoices.acceptException(inv, "court")).hasMessage("REASON_REQUIRED");
    invoices.acceptException(inv, "Hausse matière confirmée par la direction achats");
    assertThat(invoices.approve(inv).get("status")).isEqualTo("APPROVED");
    assertThat(ledger.balance(company, "608", yearStart(), yearEnd())).isEqualByComparingTo("120");
  }

  @Test
  @Requirement({"ACH-024", "EXT-0070", "EXT-0071", "EXT-0072"})
  void qualityControlledReceiptStaysInQuarantineUntilAQualityDecision() {
    UUID company = newCompany("5000000", "1000000");
    UUID beef = carcass(company);
    UUID supplier = supplier(company, "Abattoir");
    UUID po = order(company, beef, supplier, "3", "840", "100");
    UUID line = firstPoLine(po);
    assertThat(jdbc.queryForObject("SELECT price_basis FROM purchasing.po_line WHERE id = ?", String.class, line))
        .isEqualTo("SECONDARY");
    users.as(actors.storekeeper());
    assertThatThrownBy(() -> receipts.receive(po, new ReceiptCommand(null, "BL", List.of(
        new ReceiptLineCommand(line, new BigDecimal("2"), new BigDecimal("560"), null, null, null)))))
        .hasMessage("PUR_LOT_REQUIRED");
    UUID r = receipts.receive(po, new ReceiptCommand(null, "BL", List.of(
        new ReceiptLineCommand(line, new BigDecimal("2"), new BigDecimal("560"), "LOT-A", null, null),
        new ReceiptLineCommand(line, new BigDecimal("1"), new BigDecimal("280"), "LOT-B", null, null))));
    List<Map<String, Object>> rl = lines(receipts.get(r));
    assertThat(rl).allSatisfy(l -> assertThat(l.get("quality_status")).isEqualTo("QUARANTINE"));
    assertThat(ledger.balance(company, "31", yearStart(), yearEnd())).isEqualByComparingTo("84000");

    users.as(actors.accountant());
    UUID early = invoices.record(po, new InvoiceCommand("FC-" + UUID.randomUUID(), LocalDate.now(), null,
        List.of(new InvoiceLineCommand(line, new BigDecimal("2"), new BigDecimal("560"), new BigDecimal("100"))),
        null));
    assertThat(invoices.get(early).get("match_status")).as("nothing accepted yet").isEqualTo("EXCEPTION");
    invoices.cancel(early, "En attente de la décision qualité");

    users.as(actors.quality());
    UUID lotA = rl.stream().filter(l -> "LOT-A".equals(l.get("lot_number"))).findFirst().orElseThrow()
        .get("id") instanceof UUID u ? u : null;
    UUID lotB = rl.stream().filter(l -> "LOT-B".equals(l.get("lot_number"))).findFirst().orElseThrow()
        .get("id") instanceof UUID v ? v : null;
    receipts.qualityDecision(lotA, true, null);
    assertThatThrownBy(() -> receipts.qualityDecision(lotB, false, "pH")).hasMessage("REASON_REQUIRED");
    receipts.qualityDecision(lotB, false, "Température à cœur 9 °C à réception : refusé");
    assertThat(ledger.balance(company, "31", yearStart(), yearEnd())).isEqualByComparingTo("56000");
    assertThat(orders.backorders(company, 0, 50).content()).singleElement()
        .satisfies(b -> assertThat((BigDecimal) b.get("remaining")).isEqualByComparingTo("1"));

    users.as(actors.accountant());
    UUID inv = invoices.record(po, new InvoiceCommand("FC-" + UUID.randomUUID(), LocalDate.now(), null,
        List.of(new InvoiceLineCommand(line, new BigDecimal("2"), new BigDecimal("560"), new BigDecimal("100"))),
        null));
    assertThat(invoices.get(inv).get("match_status")).isEqualTo("MATCHED");
    users.as(actors.bap());
    invoices.approve(inv);
    // TVA 9 % on 56 000
    assertThat(ledger.partnerBalance(company, supplier, "SUPPLIER", yearEnd())).isEqualByComparingTo("-61040.00");
  }
}
