package dz.dnd.erp.masterdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.masterdata.internal.logistics.LogisticsService;
import dz.dnd.erp.masterdata.internal.logistics.StorageZone;
import dz.dnd.erp.masterdata.internal.logistics.Warehouse;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.platform.internal.organization.Site;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

class LogisticsIT extends MasterdataIntegrationTest {

  @Autowired
  LogisticsService logistics;
  @Autowired
  LogisticsDirectory directory;

  @Test
  @Requirement({"STK-050", "STK-051", "EXT-0148", "EXT-0149"})
  void coldStoresQuarantineAndAddressedLocations() {
    UUID company = newCompany();
    users.as(unique("admin"), "ERP_ADMIN");
    Site corso = organization.createSite(company, new OrganizationService.SiteCommand("CORSO", "Corso", "PLANT",
        "Boumerdès", "Corso", null, true));
    users.as(unique("ku-wh"), "KEY_USER_WAREHOUSE");
    Warehouse central = logistics.createWarehouse(corso.getId(), "CORSO-PF", "Entrepôt produits finis", "CENTRAL");
    for (int room = 1; room <= 14; room++) {
      boolean negative = room > 8;
      StorageZone zone = logistics.createZone(central.getId(), "CF" + room, "Chambre froide " + room, "STORAGE",
          negative ? "FROZEN" : "FRESH", negative ? new BigDecimal("-25") : BigDecimal.ZERO,
          negative ? new BigDecimal("-18") : new BigDecimal("4"), room);
      for (int bay = 1; bay <= 3; bay++) {
        logistics.createLocation(zone.getId(), "CF" + room + "-A01-" + bay, "A01", String.valueOf(bay), "1", 4,
            new BigDecimal("4000"), null);
      }
    }
    StorageZone quarantine = logistics.createZone(central.getId(), "QUAR", "Quarantaine", "QUARANTINE", "FRESH",
        BigDecimal.ZERO, new BigDecimal("4"), null);
    logistics.createLocation(quarantine.getId(), "QUAR-01", null, null, null, 10, null, null);
    StorageZone isolation = logistics.createZone(central.getId(), "NC", "Isolement NC", "NC_ISOLATION", "FRESH",
        BigDecimal.ZERO, new BigDecimal("4"), null);
    logistics.createLocation(isolation.getId(), "NC-01", null, null, null, 4, null, null);

    assertThat(logistics.zones(central.getId())).hasSize(16);
    assertThat(logistics.locations(central.getId(), PageRequest.of(0, 100)).getTotalElements()).isEqualTo(44);
    assertThat(directory.locationsOfKind(central.getId(), "QUARANTINE")).singleElement()
        .satisfies(l -> assertThat(l.siteId()).isEqualTo(corso.getId()));
    assertThatThrownBy(() -> logistics.createZone(central.getId(), "BAD", "x", "STORAGE", "FRESH",
        new BigDecimal("5"), new BigDecimal("1"), null)).hasMessage("ZONE_TEMPERATURE_RANGE_INVALID");
  }
}
