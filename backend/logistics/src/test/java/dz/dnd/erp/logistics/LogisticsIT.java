package dz.dnd.erp.logistics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.logistics.internal.TripService;
import dz.dnd.erp.sales.SalesIntegrationTest;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class LogisticsIT extends SalesIntegrationTest {

  @Autowired
  TripService trips;

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> stops(Map<String, Object> trip) {
    return (List<Map<String, Object>>) trip.get("stops");
  }

  @Test
  @Requirement({"EXT-0430", "EXT-0431", "EXT-0432", "VEN-034"})
  void tripDeliversWithProofAndAColdChainBreakBlocksClosingUntilQualityAcknowledges() {
    newSalesSite();
    UUID customer = customer("5000000");
    UUID order = order(customer, "2", null);
    salesOrders.submit(order);
    shipOrder(order);
    UUID delivery = jdbc.queryForObject("SELECT id FROM sales.delivery WHERE order_id = ?", UUID.class, order);

    users.as(unique("ku-wh"), "KEY_USER_WAREHOUSE");
    UUID vehicle = trips.addVehicle(site.company(), new TripService.VehicleCommand(unique("V"), "12345-116-16",
        new BigDecimal("3500"), true, BigDecimal.ZERO, new BigDecimal("4"), new BigDecimal("45")));
    UUID driver = trips.addDriver(site.company(), new TripService.DriverCommand(unique("D"), "Ali Chauffeur", "B-123",
        null, null));
    assertThat(trips.toRoute(site.company())).extracting(d -> d.id()).contains(delivery);
    UUID trip = trips.plan(site.company(), new TripService.TripCommand(LocalDate.now(), vehicle, driver,
        List.of(delivery)));
    assertThat(trips.toRoute(site.company())).extracting(d -> d.id()).doesNotContain(delivery);
    trips.depart(trip);
    trips.recordTemperature(trip, new BigDecimal("3.5"));
    trips.recordTemperature(trip, new BigDecimal("7.2"));

    UUID stop = (UUID) stops(trips.get(trip)).get(0).get("id");
    users.as(actors.storekeeper(), "STOREKEEPER");
    trips.deliverStop(stop, "M. Client", "RAS", "bl.pdf", "application/pdf",
        "%PDF-1.4 signed".getBytes(StandardCharsets.UTF_8));
    assertThat(jdbc.queryForObject("SELECT status FROM sales.delivery WHERE id = ?", String.class, delivery))
        .as("the proof of delivery is on the sales delivery note").isEqualTo("DELIVERED");

    users.as(unique("lead"), "WAREHOUSE_TEAM_LEAD");
    assertThatThrownBy(() -> trips.close(trip, new BigDecimal("84"))).hasMessage("LOG_TEMPERATURE_EXCURSION");
    assertThatThrownBy(() -> trips.acknowledgeExcursion(trip, "Porte restée ouverte au déchargement"))
        .as("logistics cannot acknowledge its own excursion").hasMessage("ACCESS_DENIED");
    users.as(unique("rq"), "QUALITY_MANAGER");
    trips.acknowledgeExcursion(trip, "Excursion courte (12 min), produits contrôlés à cœur conformes");
    users.as(unique("lead"), "WAREHOUSE_TEAM_LEAD");
    Map<String, Object> closed = trips.close(trip, new BigDecimal("84"));
    assertThat(closed.get("status")).isEqualTo("CLOSED");
    assertThat((BigDecimal) closed.get("cost")).isEqualByComparingTo("3780");
  }
}
