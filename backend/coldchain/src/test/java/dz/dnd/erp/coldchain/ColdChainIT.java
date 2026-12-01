package dz.dnd.erp.coldchain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.coldchain.internal.ColdChainService;
import dz.dnd.erp.inventory.InventoryIntegrationTest;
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

class ColdChainIT extends InventoryIntegrationTest {

  @Autowired
  ColdChainService cold;

  private UUID storedLot(UUID carcass, String number) {
    UUID lot = receiveCarcasses(carcass, supplier(site.company(), "Abattoir"), number, 2, "560",
        LocalDate.now().plusDays(8), true);
    users.as(actors.storekeeper());
    inventory.relocate(site.company(), carcass, lot, site.loc("QUAR-01"), site.loc("CF01-01"), new BigDecimal("2"),
        new BigDecimal("560"));
    users.clear();
    return lot;
  }

  private UUID sensor(String... locations) {
    users.as(unique("ku-qa"), "KEY_USER_QUALITY");
    return cold.addSensor(site.company(), new ColdChainService.SensorCommand(unique("TS"), "Chambre froide 1", "ROOM",
        new BigDecimal("0"), new BigDecimal("4"), 5, List.of(locations)));
  }

  @Test
  @Requirement(value = {"QUA-108", "STK-055", "EXT-0259", "EXT-0260", "EXT-0261"}, partial = true)
  void confirmedExcursionBlocksTheStoredLotsOpensANonConformityAndIsAcknowledgedByQuality() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID lot = storedLot(carcass, unique("CF"));
    UUID sensor = sensor("CF01-01", "CF01-02");
    Instant t0 = Instant.now().minus(Duration.ofMinutes(45));
    users.as(actors.storekeeper());
    cold.record(sensor, new BigDecimal("2.5"), t0.minus(Duration.ofMinutes(5)));
    cold.record(sensor, new BigDecimal("6.8"), t0);
    Map<String, Object> s = cold.record(sensor, new BigDecimal("7.4"), t0.plus(Duration.ofMinutes(20)));
    @SuppressWarnings("unchecked")
    Map<String, Object> open = (Map<String, Object>) s.get("open_excursion");
    assertThat(open.get("status")).as("within the 30 min tolerance").isEqualTo("OPEN");
    assertThat(stock.lot(lot).orElseThrow().status()).isEqualTo("AVAILABLE");
    s = cold.record(sensor, new BigDecimal("8.1"), t0.plus(Duration.ofMinutes(35)));
    @SuppressWarnings("unchecked")
    Map<String, Object> confirmed = (Map<String, Object>) s.get("open_excursion");
    UUID excursion = (UUID) confirmed.get("id");
    assertThat(confirmed.get("status")).isEqualTo("CONFIRMED");
    assertThat((BigDecimal) confirmed.get("peak_value")).isEqualByComparingTo("8.1");
    // the stored lot is blocked and a non-conformity opened for quality
    assertThat(stock.lot(lot).orElseThrow().status()).isEqualTo("BLOCKED");
    assertThat(jdbc.queryForObject("SELECT source FROM quality.nonconformity WHERE id = ?", String.class,
        confirmed.get("nonconformity_id"))).isEqualTo("COLDCHAIN");
    // logistics cannot acknowledge; quality cannot while it is still going on
    assertThatThrownBy(() -> cold.acknowledge(excursion, "PRODUCT_SAFE", "Température revenue en 40 minutes"))
        .hasMessage("ACCESS_DENIED");
    String rq = unique("rq");
    users.as(rq, "QUALITY_MANAGER");
    assertThatThrownBy(() -> cold.acknowledge(excursion, "PRODUCT_SAFE", "Température revenue en 40 minutes"))
        .hasMessage("COLD_EXCURSION_STILL_OPEN");
    users.as(actors.storekeeper());
    cold.record(sensor, new BigDecimal("3.2"), t0.plus(Duration.ofMinutes(40)));
    users.as(rq, "QUALITY_MANAGER");
    assertThatThrownBy(() -> cold.acknowledge(excursion, "PRODUCT_SAFE", "ok")).hasMessage("REASON_REQUIRED");
    Map<String, Object> ack = cold.acknowledge(excursion, "PRODUCT_SAFE",
        "Température à cœur des carcasses contrôlée à 3 °C : produit sain");
    assertThat(ack.get("status")).isEqualTo("ACKNOWLEDGED");
    assertThat(ack.get("lots")).asList().hasSize(1);
    // the lots are then released through the normal double validation
    assertThat(cold.daily(sensor, null, null)).isNotEmpty();
  }

  @Test
  @Requirement(value = {"QUA-108"}, partial = true)
  void shortExcursionClosesByItselfAndAutoBlockCanBeTurnedOffPerCompany() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID lot = storedLot(carcass, unique("CF"));
    UUID sensor = sensor("CF01-01");
    Instant t0 = Instant.now().minus(Duration.ofMinutes(90));
    users.as(actors.storekeeper());
    cold.record(sensor, new BigDecimal("5.5"), t0);
    Map<String, Object> s = cold.record(sensor, new BigDecimal("3.5"), t0.plus(Duration.ofMinutes(10)));
    assertThat(s.get("open_excursion")).isNull();
    assertThat(jdbc.queryForObject("SELECT status FROM coldchain.excursion WHERE sensor_id = ?", String.class, sensor))
        .isEqualTo("SHORT");
    // alert only: the excursion is confirmed and quality alerted, but the lots stay available
    jdbc.update("INSERT INTO platform.control_rule (id, code, company_id, mode, description, created_at, created_by, "
        + "updated_at, updated_by) VALUES (gen_random_uuid(), 'COLD_EXCURSION_AUTO_BLOCK', ?, 'OFF', 'test', now(), "
        + "'test', now(), 'test')", site.company());
    cold.record(sensor, new BigDecimal("9"), t0.plus(Duration.ofMinutes(20)));
    s = cold.record(sensor, new BigDecimal("9.5"), t0.plus(Duration.ofMinutes(60)));
    @SuppressWarnings("unchecked")
    Map<String, Object> e = (Map<String, Object>) s.get("open_excursion");
    assertThat(e.get("status")).isEqualTo("CONFIRMED");
    assertThat(stock.lot(lot).orElseThrow().status()).isEqualTo("AVAILABLE");
  }
}
