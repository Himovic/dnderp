package dz.dnd.erp.supplierportal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.purchasing.PurchasingIntegrationTest;
import dz.dnd.erp.purchasing.internal.InvoiceService.InvoiceCommand;
import dz.dnd.erp.purchasing.internal.InvoiceService.InvoiceLineCommand;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptCommand;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptLineCommand;
import dz.dnd.erp.supplierportal.internal.PortalService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class SupplierPortalIT extends PurchasingIntegrationTest {

  @Autowired
  PortalService portal;

  @Test
  void supplierSeesOnlyItsOwnOrdersConfirmsAndDepositsInvoices() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    UUID mine = supplier(company, "Emballages");
    UUID other = supplier(company, "Concurrent");
    UUID poMine = order(company, film, mine, "100", null, "50");
    UUID poOther = order(company, film, other, "100", null, "50");

    String supplierUser = unique("fournisseur");
    users.ensure(supplierUser, "SUPPLIER_PORTAL");
    users.as(supplierUser);
    assertThatThrownBy(() -> portal.profile()).as("no account linked yet").hasMessage("PORTAL_NO_ACCOUNT");
    users.as(unique("ku-ach"), "KEY_USER_PURCHASING");
    portal.grant(company, supplierUser, mine);

    users.as(supplierUser);
    assertThat(portal.myOrders(0, 50).content()).extracting(o -> o.id()).containsExactly(poMine);
    assertThatThrownBy(() -> portal.myOrder(poOther)).hasMessage("NOT_FOUND");
    assertThatThrownBy(() -> orders.get(poMine)).as("no access to the internal purchasing API")
        .hasMessage("ACCESS_DENIED");
    portal.confirm(poMine);
    assertThat(portal.myOrder(poMine).supplierConfirmed()).isTrue();
    portal.submitInvoice(poMine, "F-2026-77", LocalDate.now(), new BigDecimal("5950"), "f.pdf", "application/pdf",
        "%PDF-1.4 facture".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> portal.submitInvoice(poMine, "F-2026-77", LocalDate.now(), BigDecimal.TEN, null, null,
        null)).hasMessage("PORTAL_INVOICE_DUPLICATE");
    assertThatThrownBy(() -> portal.submitInvoice(poOther, "F-X", LocalDate.now(), BigDecimal.TEN, null, null, null))
        .hasMessage("NOT_FOUND");

    // Accounts payable processes the deposit through the normal purchasing flow
    users.as(actors.accountant());
    List<Map<String, Object>> submissions = portal.submissions(company, null, 0, 50).content();
    assertThat(submissions).singleElement().satisfies(s -> assertThat(s.get("supplier_number"))
        .isEqualTo("F-2026-77"));
    users.as(actors.storekeeper());
    UUID line = firstPoLine(poMine);
    receipts.receive(poMine, new ReceiptCommand(null, "BL", List.of(new ReceiptLineCommand(line,
        new BigDecimal("100"), null, null, null, null))));
    users.as(actors.accountant());
    UUID inv = invoices.record(poMine, new InvoiceCommand("F-2026-77", LocalDate.now(), null,
        List.of(new InvoiceLineCommand(line, new BigDecimal("100"), null, new BigDecimal("50"))), null));
    portal.process((UUID) submissions.get(0).get("id"), true, "Enregistrée");

    users.as(supplierUser);
    assertThat(portal.myInvoices(0, 50)).singleElement().satisfies(i -> assertThat(i.get("status"))
        .isEqualTo("IN_PROCESS"));
    users.as(actors.bap());
    invoices.approve(inv);
    users.as(supplierUser);
    assertThat(portal.myInvoices(0, 50)).singleElement().satisfies(i -> assertThat(i.get("status"))
        .isEqualTo("APPROVED_UNPAID"));

    users.as(unique("ku-ach"), "KEY_USER_PURCHASING");
    portal.revoke(supplierUser, "Fin de la relation commerciale");
    users.as(supplierUser);
    assertThatThrownBy(() -> portal.myOrders(0, 50)).hasMessage("PORTAL_NO_ACCOUNT");
  }
}
