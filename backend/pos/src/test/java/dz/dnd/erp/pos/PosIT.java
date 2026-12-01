package dz.dnd.erp.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.pos.internal.PosService;
import dz.dnd.erp.sales.SalesIntegrationTest;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class PosIT extends SalesIntegrationTest {

  @Autowired
  PosService pos;

  @Test
  @Requirement(value = {"VEN-030", "VEN-037", "STK-055"}, partial = true)
  void shopSaleIssuesFefoFromTheShopAndTheZIsValidatedByAnotherUserWithItsVariance() {
    newSalesSite();
    UUID walkIn = customer("0");
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    String nearLot = unique("SHOP-N");
    stock.receive(new dz.dnd.erp.inventory.StockService.Receipt(site.company(), cut, unique("SHOP-F"),
        LocalDate.now().plusDays(9), null, site.loc("MAG-01"), new BigDecimal("5"), new BigDecimal("25"),
        new BigDecimal("25000"), "30", "AVAILABLE", "OPENING", "t", null, "Opening", unique("op")));
    stock.receive(new dz.dnd.erp.inventory.StockService.Receipt(site.company(), cut, nearLot,
        LocalDate.now().plusDays(3), null, site.loc("MAG-01"), new BigDecimal("5"), new BigDecimal("25"),
        new BigDecimal("25000"), "30", "AVAILABLE", "OPENING", "t", null, "Opening", unique("op")));
    users.as(unique("ku-sales"), "KEY_USER_SALES");
    UUID register = pos.addRegister(site.company(), new PosService.RegisterCommand(unique("C"), "Caisse 1", "MAG-01",
        walkIn, "531", "PROD"));
    String cashier = unique("caissier");
    users.as(cashier, "SALES_REP");
    UUID session = pos.open(register, new BigDecimal("5000"));
    Map<String, Object> ticket = pos.sell(session, new PosService.TicketCommand(List.of(new PosService.TicketLine(cut,
        BigDecimal.ONE, new BigDecimal("5.2"))), "CASH", "T1-0001"));
    // 5.2 kg × 1 800 DA, VAT 19 %
    assertThat((BigDecimal) ticket.get("gross")).isEqualByComparingTo("11138.40");
    assertThat(pos.sell(session, new PosService.TicketCommand(List.of(new PosService.TicketLine(cut, BigDecimal.ONE,
        new BigDecimal("5.2"))), "CASH", "T1-0001")).get("id")).as("offline re-send is idempotent")
        .isEqualTo(ticket.get("id"));
    assertThat(jdbc.queryForObject("SELECT l.lot_number FROM pos.ticket_line tl JOIN inventory.lot l ON l.id = "
        + "tl.lot_id WHERE tl.ticket_id = ?", String.class, ticket.get("id"))).as("FEFO in the shop").isEqualTo(nearLot);

    // counted 3 000 DA short
    Map<String, Object> closed = pos.close(session, new BigDecimal("13138.40"));
    assertThat((BigDecimal) closed.get("variance")).isEqualByComparingTo("-3000");
    users.as(cashier, "SALES_REP", "KEY_USER_SALES");
    assertThatThrownBy(() -> pos.validate(session, null)).isInstanceOf(RuntimeException.class);
    users.as(unique("resp-mag"), "KEY_USER_SALES");
    assertThatThrownBy(() -> pos.validate(session, null)).as("variance above the threshold needs a justification")
        .hasMessage("POS_CASH_VARIANCE");
    Map<String, Object> z = pos.validate(session, "Erreur de rendu de monnaie constatée par le responsable");
    assertThat(z.get("status")).isEqualTo("VALIDATED");
    assertThat(books(site.company(), "531")).isEqualByComparingTo("8138.40");
    assertThat(books(site.company(), "658")).isEqualByComparingTo("3000");
    assertThat(books(site.company(), "701")).isEqualByComparingTo("-9360");
  }

  @Test
  @Requirement(value = {"VEN-037"}, partial = true)
  void theCashierCannotValidateTheirOwnSession() {
    newSalesSite();
    UUID walkIn = customer("0");
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    stock.receive(new dz.dnd.erp.inventory.StockService.Receipt(site.company(), cut, unique("S"),
        LocalDate.now().plusDays(9), null, site.loc("MAG-01"), new BigDecimal("2"), new BigDecimal("10"),
        new BigDecimal("10000"), "30", "AVAILABLE", "OPENING", "t", null, "Opening", unique("op")));
    users.as(unique("ku-sales"), "KEY_USER_SALES");
    UUID register = pos.addRegister(site.company(), new PosService.RegisterCommand(unique("C"), "Caisse 2", "MAG-01",
        walkIn, "531", "PROD"));
    String cashier = unique("both");
    users.as(cashier, bothDutiesRole("pos:*:*"));
    UUID session = pos.open(register, BigDecimal.ZERO);
    pos.sell(session, new PosService.TicketCommand(List.of(new PosService.TicketLine(cut, BigDecimal.ONE,
        new BigDecimal("5"))), "CARD", null));
    pos.close(session, BigDecimal.ZERO);
    assertThatThrownBy(() -> pos.validate(session, null)).hasMessage("SOD_POS_SESSION_CLOSE");
  }
}
