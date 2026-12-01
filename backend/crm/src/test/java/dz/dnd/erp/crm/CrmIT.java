package dz.dnd.erp.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.crm.internal.CrmService;
import dz.dnd.erp.sales.SalesIntegrationTest;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CrmIT extends SalesIntegrationTest {

  @Autowired
  CrmService crm;

  @Test
  @Requirement({"SCE-012", "EXT-0091", "EXT-0092", "EXT-0093"})
  void opportunityIsQualifiedWorkedAndConvertedIntoACustomerValidatedByTheDataOwner() {
    newSalesSite();
    users.as(rep, "SALES_REP");
    UUID id = crm.create(site.company(), new CrmService.OpportunityCommand("Fourniture hebdomadaire restaurants",
        "Chaîne Grill Est (démo)", "M. Haddad", "achats@grill-est.example", "0550000000", "SALON",
        new BigDecimal("2400000"), LocalDate.now().plusMonths(1)));
    assertThat(crm.get(id).get("probability")).isEqualTo(10);
    // qualification needs notes
    assertThatThrownBy(() -> crm.moveTo(id, "QUALIFIED", null)).hasMessage("CRM_QUALIFICATION_REQUIRED");
    crm.moveTo(id, "QUALIFIED", "Besoin 400 kg/semaine, budget validé, décideur rencontré");
    crm.planActivity(id, new CrmService.ActivityCommand("VISIT", "Dégustation en cuisine centrale",
        Instant.now().plus(2, ChronoUnit.DAYS)));
    assertThat(crm.myActivities()).extracting(a -> a.get("subject")).contains("Dégustation en cuisine centrale");
    // conversion only from proposal / negotiation
    String code = unique("CLI");
    assertThatThrownBy(() -> crm.convert(id, new CrmService.Conversion(code, null, "SARL", "16/00-1234567B19",
        "000016123456789", null, 30, "GROS"))).hasMessage("CRM_CONVERSION_STAGE");
    crm.moveTo(id, "PROPOSAL", "Offre tarifaire envoyée");
    Map<String, Object> won = crm.convert(id, new CrmService.Conversion(code, null, "SARL", "16/00-1234567B19",
        "000016123456789", null, 30, "GROS"));
    assertThat(won.get("stage")).isEqualTo("WON");
    assertThat(won.get("partner_code")).isEqualTo(code);
    assertThat(won.get("partner_status")).as("the customer waits for its data owner").isEqualTo("DRAFT");
    assertThatThrownBy(() -> crm.moveTo(id, "LOST", "Perdu finalement")).hasMessage("CRM_OPPORTUNITY_CLOSED");
    List<Map<String, Object>> pipeline = crm.pipeline(site.company());
    assertThat(pipeline).anySatisfy(p -> {
      assertThat(p.get("stage")).isEqualTo("WON");
      assertThat((BigDecimal) p.get("weighted")).isEqualByComparingTo("2400000");
    });
    assertThat((List<?>) crm.get(id).get("history")).hasSize(4);
  }
}
