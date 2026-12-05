package dz.dnd.erp;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** The fictitious INALCA demonstration data set applies cleanly on top of every module schema. */
@SpringBootTest(properties = "erp.seed.locations=classpath:seed")
@Import(PostgresTestConfiguration.class)
class DemoSeedIT {

  @Autowired
  JdbcTemplate jdbc;

  private long count(String sql) {
    return jdbc.queryForObject(sql, Long.class);
  }

  @Test
  @Requirement(value = {"STK-050", "STK-051"}, partial = true)
  void demoCompanyWithFourteenColdRoomsShopsItemsAndPartners() {
    assertThat(count("SELECT count(*) FROM platform.site WHERE kind = 'SHOP'")).isEqualTo(3);
    assertThat(count("SELECT count(*) FROM masterdata.storage_zone WHERE cold_room_number IS NOT NULL")).isEqualTo(14);
    assertThat(count("SELECT count(*) FROM masterdata.storage_zone WHERE kind = 'QUARANTINE'")).isEqualTo(1);
    assertThat(count("SELECT count(*) FROM masterdata.location")).isGreaterThan(800);
    assertThat(count("SELECT count(*) FROM masterdata.item WHERE status = 'ACTIVE'")).isEqualTo(19);
    assertThat(count("SELECT count(*) FROM masterdata.partner WHERE status = 'ACTIVE'")).isEqualTo(7);
    assertThat(count("SELECT count(*) FROM platform.workflow_step")).isGreaterThanOrEqualTo(3);
  }

  @Test
  @Requirement(value = {"VEN-031", "VEN-032"}, partial = true)
  void salesDemoHasAnActivePriceListAGridARegisterAFleetAndAPortalAccount() {
    assertThat(count("SELECT count(*) FROM sales.price WHERE price_list_id IN (SELECT id FROM sales.price_list WHERE "
        + "status = 'ACTIVE')")).isEqualTo(11);
    assertThat(count("SELECT count(*) FROM sales.discount_rule")).isEqualTo(2);
    assertThat(count("SELECT count(*) FROM pos.register")).isEqualTo(1);
    assertThat(count("SELECT count(*) FROM logistics.vehicle WHERE refrigerated")).isEqualTo(1);
    assertThat(count("SELECT count(*) FROM customerportal.portal_account")).isEqualTo(1);
  }

  @Test
  @Requirement(value = {"PRO-084", "PRO-085"}, partial = true)
  void productionDemoHasAValidatedCuttingBomWithItsRoutingAndAPen() {
    assertThat(count("SELECT count(*) FROM production.bom_line WHERE bom_id IN (SELECT id FROM production.bom WHERE "
        + "status = 'ACTIVE')")).isEqualTo(4);
    assertThat(count("SELECT count(*) FROM production.bom_operation")).isEqualTo(1);
    assertThat(count("SELECT count(*) FROM livestock.pen")).isEqualTo(1);
  }

  @Test
  void qualityDemoHasCalibratedInstrumentsAnActivePlanACcpASensorAndAScale() {
    assertThat(count("SELECT count(*) FROM quality.instrument")).isEqualTo(2);
    assertThat(count("SELECT count(*) FROM quality.plan_characteristic WHERE plan_id IN (SELECT id FROM "
        + "quality.control_plan WHERE status = 'ACTIVE')")).isEqualTo(3);
    assertThat(count("SELECT count(*) FROM quality.haccp_ccp WHERE status = 'ACTIVE'")).isEqualTo(1);
    assertThat(count("SELECT count(*) FROM coldchain.sensor_location")).isEqualTo(60);
    assertThat(count("SELECT count(*) FROM production.scale")).isEqualTo(1);
  }

  @Test
  void maintenanceDemoHasAnEquipmentTreePlansAndASparePart() {
    assertThat(count("SELECT count(*) FROM maintenance.equipment")).isEqualTo(5);
    assertThat(count("SELECT count(*) FROM maintenance.preventive_plan")).isEqualTo(2);
    assertThat(count("SELECT count(*) FROM maintenance.spare_part")).isEqualTo(1);
  }

  @Test
  void hrDemoHasAnOrganisationActiveEmployeesLinkedToDemoAccountsAndSkills() {
    assertThat(count("SELECT count(*) FROM hr.org_unit")).isEqualTo(3);
    assertThat(count("SELECT count(*) FROM hr.employee WHERE status = 'ACTIVE' AND username IS NOT NULL"))
        .isEqualTo(3);
    assertThat(count("SELECT count(*) FROM hr.position_skill")).isEqualTo(2);
  }

  @Test
  void financeDemoHasAVerifiedSupplierRibABankAccountAndTwoSignatories() {
    assertThat(count("SELECT count(*) FROM masterdata.partner_bank_account WHERE status = 'ACTIVE' "
        + "AND callback_at IS NOT NULL")).isEqualTo(1);
    assertThat(count("SELECT count(*) FROM treasury.bank_account")).isEqualTo(1);
    assertThat(count("SELECT count(DISTINCT username) FROM treasury.signatory_mandate")).isEqualTo(2);
  }

  @Test
  void purchasingDemoHasAnApprovedBudgetAndASupplierPortalAccount() {
    assertThat(count("SELECT count(*) FROM budget.budget_version WHERE reference")).isEqualTo(1);
    assertThat(count("SELECT count(*) FROM budget.budget_line")).isEqualTo(72);
    assertThat(count("SELECT count(*) FROM supplierportal.portal_account WHERE active")).isEqualTo(1);
  }
}
