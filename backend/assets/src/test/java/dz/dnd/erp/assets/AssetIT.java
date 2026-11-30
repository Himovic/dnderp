package dz.dnd.erp.assets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.assets.internal.AssetService;
import dz.dnd.erp.assets.internal.AssetService.AssetCommand;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.finance.internal.ledger.FinanceSetupService;
import dz.dnd.erp.masterdata.internal.partner.Partner;
import dz.dnd.erp.masterdata.internal.partner.PartnerService;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import dz.dnd.erp.testsupport.TestUsers;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootTest(classes = AssetsTestApplication.class)
@Import({PostgresTestConfiguration.class, TestUsers.class})
@EntityScan("dz.dnd.erp")
@EnableJpaRepositories("dz.dnd.erp")
class AssetIT {

  static final LocalDate START = LocalDate.of(2026, 1, 1);
  static final LocalDate YEAR_END = LocalDate.of(2026, 12, 31);

  @Autowired
  TestUsers users;
  @Autowired
  OrganizationService organization;
  @Autowired
  FinanceSetupService setup;
  @Autowired
  PartnerService partners;
  @Autowired
  Ledger ledger;
  @Autowired
  AssetService assets;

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
    users.clear();
    return company;
  }

  UUID partner(UUID company, String role) {
    users.as(unique("ku-fin"), "KEY_USER_FINANCE");
    String n = String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L));
    String digits = ("000000000000000" + n).substring(n.length());
    Partner p = partners.create(company, unique("T"), new Partner.Attributes("Tiers " + n, "SARL", Set.of(role),
        "16/00-" + digits.substring(8) + "B19", digits, null, null, null, 30, null, null, null), null, null).partner();
    users.clear();
    return p.getId();
  }

  AssetCommand coldRoom(String code, UUID supplier) {
    return new AssetCommand(code, "Chambre froide négative CF-07", "COLD_ROOMS", null, "Bâtiment B — CF-07", "PROD",
        "BC-" + code, LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 16), new BigDecimal("180000.00"), null, "LINEAR",
        60, null, supplier, "FA-IMMO-1");
  }

  @Test
  @Requirement({"FIN-011", "EXT-0034", "EXT-0035", "EXT-0036"})
  void assetIsCommissionedDepreciatedTransferredAndDisposed() {
    UUID company = newCompany();
    UUID supplier = partner(company, "SUPPLIER");
    UUID buyer = partner(company, "CUSTOMER");
    String creator = unique("acc-a");
    users.as(creator, "ACCOUNTANT");
    UUID id = assets.create(company, coldRoom(unique("IMM"), supplier));
    assertThatThrownBy(() -> assets.activate(id, new BigDecimal("34200.00"))).hasMessage("SOD_ASSET_VALIDATION");

    String validator = unique("acc-b");
    users.as(validator, "ACCOUNTANT");
    Map<String, Object> active = assets.activate(id, new BigDecimal("34200.00"));
    assertThat(active.get("status")).isEqualTo("ACTIVE");
    assertThat(ledger.balance(company, "215", START, YEAR_END)).isEqualByComparingTo("180000.00");
    assertThat(ledger.partnerBalance(company, supplier, "SUPPLIER", YEAR_END)).isEqualByComparingTo("-214200.00");

    LocalDate march = LocalDate.of(2026, 3, 31);
    assertThat(assets.check(company, LocalDate.of(2026, 3, 1), march).passed()).isFalse();
    assertThat(assets.runDepreciation(company, march)).isEqualTo(1);
    assertThat(assets.runDepreciation(company, march)).as("idempotent").isZero();
    assertThat(assets.check(company, LocalDate.of(2026, 3, 1), march).passed()).isTrue();
    // 3000/month: January prorata 16/31 → 1548.39, then 3000 + 3000
    assertThat(ledger.balance(company, "2815", START, march)).isEqualByComparingTo("-7548.39");
    assertThat(ledger.analyticBalance(company, "681", "CC", "PROD", START, march)).isEqualByComparingTo("7548.39");

    assets.transfer(id, null, "Plateforme Blida — CF-02", "PROD", LocalDate.of(2026, 4, 2));

    assets.requestDisposal(id, LocalDate.of(2026, 6, 15), new BigDecimal("150000.00"), buyer,
        "Cession à la filiale après restructuration du site");
    assertThatThrownBy(() -> assets.validateDisposal(id)).hasMessage("SOD_ASSET_DISPOSAL");
    users.as(unique("dg"), "EXECUTIVE");
    Map<String, Object> result = assets.validateDisposal(id);
    // April + May 3000 each, June prorata 15/30 → 1500
    assertThat((BigDecimal) result.get("accumulated")).isEqualByComparingTo("15048.39");
    assertThat((BigDecimal) result.get("netBookValue")).isEqualByComparingTo("164951.61");
    assertThat((BigDecimal) result.get("gainOrLoss")).isEqualByComparingTo("-14951.61");
    assertThat(ledger.balance(company, "215", START, YEAR_END)).isEqualByComparingTo("0");
    assertThat(ledger.balance(company, "2815", START, YEAR_END)).isEqualByComparingTo("0");
    assertThat(ledger.balance(company, "752", START, YEAR_END)).isEqualByComparingTo("-150000.00");
    assertThat(assets.asset(id).get("status")).isEqualTo("DISPOSED");
    users.as(validator);
    assertThatThrownBy(() -> assets.transfer(id, null, "x", null, LocalDate.of(2026, 7, 1)))
        .hasMessage("ASSET_STATUS_INVALID");
  }

  @Test
  @Requirement(value = "EXT-0035", partial = true)
  void physicalInventoryListsMissingAndMovedAssets() {
    UUID company = newCompany();
    users.as(unique("acc-a"), "ACCOUNTANT");
    String c1 = unique("IMM");
    String c2 = unique("IMM");
    UUID a1 = assets.create(company, coldRoom(c1, null));
    UUID a2 = assets.create(company, coldRoom(c2, null));
    users.as(unique("acc-b"), "ACCOUNTANT");
    assets.activate(a1, null);
    assets.activate(a2, null);
    UUID campaign = assets.openCampaign(company, "Inventaire annuel 2026", null);
    assertThat(assets.scan(campaign, "BC-" + c1, "Bâtiment C — quai 3").get("code")).isEqualTo(c1);
    assertThatThrownBy(() -> assets.scan(campaign, "INCONNU", null)).hasMessage("ASSET_UNKNOWN_LABEL");
    Map<String, Object> report = assets.closeCampaign(campaign);
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> missing = (List<Map<String, Object>>) report.get("missing");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> moved = (List<Map<String, Object>>) report.get("moved");
    assertThat(missing).extracting(m -> m.get("code")).containsExactly(c2);
    assertThat(moved).extracting(m -> m.get("code")).containsExactly(c1);
    assertThatThrownBy(() -> assets.scan(campaign, c2, null)).hasMessage("ASSET_CAMPAIGN_CLOSED");
  }
}
