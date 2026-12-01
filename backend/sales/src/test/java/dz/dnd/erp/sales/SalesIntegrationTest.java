package dz.dnd.erp.sales;

import dz.dnd.erp.inventory.InventoryIntegrationTest;
import dz.dnd.erp.masterdata.internal.partner.Partner;
import dz.dnd.erp.sales.internal.CollectionService;
import dz.dnd.erp.sales.internal.DeliveryService;
import dz.dnd.erp.sales.internal.InvoiceService;
import dz.dnd.erp.sales.internal.OrderService;
import dz.dnd.erp.sales.internal.PricingService;
import dz.dnd.erp.warehouse.internal.PickingService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * O2C fixtures on top of the stock fixtures: customers, an active default price list, stock of a fresh cut in the
 * cold room, and the warehouse steps (pick by scan, control, ship) of an order.
 */
public abstract class SalesIntegrationTest extends InventoryIntegrationTest {

  @Autowired
  protected PricingService pricing;
  @Autowired
  protected OrderService salesOrders;
  @Autowired
  protected DeliveryService deliveries;
  @Autowired
  protected InvoiceService salesInvoices;
  @Autowired
  protected CollectionService collections;
  @Autowired
  protected PickingService picking;

  protected UUID cut;
  protected String rep;

  /** Site with stock: 20 vacuum-packed cuts (catch weight, 5 kg nominal) in two lots, and a price list. */
  protected void newSalesSite() {
    newSite("5000000", "1000000");
    cut = item(site.company());
    rep = unique("rep");
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    stock.receive(new dz.dnd.erp.inventory.StockService.Receipt(site.company(), cut, unique("L1"), LocalDate.now().plusDays(5), null,
        site.loc("CF01-01"), new BigDecimal("10"), new BigDecimal("50"), new BigDecimal("50000"), "30", "AVAILABLE",
        "OPENING", "test", null, "Opening", unique("op")));
    stock.receive(new dz.dnd.erp.inventory.StockService.Receipt(site.company(), cut, unique("L2"), LocalDate.now().plusDays(15), null,
        site.loc("CF01-02"), new BigDecimal("10"), new BigDecimal("50"), new BigDecimal("50000"), "30", "AVAILABLE",
        "OPENING", "test", null, "Opening", unique("op")));
    String author = unique("ku-sales");
    users.as(author, "KEY_USER_SALES");
    UUID list = pricing.createPriceList(site.company(), new PricingService.PriceListCommand(unique("TAR"), "Tarif",
        null, null, LocalDate.now().minusDays(1), null, List.of(new PricingService.PriceLine(cut, new BigDecimal("1800"),
            "SECONDARY"))));
    pricing.addDiscountRule(site.company(), null, null, new BigDecimal("5"), LocalDate.now().minusDays(1), null);
    users.as(unique("ku-sales2"), "KEY_USER_SALES");
    pricing.activate(list);
    users.clear();
  }

  private UUID item(UUID company) {
    users.as(unique("buyer-md"), "BUYER");
    dz.dnd.erp.masterdata.internal.item.Item i = items.create(company, unique("FF"), new dz.dnd.erp.masterdata
        .internal.item.Item.Attributes("Faux-filet sous vide", null, null, "CUT", "COL", "COL", "KG", true,
            new BigDecimal("5"), new BigDecimal("10"), "FRESH", BigDecimal.ZERO, new BigDecimal("4"), 21, "DLC", true,
            "FEFO", "TVA19", "PRODUIT"), List.of(), List.of());
    items.submit(i.getId());
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    items.validateItem(i.getId());
    users.clear();
    return i.getId();
  }

  /** Validated customer with RC/NIF, payment terms and a credit limit. */
  protected UUID customer(String creditLimit) {
    users.as(unique("ku-fin"), "KEY_USER_FINANCE");
    String n = String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L));
    String digits = ("000000000000000" + n).substring(n.length());
    Partner p = partners.create(site.company(), unique("C"), new Partner.Attributes("Grossiste " + n, "SARL",
        Set.of("CUSTOMER"), "16/00-" + digits.substring(8) + "B19", digits, null, null, null, 30,
        new BigDecimal(creditLimit), "GROS", null), null, null).partner();
    users.as(unique("ku-fin2"), "KEY_USER_FINANCE");
    partners.validatePartner(p.getId());
    users.clear();
    return p.getId();
  }

  protected UUID order(UUID customer, String qty, String discount) {
    users.as(rep, "SALES_REP");
    return salesOrders.create(site.company(), new SalesOrders.OrderRequest(customer, null, "BC-" + unique("x"), null,
        null, "PROD", List.of(new SalesOrders.OrderLine(cut, new BigDecimal(qty), null, null,
            discount == null ? null : new BigDecimal(discount)))));
  }

  /** Picks (by scan), controls (another user) and ships every open pick list of the order. */
  protected void shipOrder(UUID orderId) {
    List<UUID> lists = jdbc.queryForList("SELECT pick_list_id FROM sales.allocation WHERE order_id = ?", UUID.class,
        orderId);
    for (UUID pl : lists) {
      users.as(actors.storekeeper());
      Map<String, Object> l = picking.get(pl);
      if (!"OPEN".equals(l.get("status"))) {
        continue;
      }
      @SuppressWarnings("unchecked")
      List<Map<String, Object>> lines = (List<Map<String, Object>>) l.get("lines");
      for (Map<String, Object> line : lines) {
        BigDecimal q = (BigDecimal) line.get("reserved_primary");
        picking.pick((UUID) line.get("id"), new PickingService.PickEntry((String) line.get("location_code"),
            (String) line.get("lot_number"), q, q.multiply(new BigDecimal("5")), null));
      }
      users.as(unique("lead"), "WAREHOUSE_TEAM_LEAD");
      picking.control(pl, lines.stream().map(line -> new PickingService.ControlEntry((UUID) line.get("id"), null,
          (BigDecimal) line.get("reserved_primary"), ((BigDecimal) line.get("reserved_primary"))
              .multiply(new BigDecimal("5")))).toList());
      picking.ship(pl, "PROD");
    }
    users.as(rep, "SALES_REP");
  }

  /** Proof of delivery of every shipped delivery note of the order. */
  protected void signDeliveries(UUID orderId) {
    users.as(actors.storekeeper(), "STOREKEEPER");
    for (UUID d : jdbc.queryForList("SELECT id FROM sales.delivery WHERE order_id = ? AND status = 'SHIPPED'",
        UUID.class, orderId)) {
      deliveries.recordPod(d, "M. Client", null, "bl.pdf", "application/pdf",
          "%PDF-1.4 signed".getBytes(StandardCharsets.UTF_8));
    }
    users.as(rep, "SALES_REP");
  }

  /**
   * Test-only role granting exactly the given permission patterns: the standard roles never combine the two
   * duties of an execution SoD rule (role-level matrix), so the rule is proven on a user holding both.
   */
  protected String bothDutiesRole(String... patterns) {
    String code = "TEST_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
    UUID role = UUID.randomUUID();
    jdbc.update("INSERT INTO platform.app_role (id, code, label_fr, system_role, created_at, created_by, updated_at, "
        + "updated_by) VALUES (?, ?, ?, FALSE, now(), 'test', now(), 'test')", role, code, code);
    for (String p : patterns) {
      jdbc.update("INSERT INTO platform.role_permission (role_id, pattern) VALUES (?, ?)", role, p);
    }
    return code;
  }

  protected String orderStatus(UUID orderId) {
    return jdbc.queryForObject("SELECT status FROM sales.sales_order WHERE id = ?", String.class, orderId);
  }
}
