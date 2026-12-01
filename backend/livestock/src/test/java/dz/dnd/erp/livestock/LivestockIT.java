package dz.dnd.erp.livestock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.livestock.internal.LivestockService;
import dz.dnd.erp.livestock.internal.LivestockService.AnimalEntry;
import dz.dnd.erp.sales.SalesIntegrationTest;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class LivestockIT extends SalesIntegrationTest {

  @Autowired
  LivestockService livestock;

  private UUID animalId(String tag) {
    return jdbc.queryForObject("SELECT id FROM livestock.animal WHERE tag = ?", UUID.class, tag);
  }

  @Test
  @Requirement(value = {"PRO-093", "STK-052", "D03"}, partial = true)
  void animalsArePurchasedInspectedSlaughteredIntoATraceableCarcassLotOrSoldAlive() {
    newSalesSite();
    UUID carcass = carcass(site.company());
    UUID supplier = supplier(site.company(), "Maquignon");
    UUID customer = customer("5000000");
    String p = unique("DZ");
    users.as(unique("ku-prod"), "KEY_USER_PRODUCTION");
    UUID pen = livestock.addPen(site.company(), unique("P"), "Parc d’attente 1", 10);
    users.as(actors.buyer());
    assertThatThrownBy(() -> livestock.purchase(site.company(), new LivestockService.PurchaseCommand(supplier, null,
        new BigDecimal("600"), " ", "Wilaya de Sétif", pen, List.of(new AnimalEntry(p + "-0", "BOVINE", "M", "Locale",
            new BigDecimal("450")))))).hasMessage("LIV_HEALTH_CERTIFICATE_REQUIRED");
    livestock.purchase(site.company(), new LivestockService.PurchaseCommand(supplier, LocalDate.now(),
        new BigDecimal("600"), "CS-2026-118", "Wilaya de Sétif", pen, List.of(
            new AnimalEntry(p + "-1", "BOVINE", "M", "Locale", new BigDecimal("450")),
            new AnimalEntry(p + "-2", "BOVINE", "M", "Locale", new BigDecimal("480")),
            new AnimalEntry(p + "-3", "BOVINE", "F", "Locale", new BigDecimal("500")),
            new AnimalEntry(p + "-4", "BOVINE", "M", "Locale", new BigDecimal("520")))));
    assertThat(books(site.company(), "37")).isEqualByComparingTo("1170000");
    assertThatThrownBy(() -> livestock.purchase(site.company(), new LivestockService.PurchaseCommand(supplier, null,
        new BigDecimal("600"), "CS-2", null, pen, List.of(new AnimalEntry(p + "-1", "BOVINE", "M", null,
            new BigDecimal("400")))))).hasMessage("LIV_TAG_DUPLICATE");

    // ante-mortem inspection by quality: two fit, one unfit
    users.as(unique("vet"), "QUALITY_MANAGER");
    livestock.inspect(animalId(p + "-1"), "FIT", "RAS", null);
    livestock.inspect(animalId(p + "-2"), "FIT", "RAS", null);
    livestock.inspect(animalId(p + "-3"), "UNFIT", "Boiterie, fièvre", null);
    users.as(unique("lead"), "PRODUCTION_LEAD");
    livestock.weigh(animalId(p + "-1"), new BigDecimal("455"));
    assertThatThrownBy(() -> livestock.slaughter(site.company(), carcass, List.of(
        new LivestockService.SlaughterLine(animalId(p + "-2"), new BigDecimal("270")),
        new LivestockService.SlaughterLine(animalId(p + "-3"), new BigDecimal("280"))))).hasMessage(
            "LIV_ANTE_MORTEM_REQUIRED");
    Map<String, Object> batch = livestock.slaughter(site.company(), carcass, List.of(
        new LivestockService.SlaughterLine(animalId(p + "-1"), new BigDecimal("255")),
        new LivestockService.SlaughterLine(animalId(p + "-2"), new BigDecimal("270"))));
    assertThat((BigDecimal) batch.get("yield_pct")).isEqualByComparingTo("56.150");
    UUID lot = (UUID) batch.get("lot_id");
    assertThat(stock.lot(lot).orElseThrow().status()).isEqualTo("QUARANTINE");
    assertThat(stock.lot(lot).orElseThrow().originType()).isEqualTo("SLAUGHTER");
    assertThat(books(site.company(), "31")).isEqualByComparingTo("558000");
    assertThat(((Map<?, ?>) livestock.get(animalId(p + "-1")).get("carcass")).get("lot_id")).isEqualTo(lot);

    // mortality and live sale (withdrawal period blocks the sale)
    livestock.death(animalId(p + "-3"), "Mort en parc, autopsie demandée", "PROD");
    users.as(unique("vet"), "QUALITY_MANAGER");
    livestock.inspect(animalId(p + "-4"), null, "Antibiotique", 7);
    users.as(unique("ku-sales"), "KEY_USER_SALES");
    assertThatThrownBy(() -> livestock.sell(site.company(), new LivestockService.SaleCommand(customer,
        new BigDecimal("700"), "PROD", List.of(animalId(p + "-4"))))).hasMessage("LIV_WITHDRAWAL_PERIOD");
    jdbc.update("UPDATE livestock.animal_event SET withdrawal_until = current_date - 1 WHERE animal_id = ?",
        animalId(p + "-4"));
    Map<String, Object> sale = livestock.sell(site.company(), new LivestockService.SaleCommand(customer,
        new BigDecimal("700"), "PROD", List.of(animalId(p + "-4"))));
    assertThat((BigDecimal) sale.get("net")).isEqualByComparingTo("364000");
    assertThat(books(site.company(), "37")).as("herd emptied").isEqualByComparingTo("0");
  }
}
