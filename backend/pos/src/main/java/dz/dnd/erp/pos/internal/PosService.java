package dz.dnd.erp.pos.internal;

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
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.sales.SalesOrders;
import dz.dnd.erp.tax.TaxEngine;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Points of sale: a cashier opens a session with a float, sells at the shop price list (weighed items priced on the
 * real weight), the goods leave the shop location in FEFO order; the closing count is compared with the expected
 * cash and the session is validated by another user (SoD POS_SESSION_CLOSE) — a variance above the threshold of
 * rule POS_CASH_VARIANCE needs a justification — which posts the day's sales, cost of goods and variance.
 */
@Service
@Transactional
public class PosService {

  public record RegisterCommand(String code, String name, String locationCode, UUID customerId, String cashAccount,
      String costCenter) {
  }

  public record TicketLine(UUID itemId, BigDecimal qtyPrimary, BigDecimal qtySecondary) {
  }

  public record TicketCommand(List<TicketLine> lines, String payment, String clientRef) {
  }

  private final JdbcTemplate jdbc;
  private final StockService stock;
  private final ItemCatalog items;
  private final PartnerDirectory partners;
  private final LogisticsDirectory logistics;
  private final SalesOrders sales;
  private final TaxEngine tax;
  private final Ledger ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  PosService(JdbcTemplate jdbc, StockService stock, ItemCatalog items, PartnerDirectory partners,
      LogisticsDirectory logistics, SalesOrders sales, TaxEngine tax, Ledger ledger, AccessControl access,
      SegregationOfDuties sod, ControlRules rules, Parameters parameters, NumberingService numbering, AuditTrail audit,
      CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.stock = stock;
    this.items = items;
    this.partners = partners;
    this.logistics = logistics;
    this.sales = sales;
    this.tax = tax;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  private Map<String, Object> row(String table, UUID id) {
    return jdbc.queryForList("SELECT * FROM pos." + table + " WHERE id = ? FOR UPDATE", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", table, id));
  }

  // ------------------------------------------------------------------ registers

  public UUID addRegister(UUID companyId, RegisterCommand c) {
    access.require("pos:register:create");
    LogisticsDirectory.LocationView loc = logistics.locationByCode(companyId, c.locationCode())
        .orElseThrow(() -> new BusinessException("INV_LOCATION_UNKNOWN", c.locationCode()));
    partners.requireUsable(c.customerId(), "CUSTOMER");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO pos.register (id, company_id, code, name, location_id, customer_id, cash_account, "
        + "cost_center) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, c.code(), c.name(), loc.id(), c.customerId(),
        c.cashAccount() == null || c.cashAccount().isBlank() ? parameters.string("pos.cash-account", companyId, "531")
            : c.cashAccount(), c.costCenter());
    audit.record("pos", "Register", c.code(), "CREATE", null, Map.of("location", loc.code()), null, companyId);
    return id;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> registers(UUID companyId) {
    access.require("pos:register:read");
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> r : jdbc.queryForList("SELECT r.*, (SELECT s.id FROM pos.session s WHERE s.register_id = "
        + "r.id AND s.status = 'OPEN') AS open_session FROM pos.register r WHERE r.company_id = ? AND r.active "
        + "ORDER BY "
        + "r.code", companyId)) {
      Map<String, Object> m = new LinkedHashMap<>(r);
      logistics.location((UUID) r.get("location_id")).ifPresent(l -> m.put("location_code", l.code()));
      out.add(m);
    }
    return out;
  }

  // ------------------------------------------------------------------ sessions

  public UUID open(UUID registerId, BigDecimal openingFloat) {
    access.require("pos:session:create");
    Map<String, Object> r = row("register", registerId);
    if (!jdbc.queryForList("SELECT 1 FROM pos.session WHERE register_id = ? AND status = 'OPEN'", Integer.class,
        registerId).isEmpty()) {
      throw new BusinessException(HttpStatus.CONFLICT, "POS_SESSION_ALREADY_OPEN", r.get("code"));
    }
    UUID company = (UUID) r.get("company_id");
    UUID id = UUID.randomUUID();
    String number = numbering.next(company, "POS_SESSION", LocalDate.now());
    jdbc.update("INSERT INTO pos.session (id, company_id, register_id, number, cashier, opened_at, opening_float) "
        + "VALUES (?, ?, ?, ?, ?, ?, ?)", id, company, registerId, number, me(), Timestamp.from(Instant.now()),
        openingFloat == null ? BigDecimal.ZERO : openingFloat);
    audit.record("pos", "Session", number, "OPEN", null, Map.of("register", r.get("code")), null, company);
    return id;
  }

  /** A sale; re-sending the same client reference (offline terminal) returns the ticket already recorded. */
  public Map<String, Object> sell(UUID sessionId, TicketCommand c) {
    access.require("pos:ticket:create");
    if (c.clientRef() != null) {
      List<Map<String, Object>> done = jdbc.queryForList("SELECT * FROM pos.ticket WHERE client_ref = ?",
          c.clientRef());
      if (!done.isEmpty()) {
        return done.get(0);
      }
    }
    Map<String, Object> s = row("session", sessionId);
    if (!"OPEN".equals(s.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "POS_SESSION_NOT_OPEN", s.get("number"));
    }
    if (!me().equals(s.get("cashier"))) {
      throw new BusinessException("POS_NOT_YOUR_SESSION", s.get("cashier"));
    }
    if (c.lines() == null || c.lines().isEmpty()) {
      throw new BusinessException("INV_LINES_REQUIRED");
    }
    Map<String, Object> r = row("register", (UUID) s.get("register_id"));
    UUID company = (UUID) s.get("company_id");
    LocalDate today = LocalDate.now();
    UUID ticket = UUID.randomUUID();
    String number = numbering.next(company, "POS_TICKET", today);
    BigDecimal net = BigDecimal.ZERO;
    BigDecimal vat = BigDecimal.ZERO;
    BigDecimal cost = BigDecimal.ZERO;
    List<Object[]> lines = new ArrayList<>();
    for (TicketLine l : c.lines()) {
      ItemCatalog.ItemView item = items.requireUsable(l.itemId());
      DualQuantity q = items.checkDualQuantity(l.itemId(), new DualQuantity(l.qtyPrimary(), l.qtySecondary()));
      SalesOrders.UnitPrice price = sales.unitPrice(company, (UUID) r.get("customer_id"), l.itemId(), today)
          .orElseThrow(() -> new BusinessException("SAL_NO_PRICE", item.code()));
      BigDecimal basis = "SECONDARY".equals(price.priceBasis()) && q.secondary() != null ? q.secondary() : q.primary();
      BigDecimal lineNet = basis.multiply(price.unitPrice()).setScale(2, RoundingMode.HALF_UP);
      String vatCode = item.vatCode() == null ? "TVA19" : item.vatCode();
      BigDecimal lineVat = tax.vatOnNet(vatCode, lineNet, today).vat();
      // FEFO from the shop location only: reserve there, then issue the reserved lots
      String source = "PosTicket";
      List<StockService.Allocation> alloc = stock.reserveAt(company, l.itemId(), (UUID) r.get("location_id"),
          q.primary(), source, ticket.toString());
      BigDecimal remainingWeight = q.secondary();
      for (int i = 0; i < alloc.size(); i++) {
        StockService.Allocation a = alloc.get(i);
        BigDecimal w = q.secondary() == null ? null : i == alloc.size() - 1 ? remainingWeight
            : q.secondary().multiply(a.qtyPrimary()).divide(q.primary(), 3, RoundingMode.HALF_UP);
        if (w != null) {
          remainingWeight = remainingWeight.subtract(w);
        }
        StockService.Issued issued = stock.issue(company, l.itemId(), a.lotId(), a.locationId(), a.qtyPrimary(), w,
            source, ticket.toString(), "Vente " + number);
        BigDecimal share = lineNet.multiply(a.qtyPrimary()).divide(q.primary(), 2, RoundingMode.HALF_UP);
        BigDecimal shareVat = lineVat.multiply(a.qtyPrimary()).divide(q.primary(), 2, RoundingMode.HALF_UP);
        lines.add(new Object[] {UUID.randomUUID(), ticket, l.itemId(), a.lotId(), a.qtyPrimary(), w, price.unitPrice(),
            share, vatCode, shareVat, revenueAccount(company, item), issued.value(), issued.stockAccount()});
        cost = cost.add(issued.value());
      }
      net = net.add(lineNet);
      vat = vat.add(lineVat);
    }
    jdbc.update("INSERT INTO pos.ticket (id, session_id, number, sold_at, net, vat, gross, cost, payment, client_ref, "
        + "created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
        + "?)", ticket, sessionId, number, Timestamp.from(Instant.now()),
        net, vat, net.add(vat), cost, c.payment() == null ? "CASH" : c.payment(), c.clientRef(), me());
    for (Object[] l : lines) {
      jdbc.update("INSERT INTO pos.ticket_line (id, ticket_id, item_id, lot_id, qty_primary, qty_secondary, "
          + "unit_price, "
          + "net, vat_code, vat, revenue_account, cost, stock_account) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
          + "?)", l);
    }
    return jdbc.queryForMap("SELECT * FROM pos.ticket WHERE id = ?", ticket);
  }

  String revenueAccount(UUID company, ItemCatalog.ItemView item) {
    String map = parameters.string("sales.revenue-accounts", company,
        "PRODUIT:701,SOUSPRODUIT:703,EMBALLAGE:708,DEFAULT:700");
    String fallback = "700";
    for (String pair : map.split(",")) {
      String[] kv = pair.trim().split(":");
      if (kv.length == 2 && kv[0].equals(item.accountCategory())) {
        return kv[1];
      }
      if (kv.length == 2 && "DEFAULT".equals(kv[0])) {
        fallback = kv[1];
      }
    }
    return fallback;
  }

  /** Closing count by the cashier: expected cash = float + cash sales. */
  public Map<String, Object> close(UUID sessionId, BigDecimal countedCash) {
    access.require("pos:session:update");
    Map<String, Object> s = row("session", sessionId);
    if (!"OPEN".equals(s.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "POS_SESSION_NOT_OPEN", s.get("number"));
    }
    if (countedCash == null || countedCash.signum() < 0) {
      throw new BusinessException("POS_COUNT_REQUIRED");
    }
    BigDecimal cashSales = jdbc.queryForObject("SELECT coalesce(sum(gross), 0) FROM pos.ticket WHERE session_id = ? "
        + "AND payment = 'CASH'", BigDecimal.class, sessionId);
    BigDecimal expected = ((BigDecimal) s.get("opening_float")).add(cashSales);
    jdbc.update("UPDATE pos.session SET status = 'CLOSED', closed_at = ?, counted_cash = ?, expected_cash = ?, "
        + "variance = ?, version = version + 1 WHERE id = ?", Timestamp.from(Instant.now()), countedCash, expected,
        countedCash.subtract(expected), sessionId);
    audit.record("pos", "Session", (String) s.get("number"), "CLOSE", Map.of("status", "OPEN"),
        Map.of("status", "CLOSED", "variance", countedCash.subtract(expected).toPlainString()), null,
        (UUID) s.get("company_id"));
    return get(sessionId);
  }

  /** Validation (Z) by another user than the cashier; posts sales, cost of goods and the cash variance. */
  public Map<String, Object> validate(UUID sessionId, String varianceReason) {
    access.require("pos:session:validate");
    Map<String, Object> s = row("session", sessionId);
    if (!"CLOSED".equals(s.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "POS_SESSION_NOT_CLOSED", s.get("number"));
    }
    sod.assertDistinct("POS_SESSION_CLOSE", (String) s.get("cashier"), me());
    UUID company = (UUID) s.get("company_id");
    BigDecimal variance = (BigDecimal) s.get("variance");
    if (varianceReason == null || varianceReason.trim().length() < 10) {
      rules.enforceMax("POS_CASH_VARIANCE", company, variance.abs(), s.get("number"), variance.toPlainString());
    }
    Map<String, Object> r = row("register", (UUID) s.get("register_id"));
    String cash = (String) r.get("cash_account");
    Map<String, String> cc = r.get("cost_center") == null ? Map.of() : Map.of("CC", (String) r.get("cost_center"));
    String number = (String) s.get("number");
    List<String> entries = new ArrayList<>();
    for (Map<String, Object> g : jdbc.queryForList("SELECT tl.revenue_account, sum(tl.net) AS net, sum(tl.vat) AS vat "
        + "FROM pos.ticket_line tl JOIN pos.ticket t ON t.id = tl.ticket_id WHERE t.session_id = ? GROUP BY "
        + "tl.revenue_account", sessionId)) {
      BigDecimal net = (BigDecimal) g.get("net");
      BigDecimal vat = (BigDecimal) g.get("vat");
      entries.add(ledger.post(new Ledger.PostingRequest(company, "POS_DAILY_SALES", LocalDate.now(), number,
          "Z de caisse " + number, null, null, Map.of("gross", net.add(vat), "net", net, "vat", vat),
          Map.of("cashAccount", cash, "revenueAccount", (String) g.get("revenue_account")), cc, "pos", "PosSession",
          sessionId + "/" + g.get("revenue_account"))).number());
    }
    for (Map<String, Object> g : jdbc.queryForList("SELECT tl.stock_account, sum(tl.cost) AS cost FROM pos.ticket_line "
        + "tl JOIN pos.ticket t ON t.id = tl.ticket_id WHERE t.session_id = ? AND tl.cost > 0 GROUP BY "
        + "tl.stock_account",
        sessionId)) {
      entries.add(ledger.post(new Ledger.PostingRequest(company, "GOODS_ISSUE", LocalDate.now(), number,
          "Coût des ventes comptoir " + number, null, null, Map.of("value", (BigDecimal) g.get("cost")),
          Map.of("expenseAccount", parameters.string("warehouse.goods-issue-account", company, "600"), "stockAccount",
              (String) g.get("stock_account")), cc, "pos", "PosSessionCost", sessionId + "/" + g.get("stock_account")))
          .number());
    }
    if (variance.signum() != 0) {
      entries.add(ledger.post(new Ledger.PostingRequest(company, "POS_CASH_VARIANCE", LocalDate.now(), number,
          "Écart de caisse " + number, null, null, Map.of("loss", variance.signum() < 0 ? variance.negate()
              : BigDecimal.ZERO, "gain", variance.signum() > 0 ? variance : BigDecimal.ZERO),
          Map.of("cashAccount", cash, "lossAccount", parameters.string("pos.variance-loss-account", company, "658"),
              "gainAccount", parameters.string("pos.variance-gain-account", company, "758")), cc, "pos",
          "PosVariance", sessionId.toString())).number());
    }
    jdbc.update("UPDATE pos.session SET status = 'VALIDATED', validated_by = ?, validated_at = ?, variance_reason = ?, "
        + "entry_numbers = ?, version = version + 1 WHERE id = ?", me(), Timestamp.from(Instant.now()), varianceReason,
        String.join(",", entries), sessionId);
    audit.record("pos", "Session", number, "VALIDATE", Map.of("status", "CLOSED"), Map.of("status", "VALIDATED"),
        varianceReason, company);
    return get(sessionId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID sessionId) {
    access.require("pos:session:read");
    Map<String, Object> s = new LinkedHashMap<>(jdbc.queryForMap("SELECT s.*, r.code AS register_code FROM "
        + "pos.session s "
        + "JOIN pos.register r ON r.id = s.register_id WHERE s.id = ?", sessionId));
    s.put("tickets", jdbc.queryForList("SELECT * FROM pos.ticket WHERE session_id = ? ORDER BY sold_at DESC LIMIT 200",
        sessionId));
    s.put("totals", jdbc.queryForMap("SELECT count(*) AS tickets, coalesce(sum(gross), 0) AS gross, coalesce(sum(CASE "
        + "WHEN payment = 'CASH' THEN gross ELSE 0 END), 0) AS cash, coalesce(sum(CASE WHEN payment = 'CARD' THEN "
        + "gross "
        + "ELSE 0 END), 0) AS card FROM pos.ticket WHERE session_id = ?", sessionId));
    return s;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> sessions(UUID companyId, int page, int size) {
    access.require("pos:session:read");
    int sz = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM pos.session WHERE company_id = ?", Long.class, companyId);
    return new PageResponse<>(jdbc.queryForList("SELECT s.*, r.code AS register_code FROM pos.session s JOIN "
        + "pos.register r ON r.id = s.register_id WHERE s.company_id = ? ORDER BY s.opened_at DESC LIMIT ? OFFSET ?",
        companyId, sz, (long) p * sz), p, sz, total, (int) ((total + sz - 1) / sz));
  }
}
