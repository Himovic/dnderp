package dz.dnd.erp.customerportal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.customerportal.internal.CustomerPortalService;
import dz.dnd.erp.sales.SalesIntegrationTest;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CustomerPortalIT extends SalesIntegrationTest {

  @Autowired
  CustomerPortalService portal;

  @Test
  @Requirement(value = {"VEN-030", "VEN-038"}, partial = true)
  void customerOrdersThroughTheSameControlsAndSeesOnlyItsOwnDocuments() {
    newSalesSite();
    UUID mine = customer("5000000");
    UUID other = customer("5000000");
    UUID foreignOrder = order(other, "1", null);
    String account = unique("client");
    users.as(unique("ku-sales"), "KEY_USER_SALES");
    portal.grant(site.company(), account, mine);

    users.as(account, "CUSTOMER_PORTAL");
    assertThat((BigDecimal) portal.price(cut).get("unitPrice")).isEqualByComparingTo("1800");
    assertThat(portal.catalogue()).singleElement().satisfies(c -> assertThat(c.priceBasis()).isEqualTo("SECONDARY"));
    Map<String, Object> placed = portal.placeOrder(new CustomerPortalService.PortalOrder("BC-PORTAIL-1", null, null,
        List.of(new CustomerPortalService.PortalLine(cut, new BigDecimal("2")))));
    assertThat(placed.get("status")).isEqualTo("CONFIRMED");
    assertThat(portal.myOrders(0, 50).content()).singleElement()
        .satisfies(o -> assertThat(o.customerReference()).isEqualTo("BC-PORTAIL-1"));
    // another customer's order is "not found"; internal APIs are closed to the portal role
    assertThatThrownBy(() -> portal.myOrder(foreignOrder)).hasMessage("NOT_FOUND");
    assertThatThrownBy(() -> salesOrders.get(foreignOrder)).hasMessage("ACCESS_DENIED");

    // a credit-limited customer ordering from the portal is blocked like any other order
    UUID small = customer("1000");
    String second = unique("client2");
    users.as(unique("ku-sales"), "KEY_USER_SALES");
    portal.grant(site.company(), second, small);
    users.as(second, "CUSTOMER_PORTAL");
    assertThat(portal.placeOrder(new CustomerPortalService.PortalOrder(null, null, null, List.of(
        new CustomerPortalService.PortalLine(cut, new BigDecimal("2"))))).get("status")).isEqualTo("CREDIT_BLOCKED");

    users.as(unique("nobody"), "CUSTOMER_PORTAL");
    assertThatThrownBy(() -> portal.profile()).hasMessage("CUSTOMER_PORTAL_NO_ACCOUNT");
  }
}
