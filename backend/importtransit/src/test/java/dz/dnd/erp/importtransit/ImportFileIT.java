package dz.dnd.erp.importtransit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.importtransit.internal.ImportFileService;
import dz.dnd.erp.importtransit.internal.ImportFileService.CostCommand;
import dz.dnd.erp.importtransit.internal.ImportFileService.DeclarationCommand;
import dz.dnd.erp.importtransit.internal.ImportFileService.FileCommand;
import dz.dnd.erp.purchasing.PurchasingIntegrationTest;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptCommand;
import dz.dnd.erp.purchasing.internal.ReceiptService.ReceiptLineCommand;
import dz.dnd.erp.purchasing.internal.RequisitionService.LineCommand;
import dz.dnd.erp.purchasing.internal.RequisitionService.RequisitionCommand;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ImportFileIT extends PurchasingIntegrationTest {

  @Autowired
  ImportFileService imports;
  @Autowired
  Ledger ledger;

  @Test
  @Requirement(value = {"ACH-022", "ACH-024"}, partial = true)
  void importFileIsDomiciledDocumentedClearedAndItsLandedCostsCapitalised() {
    UUID company = newCompany("5000000", "1000000");
    UUID film = packaging(company);
    UUID beef = carcass(company);
    UUID exporter = supplier(company, "Exportateur");
    UUID forwarder = supplier(company, "Transitaire");
    UUID po = order(company, exporter, new RequisitionCommand("PROD", null, "Import", "Importation trimestrielle",
        List.of(new LineCommand(film, "Film", "FT-01", new BigDecimal("1000"), null, new BigDecimal("50")),
            new LineCommand(beef, "Carcasses", "FT-02", new BigDecimal("3"), new BigDecimal("840"),
                new BigDecimal("50")))));

    users.as(actors.buyer());
    UUID file = imports.create(company, new FileCommand(po, "CFR", "EUR", new BigDecimal("600"), "LETTER_OF_CREDIT",
        null, null, null));
    DeclarationCommand d10 = new DeclarationCommand("D10-2026-0042", LocalDate.now(), "Port d'Alger",
        new BigDecimal("92000"), new BigDecimal("30000"), new BigDecimal("20000"), null, forwarder);
    assertThatThrownBy(() -> imports.clear(file, d10)).hasMessage("IMP_DOMICILIATION_REQUIRED");
    imports.domiciliate(file, "BNA", "DOM-16-2026-0001", LocalDate.now());
    assertThatThrownBy(() -> imports.clear(file, d10)).hasMessage("IMP_DOCUMENTS_MISSING");
    for (String type : new String[] {"COMMERCIAL_INVOICE", "BILL_OF_LADING", "ORIGIN_CERTIFICATE",
        "HEALTH_CERTIFICATE"}) {
      imports.addDocument(file, type, type + "-1", null, LocalDate.now());
    }
    imports.addShipment(file, new ImportFileService.ShipmentCommand("SEA", "BL-MSC-123", "MSC Alger", "Marseille",
        "Alger", "MSCU1234567", LocalDate.now().minusDays(5), LocalDate.now()));
    assertThat(imports.get(file).get("missingDocuments")).asList().isEmpty();

    users.as(actors.storekeeper());
    List<UUID> lines = jdbc.queryForList("SELECT id FROM purchasing.po_line WHERE po_id = ? ORDER BY line_no",
        UUID.class, po);
    receipts.receive(po, new ReceiptCommand(null, "BL-MSC-123", List.of(
        new ReceiptLineCommand(lines.get(0), new BigDecimal("1000"), null, null, null, null),
        new ReceiptLineCommand(lines.get(1), new BigDecimal("3"), new BigDecimal("840"), "LOT-IMP", null, null))));

    users.as(actors.buyer());
    assertThatThrownBy(() -> imports.close(file)).hasMessage("IMP_FILE_STATUS_INVALID");
    imports.clear(file, d10);
    imports.addCost(file, new CostCommand("FREIGHT", "Fret et manutention", new BigDecimal("12000"), "WEIGHT",
        forwarder, null, "FT-TR-9"));
    Map<String, Object> closed = imports.close(file);

    LocalDate from = LocalDate.of(YEAR, 1, 1);
    LocalDate to = LocalDate.of(YEAR, 12, 31);
    // duties 30 000 by value (50 000 / 42 000), freight 12 000 by weight (10 kg / 840 kg)
    assertThat(ledger.balance(company, "326", from, to)).isEqualByComparingTo("66445.53");
    assertThat(ledger.balance(company, "31", from, to)).isEqualByComparingTo("67554.47");
    assertThat(ledger.balance(company, "4456", from, to)).isEqualByComparingTo("20000");
    assertThat(ledger.balance(company, "447", from, to)).isEqualByComparingTo("-50000");
    assertThat(ledger.partnerBalance(company, forwarder, "SUPPLIER", to)).isEqualByComparingTo("-12000");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> result = (List<Map<String, Object>>) closed.get("lines");
    assertThat((BigDecimal) result.get(0).get("unitLandedCost")).isEqualByComparingTo("66.4455");
    assertThat(imports.get(file).get("status")).isEqualTo("CLOSED");
    assertThatThrownBy(() -> imports.addCost(file, new CostCommand("OTHER", "Tardif", BigDecimal.TEN, null, null,
        null, null))).hasMessage("IMP_FILE_STATUS_INVALID");
  }
}
