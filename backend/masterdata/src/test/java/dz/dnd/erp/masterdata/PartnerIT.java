package dz.dnd.erp.masterdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.masterdata.internal.partner.BankAccount;
import dz.dnd.erp.masterdata.internal.partner.LegalIds;
import dz.dnd.erp.masterdata.internal.partner.Partner;
import dz.dnd.erp.masterdata.internal.partner.PartnerAddress;
import dz.dnd.erp.masterdata.internal.partner.PartnerContact;
import dz.dnd.erp.masterdata.internal.partner.PartnerService;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class PartnerIT extends MasterdataIntegrationTest {

  @Autowired
  PartnerService partners;
  @Autowired
  PartnerDirectory directory;

  static Partner.Attributes wholesaler(String nif, String rc) {
    return new Partner.Attributes("Grossiste Viandes du Centre", "SARL", Set.of("CUSTOMER"), rc, nif,
        "000216012345678", "16012345678", "DZD", 30, new BigDecimal("5000000"), "GROS", "commercial");
  }

  @Test
  @Requirement({"EXT-0091", "EXT-0092", "EXT-0094"})
  void legalIdentifiersAreMandatoryCheckedAndUnique() {
    UUID company = newCompany();
    users.as(unique("ku-fin"), "KEY_USER_FINANCE");
    assertThatThrownBy(() -> partners.create(company, unique("C"), wholesaler(null, "16/00-0123456B19"), null, null))
        .hasMessage("PARTNER_NIF_REQUIRED");
    assertThatThrownBy(() -> partners.create(company, unique("C"), wholesaler("12345", "16/00-0123456B19"), null,
        null)).hasMessage("PARTNER_NIF_FORMAT");
    var saved = partners.create(company, unique("C"), wholesaler("000216012345678", "16/00-0123456B19"),
        List.of(new PartnerAddress("BILLING", "Zone industrielle", "Boumerdès", "Corso", "35000")),
        List.of(new PartnerContact("M. Benali", "Gérant", "+213 550 00 00 00", "contact@example.dz")));
    assertThat(saved.partner().getStatus()).isEqualTo(Partner.Status.DRAFT);
    assertThatThrownBy(() -> partners.create(company, unique("C"), wholesaler("000216012345678", "16/00-0999999B19"),
        null, null)).hasMessage("PARTNER_DUPLICATE_NIF");
    var homonym = partners.create(company, unique("C"), new Partner.Attributes("Grossiste viandes du centre SARL",
        "SARL", Set.of("CUSTOMER"), "16/00-0222222B19", "000216099999999", null, null, null, null, null, null, null),
        null, null);
    assertThat(homonym.similarNames()).as("name similarity warning").isNotEmpty();
    // Breeders (natural persons) need no RC/NIF.
    partners.create(company, unique("E"), new Partner.Attributes("Éleveur Ali", "PERSON", Set.of("BREEDER"), null,
        null, null, null, null, null, null, null, null), null, null);
  }

  @Test
  @Requirement("EXT-0092")
  void partnerValidationIsDoneByAnotherUser() {
    UUID company = newCompany();
    String creator = unique("ku-a");
    users.ensure(unique("x"));
    users.as(creator, "KEY_USER_FINANCE");
    Partner p = partners.create(company, unique("S"), new Partner.Attributes("Emballages Sahel", "SARL",
        Set.of("SUPPLIER"), "16/00-0555555B19", "000216055555555", null, null, null, 60, null, null, null),
        null, null).partner();
    assertThatThrownBy(() -> partners.validatePartner(p.getId())).hasMessage("SOD_MD_PARTNER_VALIDATION");
    users.as(unique("ku-b"), "KEY_USER_FINANCE");
    assertThat(partners.validatePartner(p.getId()).getStatus()).isEqualTo(Partner.Status.ACTIVE);
    assertThat(directory.requireUsable(p.getId(), "SUPPLIER").code()).isEqualTo(p.getCode());
    assertThatThrownBy(() -> directory.requireUsable(p.getId(), "CUSTOMER")).hasMessage("PARTNER_NOT_USABLE");
  }

  @Test
  @Requirement(value = {"TRS-013", "EXT-0093"}, partial = true)
  void ribRequiresAValidKeyAndACallBackByAnotherUser() {
    UUID company = newCompany();
    users.as(unique("ku"), "KEY_USER_FINANCE");
    Partner p = partners.create(company, unique("S"), new Partner.Attributes("Transitaire Port d'Alger", "SPA",
        Set.of("SUPPLIER"), "16/00-0777777B19", "000216077777777", null, null, null, 30, null, null, null),
        null, null).partner();
    String body = "002001230000123456";
    String rib = body + LegalIds.ribKey(body);
    String accountant = unique("comptable");
    users.as(accountant, "ACCOUNTANT");
    String wrongRib = body + ("00".equals(LegalIds.ribKey(body)) ? "01" : "00");
    assertThatThrownBy(() -> partners.addBankAccount(p.getId(), "BNA", wrongRib, null, null, "DZD"))
        .hasMessage("RIB_INVALID");
    BankAccount account = partners.addBankAccount(p.getId(), "BNA", rib, null, null, "DZD");
    assertThat(account.getStatus()).isEqualTo("PENDING_CALLBACK");
    assertThat(directory.activeBankAccount(p.getId())).isEmpty();

    users.as(unique("ku-fin"), "KEY_USER_FINANCE");
    BankAccount verified = partners.recordCallback(account.getId(), true,
        "Appel du 30/11 au 023 00 00 00 (standard), confirmé par le DAF");
    assertThat(verified.getStatus()).isEqualTo("ACTIVE");
    assertThat(directory.activeBankAccount(p.getId())).get()
        .satisfies(v -> assertThat(v.verified()).isTrue());

    users.as(accountant);
    BankAccount second = partners.addBankAccount(p.getId(), "CPA", rib, null, null, "DZD");
    users.as(unique("ku-fin2"), "KEY_USER_FINANCE", "ACCOUNTANT");
    users.as(accountant);
    assertThatThrownBy(() -> partners.recordCallback(second.getId(), true, "moi-même"))
        .as("no validate right, and same user").isInstanceOf(dz.dnd.erp.platform.api.BusinessException.class);
  }

  @org.springframework.beans.factory.annotation.Autowired
  org.springframework.jdbc.core.JdbcTemplate addressJdbc;

  @Test
  @Requirement("EXT-0095")
  void addressesAreCheckedAgainstTheReferenceListsAndABillingAddressIsRequiredAtValidation() {
    UUID company = newCompany();
    String creator = unique("ku-a");
    users.as(creator, "KEY_USER_FINANCE");
    Partner.Attributes a = new Partner.Attributes("Boucherie du Centre", "SARL", Set.of("CUSTOMER"),
        "16/00-0777777B19", "000216077777777", null, null, null, 30, null, null, null);
    assertThatThrownBy(() -> partners.create(company, unique("C"), a, List.of(new PartnerAddress("HOME",
        "Rue des Frères Bouadou", "Alger", "Bir Mourad Raïs", "16000")), null)).hasMessage("ADDRESS_KIND_INVALID");
    assertThatThrownBy(() -> partners.create(company, unique("C"), a, List.of(new PartnerAddress("BILLING", "Rue",
        "Alger", "Hydra", "16000")), null)).hasMessage("ADDRESS_LINE_REQUIRED");
    assertThatThrownBy(() -> partners.create(company, unique("C"), a, List.of(new PartnerAddress("BILLING",
        "Rue des Frères Bouadou", "Atlantis", "Hydra", "16000")), null)).hasMessage("ADDRESS_WILAYA_UNKNOWN");
    assertThatThrownBy(() -> partners.create(company, unique("C"), a, List.of(new PartnerAddress("BILLING",
        "Rue des Frères Bouadou", "Alger", "Hydra", "160")), null)).hasMessage("ADDRESS_POSTAL_CODE_FORMAT");
    // accents, case and the wilaya number are accepted
    Partner ok = partners.create(company, unique("C"), a, List.of(new PartnerAddress("BILLING",
        "Rue des Frères Bouadou", "BEJAIA", "Akbou", "06001"), new PartnerAddress("DELIVERY", "Zone d’activité Lot 12",
        "35", "Corso", null)), null).partner();
    assertThat(ok.getAddresses()).hasSize(2);

    // validation of a customer without billing address: refused when the company rule blocks it
    Partner noAddress = partners.create(company, unique("C"), new Partner.Attributes("Boucherie de l’Est", "SARL",
        Set.of("CUSTOMER"), "16/00-0888888B19", "000216088888888", null, null, null, 30, null, null, null),
        List.of(new PartnerAddress("DELIVERY", "Marché couvert, local 4", "Constantine", "El Khroub", "25100")), null)
        .partner();
    addressJdbc.update("INSERT INTO platform.control_rule (id, code, company_id, mode, description, created_at, "
        + "created_by, updated_at, updated_by) VALUES (gen_random_uuid(), 'MD_PARTNER_ADDRESS_REQUIRED', ?, 'BLOCK', "
        + "'test', now(), 'test', now(), 'test')", company);
    users.as(unique("ku-b"), "KEY_USER_FINANCE");
    assertThatThrownBy(() -> partners.validatePartner(noAddress.getId())).hasMessage("MD_PARTNER_ADDRESS_REQUIRED");
    assertThat(partners.validatePartner(ok.getId()).getStatus()).isEqualTo(Partner.Status.ACTIVE);
    // corrected by an update (traced), then validated
    users.as(creator, "KEY_USER_FINANCE");
    partners.update(noAddress.getId(), new Partner.Attributes("Boucherie de l’Est", "SARL", Set.of("CUSTOMER"),
        "16/00-0888888B19", "000216088888888", null, null, null, 30, null, null, null), List.of(new PartnerAddress(
        "BILLING", "Cité 500 logements, bloc B", "Constantine", "El Khroub", "25100")), null);
    users.as(unique("ku-b"), "KEY_USER_FINANCE");
    assertThat(partners.validatePartner(noAddress.getId()).getStatus()).isEqualTo(Partner.Status.ACTIVE);
  }
}
