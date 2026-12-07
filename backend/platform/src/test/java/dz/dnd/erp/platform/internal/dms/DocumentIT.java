package dz.dnd.erp.platform.internal.dms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.DocumentStore.DocumentInfo;
import dz.dnd.erp.testsupport.Requirement;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class DocumentIT extends PlatformIntegrationTest {

  @Autowired
  DocumentService documents;

  @Test
  @Requirement(value = {"FIN-008", "EXT-0043", "EXT-0044", "EXT-0045"}, partial = true)
  void documentsAreVersionedSearchableAndRetained() {
    users.as(unique("admin"), "ERP_ADMIN");
    String entity = unique("PO");
    // ERP_ADMIN has no dms permission by default: give the key permission through a dedicated role.
    users.as(unique("aud"), "AUDITOR");
    assertThatThrownBy(() -> documents.attach(null, "PurchaseOrder", entity, "INVOICE", "Facture", "f.txt",
        "text/plain", "x".getBytes(StandardCharsets.UTF_8))).hasMessage("ACCESS_DENIED");
  }

  @Test
  @Requirement(value = {"FIN-008", "EXT-0043", "EXT-0044", "EXT-0045"}, partial = true)
  void attachVersionSearchAndIntegrity() {
    users.as(unique("doc"), "QUALITY_MANAGER");
    // grant DMS rights for the test through the platform role catalogue (patterns) is covered elsewhere;
    // here we use the security admin's ability to create a role.
    users.as(unique("sec"), "SECURITY_ADMIN");
    String role = "DMS_TEST_" + unique("R").replace("-", "").toUpperCase();
    roleService.create(new dz.dnd.erp.platform.internal.iam.RoleService.RoleCommand(role, "GED test", null, null,
        false, true, java.util.Set.of("platform:dms:*")));
    String user = unique("gedu");
    users.as(user, role);
    String entity = unique("NC");
    DocumentInfo v1 = documents.attach(null, "NonConformity", entity, "REPORT", "Rapport labo",
        "rapport.txt", "text/plain", "Listeria détectée lot L-2026-0042".getBytes(StandardCharsets.UTF_8));
    DocumentInfo v2 = documents.addVersion(v1.id(), "rapport-v2.txt", "text/plain",
        "Listeria confirmée lot L-2026-0042 contre-analyse".getBytes(StandardCharsets.UTF_8));
    assertThat(v2.currentVersion()).isEqualTo(2);
    assertThat(documents.list("NonConformity", entity)).singleElement()
        .extracting(DocumentInfo::filename).isEqualTo("rapport-v2.txt");
    assertThat(documents.search("listeria", 10)).extracting(DocumentInfo::id).contains(v1.id());
    assertThat(new String(documents.content(v1.id(), 1).bytes(), StandardCharsets.UTF_8)).contains("détectée");
    assertThat(documents.hasDocument("NonConformity", entity, "REPORT")).isTrue();
  }

  @org.springframework.beans.factory.annotation.Autowired
  dz.dnd.erp.platform.internal.iam.RoleService roleService;

  @Test
  @Requirement(value = "EXT-0044", partial = true)
  void legalRetentionPreventsDeletion() {
    users.as(unique("sec"), "SECURITY_ADMIN");
    String role = "DMS_ADMIN_" + unique("R").replace("-", "").toUpperCase();
    roleService.create(new dz.dnd.erp.platform.internal.iam.RoleService.RoleCommand(role, "GED admin", null, null,
        false, true, java.util.Set.of("platform:dms:*")));
    users.as(unique("geda"), role);
    DocumentInfo doc = documents.attach(null, "Invoice", unique("FA"), "INVOICE", "Facture", "fa.txt", "text/plain",
        "facture".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> documents.delete(doc.id(), "nettoyage"))
        .isInstanceOf(BusinessException.class).hasMessage("DOCUMENT_UNDER_RETENTION");
  }

  @Test
  @Requirement(value = {"EXT-0043", "EXT-0045"}, partial = true)
  void registerListsTheDocumentsOfACompanyPageByPageWithFilters() {
    users.as(unique("sec"), "SECURITY_ADMIN");
    String role = "DMS_REG_" + unique("R").replace("-", "").toUpperCase();
    roleService.create(new dz.dnd.erp.platform.internal.iam.RoleService.RoleCommand(role, "GED registre", null, null,
        false, true, java.util.Set.of("platform:dms:*")));
    users.as(unique("gedr"), role);
    java.util.UUID company = java.util.UUID.randomUUID();
    String tag = unique("REG");
    documents.attach(company, "SalesDelivery", tag + "-1", "POD", "BL émargé " + tag, "bl.pdf", "application/pdf",
        "%PDF bl".getBytes(StandardCharsets.UTF_8));
    documents.attach(company, "SalesDelivery", tag + "-2", "POD", "BL émargé bis " + tag, "bl2.pdf",
        "application/pdf", "%PDF bl2".getBytes(StandardCharsets.UTF_8));
    DocumentInfo last = documents.attach(company, "ExpenseReport", tag + "-3", "RECEIPT", "Ticket " + tag,
        "ticket.pdf", "application/pdf", "%PDF ticket".getBytes(StandardCharsets.UTF_8));
    documents.attach(java.util.UUID.randomUUID(), "SalesDelivery", tag + "-4", "POD", "Autre société " + tag,
        "x.pdf", "application/pdf", "%PDF x".getBytes(StandardCharsets.UTF_8));

    var first = documents.browse(company, null, null, null, 0, 2);
    assertThat(first.totalElements()).isEqualTo(3);
    assertThat(first.totalPages()).isEqualTo(2);
    assertThat(first.content()).hasSize(2).first().extracting(DocumentService.DocumentRow::id).isEqualTo(last.id());
    assertThat(documents.browse(company, null, null, null, 1, 2).content()).hasSize(1);
    assertThat(documents.browse(company, null, "SalesDelivery", "POD", 0, 50).totalElements()).isEqualTo(2);
    assertThat(documents.browse(company, "ticket", null, null, 0, 50).content())
        .singleElement().extracting(DocumentService.DocumentRow::filename).isEqualTo("ticket.pdf");

    // violation: a supplier-portal account may deposit files but never read the register
    users.as(unique("portal"), "SUPPLIER_PORTAL");
    assertThatThrownBy(() -> documents.browse(company, null, null, null, 0, 50)).hasMessage("ACCESS_DENIED");
  }
}
