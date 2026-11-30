package dz.dnd.erp.purchasing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.purchasing.internal.InsightService;
import dz.dnd.erp.purchasing.internal.InvoiceService.InvoiceCommand;
import dz.dnd.erp.purchasing.internal.InvoiceService.InvoiceLineCommand;
import dz.dnd.erp.purchasing.internal.OrderService.OrderCommand;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptCommand;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptLineCommand;
import dz.dnd.erp.purchasing.internal.SourcingService.ContractCommand;
import dz.dnd.erp.purchasing.internal.SourcingService.ContractPrice;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class SupplierManagementIT extends PurchasingIntegrationTest {

  @Autowired
  InsightService insight;

  @Test
  @Requirement({"ACH-023", "EXT-0061", "EXT-0062", "EXT-0063"})
  void contractValidatedByAnotherUserDrivesTheOrderPriceAboveTheConsultationThreshold() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    UUID supplier = supplier(company, "Emballages");
    String author = unique("buyer-c");
    users.as(author, "BUYER");
    UUID contract = sourcing.createContract(company, new ContractCommand(supplier, "Accord-cadre films 2026",
        LocalDate.now().minusDays(1), LocalDate.now().plusDays(20), "Prix fermes, livraison sous 5 jours", 30,
        List.of(new ContractPrice(film, new BigDecimal("50"), new BigDecimal("4"), BigDecimal.ZERO))));
    assertThatThrownBy(() -> sourcing.validateContract(contract)).hasMessage("SOD_PUR_CONTRACT_VALIDATION");
    users.as(unique("ku-ach"), "KEY_USER_PURCHASING");
    sourcing.validateContract(contract);

    UUID da = approvedRequisition(company, requisition(film, "4000", null, "50"));
    users.as(actors.buyer());
    UUID po = orders.create(company, new OrderCommand(da, supplier, null, contract, null, null));
    // 4 000 x 50 x (1 - 4 %) without consultation thanks to the framework contract
    assertThat((BigDecimal) orders.get(po).get("total_net")).isEqualByComparingTo("192000");
    users.as(actors.buyer());
    assertThat(insight.alerts(company)).anySatisfy(a -> assertThat(a.get("type")).isEqualTo("CONTRACT_EXPIRING"));
  }

  @Test
  @Requirement({"ACH-027", "ACH-028", "ACH-029", "EXT-0082", "EXT-0083", "EXT-0084", "EXT-0085", "EXT-0086",
      "EXT-0087", "EXT-0088", "EXT-0089", "EXT-0090"})
  void supplierIsEvaluatedFromDeliveriesQualityAndInvoicesWithPriceHistoryAndAlerts() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    UUID supplier = supplier(company, "Emballages");
    UUID da = approvedRequisition(company, requisition(film, "100", null, "50"));
    users.as(actors.buyer());
    UUID po = orders.create(company, new OrderCommand(da, supplier, null, null, LocalDate.now().minusDays(1), null));
    users.as(actors.buyer());
    assertThat(insight.alerts(company)).anySatisfy(a -> assertThat(a.get("type")).isEqualTo("ORDER_LATE"));
    users.as(actors.storekeeper());
    UUID line = firstPoLine(po);
    receipts.receive(po, new ReceiptCommand(null, "BL", List.of(new ReceiptLineCommand(line, new BigDecimal("100"),
        null, null, null, null))));
    users.as(actors.accountant());
    invoices.record(po, new InvoiceCommand("FE-" + UUID.randomUUID(), LocalDate.now(), LocalDate.now().plusDays(3),
        List.of(new InvoiceLineCommand(line, new BigDecimal("100"), null, new BigDecimal("50"))), null));
    users.as(actors.buyer());
    assertThat(insight.alerts(company)).anySatisfy(a ->
        assertThat(a.get("type")).isEqualTo("INVOICE_DUE_NOT_APPROVED"));
    List<Map<String, Object>> history = insight.priceHistory(company, film, null);
    assertThat(history).extracting(h -> h.get("source")).contains("ORDER");

    users.as(unique("ku-ach"), "KEY_USER_PURCHASING");
    Map<String, Object> evaluation = insight.evaluate(company, supplier, LocalDate.now().minusDays(30),
        LocalDate.now(), new BigDecimal("80"), "Bonne réactivité commerciale");
    // delivered after the expected date: on-time 0 %, complete 100 %, quality 100 %, invoices 100 %, manual 80
    assertThat((BigDecimal) evaluation.get("onTimePct")).isEqualByComparingTo("0");
    assertThat((BigDecimal) evaluation.get("quantityPct")).isEqualByComparingTo("100");
    assertThat((BigDecimal) evaluation.get("score")).isEqualByComparingTo("68");
    assertThat(evaluation.get("grade")).isEqualTo("C");
    assertThat(insight.evaluations(supplier)).hasSize(1);
  }
}
