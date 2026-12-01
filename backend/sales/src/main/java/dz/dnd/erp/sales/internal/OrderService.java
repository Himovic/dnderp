package dz.dnd.erp.sales.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.DualQuantity;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.sales.SalesOrders;
import dz.dnd.erp.tax.TaxEngine;
import dz.dnd.erp.warehouse.WarehouseOrders;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sales orders: price list prices (PCI 0 — no manual price, discounts above the grid approved by sales
 * management), credit control (PCI 1 — automatic block on exposure or overdue items, released only by credit
 * management), system allocation through the warehouse (PCI 2) with back-orders.
 */
@Service("salesOrderService")
@Transactional
public class OrderService implements SalesOrders {

  public static final String SOURCE = "SalesOrder";

  private final JdbcTemplate jdbc;
  private final SalesSupport support;
  private final PricingService pricing;
  private final ItemCatalog items;
  private final PartnerDirectory partners;
  private final LogisticsDirectory logistics;
  private final StockService stock;
  private final WarehouseOrders warehouse;
  private final TaxEngine tax;
  private final Ledger ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final Notifications notifications;
  private final AuditTrail audit;

  OrderService(JdbcTemplate jdbc, SalesSupport support, PricingService pricing, ItemCatalog items,
      PartnerDirectory partners, LogisticsDirectory logistics, StockService stock, WarehouseOrders warehouse,
      TaxEngine tax, Ledger ledger, AccessControl access, SegregationOfDuties sod, ControlRules rules,
      Parameters parameters, NumberingService numbering, Notifications notifications, AuditTrail audit) {
    this.jdbc = jdbc;
    this.support = support;
    this.pricing = pricing;
    this.items = items;
    this.partners = partners;
    this.logistics = logistics;
    this.stock = stock;
    this.warehouse = warehouse;
    this.tax = tax;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.notifications = notifications;
    this.audit = audit;
  }

  // ------------------------------------------------------------------ creation

  public UUID create(UUID companyId, OrderRequest r) {
    access.require("sales:order:create");
    return createOrder(companyId, r);
  }

  @Override
  public UUID createOrder(UUID companyId, OrderRequest r) {
    PartnerDirectory.PartnerView customer = partners.requireUsable(r.customerId(), "CUSTOMER");
    if (!companyId.equals(customer.companyId())) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Partner", r.customerId());
    }
    if (r.lines() == null || r.lines().isEmpty()) {
      throw new BusinessException("INV_LINES_REQUIRED");
    }
    LocalDate today = LocalDate.now();
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "SALES_ORDER", today);
    String cc = r.costCenter() == null || r.costCenter().isBlank()
        ? parameters.string("sales.default-cost-center", companyId, null) : r.costCenter().trim();
    jdbc.update("INSERT INTO sales.sales_order (id, company_id, number, customer_id, channel, order_date, "
        + "requested_date, delivery_address, cost_center, customer_reference, created_by, created_at) VALUES "
        + "(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number, r.customerId(),
        r.channel() == null ? "DIRECT" : r.channel(), today, r.requestedDate(), r.deliveryAddress(), cc,
        r.customerReference(), support.me(), Timestamp.from(Instant.now()));
    BigDecimal net = BigDecimal.ZERO;
    BigDecimal vat = BigDecimal.ZERO;
    int no = 1;
    for (OrderLine l : r.lines()) {
      ItemCatalog.ItemView item = items.requireUsable(l.itemId());
      DualQuantity q = l.qtySecondary() == null && item.catchWeight()
          ? new DualQuantity(l.qtyPrimary(), item.nominalWeight() == null ? null
              : item.nominalWeight().multiply(l.qtyPrimary()))
          : items.checkDualQuantity(l.itemId(), new DualQuantity(l.qtyPrimary(), l.qtySecondary()));
      PricingService.Price price = pricing.resolve(companyId, r.customerId(), l.itemId(), today)
          .orElseThrow(() -> new BusinessException("SAL_NO_PRICE", item.code()));
      // PCI 0: the price is the list price; a different price is a manual price override
      boolean override = l.unitPrice() != null && l.unitPrice().compareTo(price.unitPrice()) != 0;
      rules.enforce("O2C_PCI_0_PRICE_OVERRIDE", companyId, override, item.code(), price.unitPrice().toPlainString());
      BigDecimal discount = l.discountPct() == null ? BigDecimal.ZERO : l.discountPct();
      if (discount.signum() < 0 || discount.compareTo(BigDecimal.valueOf(100)) > 0) {
        throw new BusinessException("SAL_DISCOUNT_INVALID", discount.toPlainString());
      }
      Optional<Map<String, Object>> promo = pricing.promotion(companyId, l.itemId(), today);
      BigDecimal total = discount.add(promo.map(p -> (BigDecimal) p.get("pct")).orElse(BigDecimal.ZERO))
          .min(BigDecimal.valueOf(100));
      BigDecimal basis = "SECONDARY".equals(price.priceBasis()) && q.secondary() != null ? q.secondary() : q.primary();
      BigDecimal lineNet = basis.multiply(price.unitPrice()).multiply(BigDecimal.ONE.subtract(total
          .divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP))).setScale(2, RoundingMode.HALF_UP);
      String vatCode = item.vatCode() == null ? parameters.string("sales.default-vat", companyId, "TVA19")
          : item.vatCode();
      jdbc.update("INSERT INTO sales.order_line (id, order_id, line_no, item_id, qty_primary, qty_secondary, "
          + "list_price, unit_price, price_basis, discount_pct, promotion_code, vat_code, net) VALUES "
          + "(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), id, no++, l.itemId(), q.primary(),
          q.secondary(), price.unitPrice(), price.unitPrice(), price.priceBasis(), discount,
          promo.map(p -> (String) p.get("code")).orElse(null), vatCode, lineNet);
      net = net.add(lineNet);
      vat = vat.add(tax.vatOnNet(vatCode, lineNet, today).vat());
    }
    jdbc.update("UPDATE sales.sales_order SET total_net = ?, total_vat = ?, total_gross = ? WHERE id = ?", net, vat,
        net.add(vat), id);
    audit.record("sales", "SalesOrder", number, "CREATE", null, Map.of("customer", customer.code(), "net",
        net.toPlainString()), null, companyId);
    return id;
  }

  // ------------------------------------------------------------------ controls

  public String submit(UUID orderId) {
    access.require("sales:order:update");
    return submitOrder(orderId);
  }

  @Override
  public String submitOrder(UUID orderId) {
    Map<String, Object> o = support.row("sales_order", orderId, true);
    if (!"DRAFT".equals(o.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "SAL_ORDER_STATUS_INVALID", o.get("number"), o.get("status"));
    }
    UUID company = (UUID) o.get("company_id");
    UUID customer = (UUID) o.get("customer_id");
    // PCI 0: a discount above the grid needs the approval of sales management
    List<String> above = new ArrayList<>();
    for (Map<String, Object> l : lines(orderId)) {
      BigDecimal max = pricing.maxDiscount(company, customer, (UUID) l.get("item_id"), LocalDate.now());
      if (((BigDecimal) l.get("discount_pct")).compareTo(max) > 0) {
        above.add(l.get("line_no") + " (" + ((BigDecimal) l.get("discount_pct")).stripTrailingZeros().toPlainString()
            + " % > " + max.stripTrailingZeros().toPlainString() + " %)");
      }
    }
    if (!above.isEmpty() && rules.rule("O2C_PCI_0_DISCOUNT_ABOVE_GRID", company)
        .map(r -> r.mode() != ControlRules.Mode.OFF).orElse(true)) {
      setStatus(o, "DISCOUNT_PENDING", "Remise hors barème : " + String.join(", ", above));
      notifications.notifyRole("KEY_USER_SALES", "SALES", "Remise hors barème à valider : " + o.get("number"),
          String.join(", ", above), "/sales/orders/" + orderId);
      return "DISCOUNT_PENDING";
    }
    return creditCheckAndConfirm(o);
  }

  /** Approval of a discount above the grid by sales management (not the author of the order). */
  public String approveDiscount(UUID orderId, String comment) {
    access.require("sales:discount:validate");
    Map<String, Object> o = support.row("sales_order", orderId, true);
    if (!"DISCOUNT_PENDING".equals(o.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "SAL_ORDER_STATUS_INVALID", o.get("number"), o.get("status"));
    }
    sod.assertDistinct("O2C_DISCOUNT_APPROVAL", (String) o.get("created_by"), support.me());
    jdbc.update("UPDATE sales.sales_order SET discount_approved_by = ? WHERE id = ?", support.me(), orderId);
    audit.record("sales", "SalesOrder", (String) o.get("number"), "DISCOUNT_APPROVE", null,
        Map.of("by", support.me()), comment, (UUID) o.get("company_id"));
    return creditCheckAndConfirm(support.row("sales_order", orderId, true));
  }

  /** PCI 1: exposure (receivables + open orders + this order) against the credit limit, and overdue items. */
  private String creditCheckAndConfirm(Map<String, Object> o) {
    UUID company = (UUID) o.get("company_id");
    UUID customerId = (UUID) o.get("customer_id");
    PartnerDirectory.PartnerView customer = partners.find(customerId).orElseThrow();
    BigDecimal exposure = exposure(company, customerId, (UUID) o.get("id")).add((BigDecimal) o.get("total_gross"));
    BigDecimal limit = customer.creditLimit() == null ? BigDecimal.ZERO : customer.creditLimit();
    List<String> reasons = new ArrayList<>();
    boolean overLimit = (limit.signum() > 0 || parameters.bool("sales.credit.zero-limit-blocks", company, false))
        && exposure.compareTo(limit) > 0;
    if (overLimit && mode(company, "O2C_PCI_1_CREDIT_LIMIT") == ControlRules.Mode.BLOCK) {
      reasons.add("Encours " + exposure.toPlainString() + " > plafond " + limit.toPlainString());
    }
    int tolerance = parameters.integer("sales.credit.overdue-tolerance-days", company, 0);
    BigDecimal overdue = ledger.openItems(company, customerId, "CUSTOMER").stream()
        .filter(i -> i.dueDate() != null && i.dueDate().isBefore(LocalDate.now().minusDays(tolerance)))
        .map(Ledger.OpenItem::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
    if (overdue.signum() > 0 && mode(company, "O2C_PCI_1_OVERDUE") == ControlRules.Mode.BLOCK) {
      reasons.add("Échus impayés " + overdue.toPlainString());
    }
    if (!reasons.isEmpty()) {
      setStatus(o, "CREDIT_BLOCKED", String.join(" ; ", reasons));
      notifications.notifyRole("KEY_USER_FINANCE", "SALES", "Commande bloquée (encours) : " + o.get("number"),
          String.join(" ; ", reasons), "/sales/orders/" + o.get("id"));
      return "CREDIT_BLOCKED";
    }
    return confirm(o);
  }

  private ControlRules.Mode mode(UUID company, String code) {
    return rules.rule(code, company).map(ControlRules.Rule::mode).orElse(ControlRules.Mode.BLOCK);
  }

  /** Receivable balance plus the gross value of confirmed orders not yet invoiced. */
  BigDecimal exposure(UUID company, UUID customerId, UUID excludeOrder) {
    BigDecimal receivable = ledger.partnerBalance(company, customerId, "CUSTOMER", LocalDate.now());
    BigDecimal orders = jdbc.queryForObject("SELECT coalesce(sum(total_gross), 0) FROM sales.sales_order WHERE "
        + "company_id = ? AND customer_id = ? AND id <> ? AND status IN ('CONFIRMED', 'PARTIALLY_DELIVERED', "
        + "'DELIVERED')", BigDecimal.class, company, customerId, excludeOrder);
    return receivable.add(orders);
  }

  /** Release of a credit block by credit management only (never the sales representative who entered it). */
  public String releaseCredit(UUID orderId, String reason) {
    access.require("sales:credit:validate");
    SalesSupport.requireReason(reason);
    Map<String, Object> o = support.row("sales_order", orderId, true);
    if (!"CREDIT_BLOCKED".equals(o.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "SAL_ORDER_STATUS_INVALID", o.get("number"), o.get("status"));
    }
    sod.assertDistinct("O2C_CREDIT_RELEASE", (String) o.get("created_by"), support.me());
    jdbc.update("UPDATE sales.sales_order SET credit_released_by = ?, credit_release_reason = ? WHERE id = ?",
        support.me(), reason, orderId);
    audit.record("sales", "SalesOrder", (String) o.get("number"), "CREDIT_RELEASE", Map.of("status",
        "CREDIT_BLOCKED"), Map.of("by", support.me()), reason, (UUID) o.get("company_id"));
    return confirm(support.row("sales_order", orderId, true));
  }

  private String confirm(Map<String, Object> o) {
    jdbc.update("UPDATE sales.sales_order SET status = 'CONFIRMED', block_reason = NULL, confirmed_at = ?, "
        + "version = version + 1 WHERE id = ?", Timestamp.from(Instant.now()), o.get("id"));
    audit.record("sales", "SalesOrder", (String) o.get("number"), "CONFIRM", Map.of("status", o.get("status")),
        Map.of("status", "CONFIRMED"), null, (UUID) o.get("company_id"));
    allocateOrder((UUID) o.get("id"));
    return "CONFIRMED";
  }

  private void setStatus(Map<String, Object> o, String status, String reason) {
    jdbc.update("UPDATE sales.sales_order SET status = ?, block_reason = ?, version = version + 1 WHERE id = ?", status,
        reason, o.get("id"));
    audit.record("sales", "SalesOrder", (String) o.get("number"), status, Map.of("status", o.get("status")),
        Map.of("status", status), reason, (UUID) o.get("company_id"));
  }

  // ------------------------------------------------------------------ allocation (PCI 2)

  /** Allocates the back-orders of an order on the stock now available (system allocation, FEFO). */
  public Map<String, Object> allocate(UUID orderId) {
    access.require("sales:order:update");
    Map<String, Object> o = support.row("sales_order", orderId, true);
    if (!List.of("CONFIRMED", "PARTIALLY_DELIVERED", "DELIVERED").contains(o.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "SAL_ORDER_STATUS_INVALID", o.get("number"), o.get("status"));
    }
    allocateOrder(orderId);
    return get(orderId);
  }

  private void allocateOrder(UUID orderId) {
    Map<String, Object> o = support.row("sales_order", orderId, false);
    UUID company = (UUID) o.get("company_id");
    List<WarehouseOrders.PickRequestLine> request = new ArrayList<>();
    List<Object[]> updates = new ArrayList<>();
    for (Map<String, Object> l : lines(orderId)) {
      BigDecimal remaining = ((BigDecimal) l.get("qty_primary")).subtract((BigDecimal) l.get("allocated_primary"));
      if (remaining.signum() <= 0) {
        continue;
      }
      BigDecimal free = stock.available(company, (UUID) l.get("item_id")).stream()
          .map(StockService.StockLine::freePrimary).reduce(BigDecimal.ZERO, BigDecimal::add);
      BigDecimal take = remaining.min(free);
      if (take.signum() > 0) {
        request.add(new WarehouseOrders.PickRequestLine((UUID) l.get("item_id"), take));
        updates.add(new Object[] {take, l.get("id")});
      }
    }
    if (request.isEmpty()) {
      return;
    }
    String dockCode = parameters.string("sales.shipping-dock", company, "QUAI-01");
    UUID dock = logistics.locationByCode(company, dockCode).map(LogisticsDirectory.LocationView::id)
        .orElseThrow(() -> new BusinessException("INV_LOCATION_UNKNOWN", dockCode));
    String customerName = partners.find((UUID) o.get("customer_id")).map(PartnerDirectory.PartnerView::legalName)
        .orElse("");
    UUID pickList = warehouse.createPickList(company, SOURCE, orderId.toString(), o.get("number") + " — "
        + customerName, dock, request);
    jdbc.update("INSERT INTO sales.allocation (id, order_id, pick_list_id, created_at) VALUES (?, ?, ?, ?)",
        UUID.randomUUID(), orderId, pickList, Timestamp.from(Instant.now()));
    for (Object[] u : updates) {
      jdbc.update("UPDATE sales.order_line SET allocated_primary = allocated_primary + ? WHERE id = ?", u);
    }
  }

  public void cancel(UUID orderId, String reason) {
    access.require("sales:order:update");
    SalesSupport.requireReason(reason);
    Map<String, Object> o = support.row("sales_order", orderId, true);
    if (!List.of("DRAFT", "DISCOUNT_PENDING", "CREDIT_BLOCKED", "CONFIRMED").contains(o.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "SAL_ORDER_STATUS_INVALID", o.get("number"), o.get("status"));
    }
    for (UUID pl : jdbc.queryForList("SELECT pick_list_id FROM sales.allocation WHERE order_id = ?", UUID.class,
        orderId)) {
      warehouse.cancel(pl);
    }
    setStatus(o, "CANCELLED", reason);
  }

  // ------------------------------------------------------------------ queries

  @Transactional(readOnly = true)
  public void requireRead() {
    access.require("sales:order:read");
  }

  List<Map<String, Object>> lines(UUID orderId) {
    return jdbc.queryForList("SELECT * FROM sales.order_line WHERE order_id = ? ORDER BY line_no", orderId);
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal openDemand(UUID companyId, UUID itemId, LocalDate until) {
    return jdbc.queryForObject("SELECT coalesce(sum(l.qty_primary - l.delivered_primary), 0) FROM sales.order_line l "
        + "JOIN sales.sales_order o ON o.id = l.order_id WHERE o.company_id = ? AND l.item_id = ? AND o.status IN "
        + "('CONFIRMED', 'PARTIALLY_DELIVERED') AND coalesce(o.requested_date, o.order_date) <= ?", BigDecimal.class,
        companyId, itemId, until);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UnitPrice> unitPrice(UUID companyId, UUID customerId, UUID itemId, LocalDate date) {
    return pricing.resolve(companyId, customerId, itemId, date).map(p -> new UnitPrice(p.unitPrice(),
        p.priceBasis()));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<BigDecimal> priceOf(UUID companyId, UUID customerId, UUID itemId, LocalDate date) {
    return pricing.resolve(companyId, customerId, itemId, date).map(PricingService.Price::unitPrice);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID orderId) {
    access.require("sales:order:read");
    return describe(orderId);
  }

  Map<String, Object> describe(UUID orderId) {
    Map<String, Object> o = new LinkedHashMap<>(support.row("sales_order", orderId, false));
    partners.find((UUID) o.get("customer_id")).ifPresent(p -> {
      o.put("customer_code", p.code());
      o.put("customer_name", p.legalName());
    });
    List<Map<String, Object>> lines = new ArrayList<>();
    for (Map<String, Object> l : lines(orderId)) {
      Map<String, Object> m = new LinkedHashMap<>(l);
      items.find((UUID) l.get("item_id")).ifPresent(i -> {
        m.put("item_code", i.code());
        m.put("item_name", i.nameFr());
        m.put("stock_uom", i.stockUom());
      });
      m.put("backorder_primary", ((BigDecimal) l.get("qty_primary")).subtract((BigDecimal) l.get("allocated_primary")));
      lines.add(m);
    }
    o.put("lines", lines);
    o.put("deliveries", jdbc.queryForList("SELECT id, number, status, shipped_at, pod_signed_by, pod_at FROM "
        + "sales.delivery WHERE order_id = ? ORDER BY shipped_at", orderId));
    o.put("invoices", jdbc.queryForList("SELECT id, number, invoice_date, gross, status FROM sales.invoice WHERE "
        + "order_id = ? ORDER BY invoice_date", orderId));
    o.put("pickLists", jdbc.queryForList("SELECT pick_list_id FROM sales.allocation WHERE order_id = ?", UUID.class,
        orderId));
    return o;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, UUID customerId, int page, int size) {
    access.require("sales:order:read");
    String st = status == null ? "" : status;
    String cu = customerId == null ? "" : customerId.toString();
    PageResponse<Map<String, Object>> p = support.page("SELECT *", "FROM sales.sales_order WHERE company_id = ? AND "
        + "(? = '' OR status = ?) AND (? = '' OR CAST(customer_id AS TEXT) = ?)", "ORDER BY created_at DESC",
        new Object[] {companyId, st, st, cu, cu}, page, size);
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Map<String, Object> r : p.content()) {
      Map<String, Object> m = new LinkedHashMap<>(r);
      partners.find((UUID) r.get("customer_id")).ifPresent(c -> m.put("customer_name", c.legalName()));
      rows.add(m);
    }
    return new PageResponse<>(rows, p.page(), p.size(), p.totalElements(), p.totalPages());
  }

  /** Lines still to allocate (back-orders, SCE-010). */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> backorders(UUID companyId) {
    access.require("sales:order:read");
    return jdbc.queryForList("""
        SELECT o.id AS order_id, o.number, o.customer_id, l.line_no, l.item_id, l.qty_primary, l.allocated_primary,
               l.qty_primary - l.allocated_primary AS backorder_primary
        FROM sales.order_line l JOIN sales.sales_order o ON o.id = l.order_id
        WHERE o.company_id = ? AND o.status IN ('CONFIRMED', 'PARTIALLY_DELIVERED', 'DELIVERED')
          AND l.allocated_primary < l.qty_primary
        ORDER BY o.order_date, o.number, l.line_no
        """, companyId);
  }
}
