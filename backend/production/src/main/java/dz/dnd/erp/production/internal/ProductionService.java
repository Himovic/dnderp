package dz.dnd.erp.production.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.DualQuantity;
import dz.dnd.erp.masterdata.ItemCatalog;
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
import dz.dnd.erp.production.ProductionEvents;
import dz.dnd.erp.production.ProductionPlans;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Production (P2Pr): BOMs validated by another user and frozen on each order (PCI 4 — production cannot change the
 * ratios), launch refused with critical shortages and by another user than the creator (PCI 2), FEFO consumption by
 * lot with weighing (PCI 3), outputs received in quarantine for the quality release (PCI 5), mandatory declaration
 * of scrap (unexplained loss above tolerance refused, PCI 4), financial closing with yield and cost variance by
 * management control (PCI 6), lot genealogy.
 */
@Service
@Transactional
public class ProductionService implements ProductionPlans {

  public static final String SOURCE = "ProductionOrder";

  public record BomLine(UUID itemId, String role, BigDecimal qtyPerBase, BigDecimal weightRatio,
      BigDecimal costShare, Boolean critical) {
  }

  public record BomOperation(int seq, String name, UUID workcenterId, BigDecimal minutesPerBase) {
  }

  public record BomCommand(String code, String name, String kind, UUID itemId, BigDecimal baseQty,
      List<BomLine> lines, List<BomOperation> operations) {
  }

  public record Declaration(String kind, UUID itemId, BigDecimal qtyPrimary, BigDecimal qtySecondary,
      Integer minutes, String reason, UUID scaleReadingId) {
    public Declaration(String kind, UUID itemId, BigDecimal qtyPrimary, BigDecimal qtySecondary, Integer minutes,
        String reason) {
      this(kind, itemId, qtyPrimary, qtySecondary, minutes, reason, null);
    }
  }

  private final JdbcTemplate jdbc;
  private final StockService stock;
  private final ItemCatalog items;
  private final Ledger ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final CurrentUserProvider users;
  private final ApplicationEventPublisher events;
  private final PartnerDirectory partners;
  private final ScaleService scales;

  ProductionService(JdbcTemplate jdbc, StockService stock, ItemCatalog items, Ledger ledger, AccessControl access,
      SegregationOfDuties sod, ControlRules rules, Parameters parameters, NumberingService numbering,
      AuditTrail audit, CurrentUserProvider users, ApplicationEventPublisher events, PartnerDirectory partners,
      ScaleService scales) {
    this.jdbc = jdbc;
    this.stock = stock;
    this.items = items;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.users = users;
    this.events = events;
    this.partners = partners;
    this.scales = scales;
  }

  private String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  private Map<String, Object> row(String table, UUID id) {
    return jdbc.queryForList("SELECT * FROM production." + table + " WHERE id = ? FOR UPDATE", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", table, id));
  }

  private static BigDecimal dec(Object v) {
    return v == null ? BigDecimal.ZERO : (BigDecimal) v;
  }

  // ------------------------------------------------------------------ work centres, BOMs, routings

  public UUID addWorkcenter(UUID companyId, String code, String name, BigDecimal hoursPerDay, BigDecimal costPerHour) {
    access.require("production:config:admin");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO production.workcenter (id, company_id, code, name, hours_per_day, cost_per_hour) VALUES "
        + "(?, ?, ?, ?, ?, ?)", id, companyId, code, name, hoursPerDay, costPerHour == null ? BigDecimal.ZERO
            : costPerHour);
    audit.record("production", "Workcenter", code, "CREATE", null, Map.of("name", name), null, companyId);
    return id;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> workcenters(UUID companyId) {
    access.require("production:routing:read");
    return jdbc.queryForList("SELECT * FROM production.workcenter WHERE company_id = ? AND active ORDER BY code",
        companyId);
  }

  public UUID createBom(UUID companyId, BomCommand c) {
    access.require("production:bom:create");
    items.requireUsable(c.itemId());
    if (c.lines() == null || c.lines().stream().noneMatch(l -> "INPUT".equals(l.role()))) {
      throw new BusinessException("PRD_BOM_INPUT_REQUIRED");
    }
    boolean disassembly = "DISASSEMBLY".equals(c.kind());
    if (disassembly) {
      BigDecimal shares = c.lines().stream().filter(l -> !"INPUT".equals(l.role())).map(l -> dec(l.costShare()))
          .reduce(BigDecimal.ZERO, BigDecimal::add);
      if (shares.compareTo(BigDecimal.ONE) != 0) {
        throw new BusinessException("PRD_COST_SHARES_INVALID", shares.toPlainString());
      }
    }
    Integer version = jdbc.queryForObject("SELECT coalesce(max(version), 0) + 1 FROM production.bom WHERE "
        + "company_id = ? "
        + "AND code = ?", Integer.class, companyId, c.code());
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO production.bom (id, company_id, code, name, kind, item_id, base_qty, version, created_by, "
        + "created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, c.code(), c.name(),
        disassembly ? "DISASSEMBLY" : "ASSEMBLY", c.itemId(), c.baseQty(), version, me(),
        Timestamp.from(Instant.now()));
    for (BomLine l : c.lines()) {
      if (l.itemId() != null) {
        items.requireUsable(l.itemId());
      }
      jdbc.update("INSERT INTO production.bom_line (id, bom_id, item_id, role, qty_per_base, weight_ratio, cost_share, "
          + "critical) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), id, l.itemId(), l.role(),
          l.qtyPerBase() == null ? BigDecimal.ZERO : l.qtyPerBase(), l.weightRatio(), l.costShare(),
          l.critical() == null || l.critical());
    }
    if (c.operations() != null) {
      for (BomOperation o : c.operations()) {
        jdbc.update("INSERT INTO production.bom_operation (id, bom_id, seq, name, workcenter_id, minutes_per_base) "
            + "VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(), id, o.seq(), o.name(), o.workcenterId(),
            o.minutesPerBase());
      }
    }
    audit.record("production", "Bom", c.code() + " v" + version, "CREATE", null, Map.of("lines", c.lines().size()),
        null, companyId);
    return id;
  }

  /** Validation by another user than the author (ratios drive consumption and costing); previous version archived. */
  public Map<String, Object> validateBom(UUID bomId) {
    access.require("production:bom:validate");
    Map<String, Object> b = row("bom", bomId);
    if (!"DRAFT".equals(b.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PRD_BOM_NOT_DRAFT", b.get("code"));
    }
    sod.assertDistinct("P2PR_BOM_APPROVAL", (String) b.get("created_by"), me());
    jdbc.update("UPDATE production.bom SET status = 'ARCHIVED' WHERE company_id = ? AND code = ? AND status = 'ACTIVE'",
        b.get("company_id"), b.get("code"));
    jdbc.update("UPDATE production.bom SET status = 'ACTIVE', validated_by = ?, validated_at = ? WHERE id = ?", me(),
        Timestamp.from(Instant.now()), bomId);
    audit.record("production", "Bom", b.get("code") + " v" + b.get("version"), "VALIDATE", Map.of("status", "DRAFT"),
        Map.of("status", "ACTIVE"), null, (UUID) b.get("company_id"));
    return bom(bomId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> bom(UUID bomId) {
    access.require("production:bom:read");
    Map<String, Object> b = describe(jdbc.queryForMap("SELECT * FROM production.bom WHERE id = ?", bomId));
    b.put("lines", jdbc.queryForList("SELECT * FROM production.bom_line WHERE bom_id = ? ORDER BY role, item_id", bomId)
        .stream().map(this::describe).toList());
    b.put("operations", jdbc.queryForList("SELECT o.*, w.code AS workcenter_code FROM production.bom_operation o JOIN "
        + "production.workcenter w ON w.id = o.workcenter_id WHERE o.bom_id = ? ORDER BY o.seq", bomId));
    return b;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> boms(UUID companyId) {
    access.require("production:bom:read");
    return jdbc.queryForList("SELECT * FROM production.bom WHERE company_id = ? AND status <> 'ARCHIVED' ORDER BY code",
        companyId).stream().map(this::describe).toList();
  }

  Map<String, Object> describe(Map<String, Object> r) {
    Map<String, Object> m = new LinkedHashMap<>(r);
    if (r.get("item_id") instanceof UUID item) {
      items.find(item).ifPresent(i -> {
        m.put("item_code", i.code());
        m.put("item_name", i.nameFr());
        m.put("stock_uom", i.stockUom());
      });
    }
    return m;
  }

  // ------------------------------------------------------------------ orders

  public UUID createOrder(UUID companyId, UUID bomId, BigDecimal qty, LocalDate start, String costCenter) {
    access.require("production:order:create");
    return create(companyId, bomId, qty, start, costCenter, null);
  }

  /**
   * Subcontracting order (PRO-097): same frozen BOM and launch controls, the components are issued to a validated
   * supplier and the agreed service (price per unit of the planned quantity) is capitalised in the outputs.
   */
  public UUID createSubcontractOrder(UUID companyId, UUID bomId, BigDecimal qty, LocalDate start, String costCenter,
      UUID subcontractorId, BigDecimal serviceUnitPrice, String reference) {
    access.require("production:subcontract:create");
    PartnerDirectory.PartnerView sub = partners.requireUsable(subcontractorId, "SUPPLIER");
    if (serviceUnitPrice == null || serviceUnitPrice.signum() < 0) {
      throw new BusinessException("PRD_SERVICE_PRICE_REQUIRED");
    }
    UUID id = create(companyId, bomId, qty, start, costCenter, "SUBCONTRACT " + sub.code());
    jdbc.update("UPDATE production.production_order SET subcontractor_id = ?, service_unit_price = ?, "
        + "subcontract_reference = ? WHERE id = ?", sub.id(), serviceUnitPrice, reference, id);
    audit.record("production", "ProductionOrder", id.toString(), "SUBCONTRACT", null, Map.of("subcontractor",
        sub.code(), "servicePrice", serviceUnitPrice.toPlainString()), null, companyId);
    return id;
  }

  private UUID create(UUID companyId, UUID bomId, BigDecimal qty, LocalDate start, String costCenter, String source) {
    Map<String, Object> b = row("bom", bomId);
    if (!"ACTIVE".equals(b.get("status")) || !companyId.equals(b.get("company_id"))) {
      throw new BusinessException("PRD_BOM_NOT_ACTIVE", b.get("code"));
    }
    if (qty == null || qty.signum() <= 0) {
      throw new BusinessException("PRD_QTY_INVALID");
    }
    BigDecimal factor = qty.divide((BigDecimal) b.get("base_qty"), 6, RoundingMode.HALF_UP);
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "PRODUCTION_ORDER", LocalDate.now());
    UUID workcenter = jdbc.queryForList("SELECT workcenter_id FROM production.bom_operation WHERE bom_id = ? ORDER BY "
        + "seq LIMIT 1", UUID.class, bomId).stream().findFirst().orElse(null);
    BigDecimal standardYield = jdbc.queryForObject("SELECT coalesce(sum(weight_ratio), 0) * 100 FROM "
        + "production.bom_line WHERE bom_id = ? AND role IN ('OUTPUT', 'BYPRODUCT')", BigDecimal.class, bomId);
    jdbc.update("INSERT INTO production.production_order (id, company_id, number, bom_id, item_id, kind, qty_planned, "
        + "planned_start, workcenter_id, cost_center, source, standard_yield_pct, created_by, created_at) VALUES "
        + "(?, ?, "
        + "?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number, bomId, b.get("item_id"), b.get("kind"), qty,
        start == null ? LocalDate.now() : start, workcenter, costCenter, source, standardYield, me(),
        Timestamp.from(Instant.now()));
    // frozen snapshot of the validated BOM (production cannot change the ratios)
    for (Map<String, Object> l : jdbc.queryForList("SELECT * FROM production.bom_line WHERE bom_id = ?", bomId)) {
      jdbc.update("INSERT INTO production.order_line (id, order_id, item_id, role, required_primary, weight_ratio, "
          + "cost_share, critical) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), id, l.get("item_id"),
          l.get("role"), ((BigDecimal) l.get("qty_per_base")).multiply(factor).setScale(3, RoundingMode.HALF_UP),
          l.get("weight_ratio"), l.get("cost_share"), l.get("critical"));
    }
    audit.record("production", "ProductionOrder", number, "CREATE", null, Map.of("bom", b.get("code"), "qty",
        qty.toPlainString()), null, companyId);
    return id;
  }

  /** Launch (PCI 2): another user than the creator; critical components must be available, then reserved FEFO. */
  public Map<String, Object> release(UUID orderId) {
    access.require("production:order:release");
    Map<String, Object> o = row("production_order", orderId);
    if (!"CREATED".equals(o.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PRD_ORDER_STATUS_INVALID", o.get("number"), o.get("status"));
    }
    sod.assertDistinct("P2PR_ORDER_LAUNCH", (String) o.get("created_by"), me());
    UUID company = (UUID) o.get("company_id");
    List<String> missing = new ArrayList<>();
    List<Map<String, Object>> inputs = jdbc.queryForList("SELECT * FROM production.order_line WHERE order_id = ? AND "
        + "role = 'INPUT'", orderId);
    for (Map<String, Object> l : inputs) {
      BigDecimal free = stock.available(company, (UUID) l.get("item_id")).stream()
          .map(StockService.StockLine::freePrimary).reduce(BigDecimal.ZERO, BigDecimal::add);
      if (Boolean.TRUE.equals(l.get("critical")) && free.compareTo((BigDecimal) l.get("required_primary")) < 0) {
        missing.add(items.find((UUID) l.get("item_id")).map(ItemCatalog.ItemView::code).orElse("?") + " ("
            + free.toPlainString() + " / " + ((BigDecimal) l.get("required_primary")).toPlainString() + ")");
      }
    }
    rules.enforce("PRD_MISSING_COMPONENTS", company, !missing.isEmpty(), o.get("number"), String.join(", ", missing));
    for (Map<String, Object> l : inputs) {
      BigDecimal free = stock.available(company, (UUID) l.get("item_id")).stream()
          .map(StockService.StockLine::freePrimary).reduce(BigDecimal.ZERO, BigDecimal::add);
      BigDecimal take = ((BigDecimal) l.get("required_primary")).min(free);
      if (take.signum() > 0) {
        stock.reserve(company, (UUID) l.get("item_id"), take, SOURCE, orderId.toString());
      }
    }
    jdbc.update("UPDATE production.production_order SET status = 'RELEASED', released_by = ?, released_at = ?, "
        + "version = version + 1 WHERE id = ?", me(), Timestamp.from(Instant.now()), orderId);
    audit.record("production", "ProductionOrder", (String) o.get("number"), "RELEASE", Map.of("status", "CREATED"),
        Map.of("status", "RELEASED"), null, company);
    return get(orderId);
  }

  private String wipAccount(UUID company) {
    return parameters.string("production.wip-account", company, "33");
  }

  /** Consumption of a lot (PCI 3): the reserved FEFO lot, weighed; posted to work in progress. */
  public Map<String, Object> consume(UUID orderId, UUID itemId, String lotNumber, UUID locationId,
      BigDecimal qtyPrimary, BigDecimal qtySecondary) {
    return consume(orderId, itemId, lotNumber, locationId, qtyPrimary, qtySecondary, null);
  }

  /** Consumption weighed on a connected scale: the reading's net weight replaces the typed weight. */
  public Map<String, Object> consume(UUID orderId, UUID itemId, String lotNumber, UUID locationId,
      BigDecimal qtyPrimary, BigDecimal typedWeight, UUID scaleReadingId) {
    access.require("production:consumption:create");
    Map<String, Object> o = row("production_order", orderId);
    if (!List.of("RELEASED", "IN_PROGRESS").contains(o.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PRD_ORDER_STATUS_INVALID", o.get("number"), o.get("status"));
    }
    UUID company = (UUID) o.get("company_id");
    BigDecimal weighed = scales.use(company, scaleReadingId, "OF " + o.get("number"));
    BigDecimal qtySecondary = weighed == null ? typedWeight : weighed;
    Map<String, Object> line = jdbc.queryForList("SELECT * FROM production.order_line WHERE order_id = ? AND "
        + "item_id = ? "
        + "AND role = 'INPUT' FOR UPDATE", orderId, itemId).stream().findFirst()
        .orElseThrow(() -> new BusinessException("PRD_NOT_A_COMPONENT"));
    StockService.LotView lot = stock.lotByNumber(company, itemId, lotNumber)
        .orElseThrow(() -> new BusinessException("PRD_LOT_UNKNOWN", lotNumber));
    StockService.Issued issued = stock.issue(company, itemId, lot.id(), locationId, qtyPrimary, qtySecondary, SOURCE,
        orderId.toString(), "OF " + o.get("number"));
    if (issued.value().signum() > 0) {
      ledger.post(new Ledger.PostingRequest(company, "PRODUCTION_CONSUMPTION", LocalDate.now(),
          (String) o.get("number"),
          "Consommation OF " + o.get("number"), null, null, Map.of("value", issued.value()),
          Map.of("wipAccount", wipAccount(company), "stockAccount", issued.stockAccount()), Map.of(), "production",
          "Consumption", issued.movementId().toString()));
    }
    BigDecimal weight = issued.qtySecondary() == null ? BigDecimal.ZERO : issued.qtySecondary();
    jdbc.update("INSERT INTO production.consumption (id, order_id, item_id, lot_id, lot_number, qty_primary, "
        + "qty_secondary, value, consumed_by, consumed_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
        orderId, itemId, lot.id(), lot.lotNumber(), issued.qtyPrimary(), issued.qtySecondary(), issued.value(), me(),
        Timestamp.from(Instant.now()));
    jdbc.update("UPDATE production.order_line SET done_primary = done_primary + ?, done_secondary = done_secondary "
        + "+ ?, "
        + "done_value = done_value + ? WHERE id = ?", issued.qtyPrimary(), weight, issued.value(), line.get("id"));
    jdbc.update("UPDATE production.production_order SET status = 'IN_PROGRESS', input_weight = input_weight + ?, "
        + "consumed_value = consumed_value + ?, version = version + 1 WHERE id = ?", weight, issued.value(), orderId);
    return get(orderId);
  }

  /**
   * Declaration (PCI 4/5): an output is received in quarantine (released by quality only) and valued at its cost
   * share of the consumed value; scrap and downtime are recorded with their reason.
   */
  public Map<String, Object> declare(UUID orderId, Declaration d) {
    access.require("production:declaration:create");
    Map<String, Object> o = row("production_order", orderId);
    if (!"IN_PROGRESS".equals(o.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PRD_ORDER_STATUS_INVALID", o.get("number"), o.get("status"));
    }
    UUID company = (UUID) o.get("company_id");
    String kind = d.kind() == null ? "OUTPUT" : d.kind();
    UUID decl = UUID.randomUUID();
    if ("DOWNTIME".equals(kind) || "SCRAP".equals(kind)) {
      if (d.reason() == null || d.reason().trim().length() < 5) {
        throw new BusinessException("REASON_REQUIRED");
      }
      jdbc.update("INSERT INTO production.declaration (id, order_id, kind, item_id, qty_primary, qty_secondary, "
          + "minutes, "
          + "reason, declared_by, declared_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", decl, orderId, kind, d.itemId(),
          d.qtyPrimary(), d.qtySecondary(), d.minutes(), d.reason(), me(), Timestamp.from(Instant.now()));
      if ("SCRAP".equals(kind)) {
        jdbc.update("UPDATE production.production_order SET scrap_weight = scrap_weight + ? WHERE id = ?",
            d.qtySecondary() == null ? dec(d.qtyPrimary()) : d.qtySecondary(), orderId);
      }
      return get(orderId);
    }
    Map<String, Object> line = jdbc.queryForList("SELECT * FROM production.order_line WHERE order_id = ? AND "
        + "item_id = ? "
        + "AND role IN ('OUTPUT', 'BYPRODUCT') FOR UPDATE", orderId, d.itemId()).stream().findFirst()
        .orElseThrow(() -> new BusinessException("PRD_NOT_AN_OUTPUT"));
    ItemCatalog.ItemView item = items.requireUsable(d.itemId());
    BigDecimal weighed = scales.use(company, d.scaleReadingId(), "OF " + o.get("number"));
    DualQuantity q = items.checkDualQuantity(d.itemId(), new DualQuantity(d.qtyPrimary(), weighed == null
        ? d.qtySecondary() : weighed));
    BigDecimal weight = q.secondary() == null ? q.primary() : q.secondary();
    BigDecimal service = serviceShare(o, line, weight);
    if (service.signum() > 0) {
      ledger.post(new Ledger.PostingRequest(company, "PRODUCTION_SUBCONTRACT", LocalDate.now(),
          (String) o.get("number"), "Sous-traitance OF " + o.get("number"), (UUID) o.get("subcontractor_id"), null,
          Map.of("value", service), Map.of("wipAccount", wipAccount(company), "accrualAccount",
              parameters.string("production.subcontract-accrual-account", company, "408")), Map.of(), "production",
          "Subcontract", decl.toString()));
      jdbc.update("UPDATE production.production_order SET service_value = service_value + ?, consumed_value = "
          + "consumed_value + ? WHERE id = ?", service, service, orderId);
    }
    BigDecimal value = outputValue(o, line, weight);
    String lotNumber = o.get("number") + "-" + (jdbc.queryForObject("SELECT count(*) FROM production.declaration WHERE "
        + "order_id = ? AND kind = 'OUTPUT'", Long.class, orderId) + 1);
    String account = stockAccount(company, item);
    UUID lot = stock.receive(new StockService.Receipt(company, d.itemId(), lotNumber, null, LocalDate.now(), null,
        q.primary(), q.secondary(), value, account, "QUARANTINE", "PRODUCTION", (String) o.get("number"), null, SOURCE,
        orderId + "/" + decl));
    if (value.signum() > 0) {
      ledger.post(new Ledger.PostingRequest(company, "PRODUCTION_OUTPUT", LocalDate.now(), (String) o.get("number"),
          "Production OF " + o.get("number"), null, null, Map.of("value", value),
          Map.of("stockAccount", account, "wipAccount", wipAccount(company)), Map.of(), "production", "Output",
          decl.toString()));
    }
    jdbc.update("INSERT INTO production.declaration (id, order_id, kind, item_id, lot_id, lot_number, qty_primary, "
        + "qty_secondary, value, declared_by, declared_at) VALUES (?, ?, 'OUTPUT', ?, ?, ?, ?, ?, ?, ?, "
        + "?)", decl, orderId,
        d.itemId(), lot, lotNumber, q.primary(), q.secondary(), value, me(), Timestamp.from(Instant.now()));
    jdbc.update("UPDATE production.order_line SET done_primary = done_primary + ?, done_secondary = done_secondary "
        + "+ ?, "
        + "done_value = done_value + ? WHERE id = ?", q.primary(), weight, value, line.get("id"));
    jdbc.update("UPDATE production.production_order SET output_weight = output_weight + ?, output_value = output_value "
        + "+ ?, version = version + 1 WHERE id = ?", weight, value, orderId);
    return get(orderId);
  }

  /** Part of the expected outputs that a declared weight represents, for its cost share. */
  private static BigDecimal costPart(Map<String, Object> order, Map<String, Object> line, BigDecimal weight) {
    BigDecimal share = line.get("cost_share") == null ? BigDecimal.ONE : (BigDecimal) line.get("cost_share");
    BigDecimal ratio = line.get("weight_ratio") == null ? BigDecimal.ONE : (BigDecimal) line.get("weight_ratio");
    BigDecimal input = (BigDecimal) order.get("input_weight");
    BigDecimal expected = input.signum() == 0 ? weight : input.multiply(ratio);
    BigDecimal part = expected.signum() == 0 ? BigDecimal.ONE : weight.divide(expected, 6, RoundingMode.HALF_UP)
        .min(BigDecimal.ONE.add(new BigDecimal("0.2")));
    return share.multiply(part);
  }

  /** Subcontracting service accrued with an output: the agreed total times the output's cost part. */
  private static BigDecimal serviceShare(Map<String, Object> order, Map<String, Object> line, BigDecimal weight) {
    BigDecimal price = (BigDecimal) order.get("service_unit_price");
    if (order.get("subcontractor_id") == null || price == null) {
      return BigDecimal.ZERO;
    }
    BigDecimal total = price.multiply((BigDecimal) order.get("qty_planned"));
    BigDecimal remaining = total.subtract((BigDecimal) order.get("service_value")).max(BigDecimal.ZERO);
    return total.multiply(costPart(order, line, weight)).min(remaining).setScale(2, RoundingMode.HALF_UP);
  }

  /** Value of an output: its cost share of the consumed value (materials and accrued service, joint costing). */
  private BigDecimal outputValue(Map<String, Object> order, Map<String, Object> line, BigDecimal weight) {
    BigDecimal materials = ((BigDecimal) order.get("consumed_value")).subtract((BigDecimal) order.get(
        "service_value"));
    BigDecimal price = (BigDecimal) order.get("service_unit_price");
    BigDecimal service = order.get("subcontractor_id") == null || price == null ? BigDecimal.ZERO
        : price.multiply((BigDecimal) order.get("qty_planned"));
    return materials.add(service).multiply(costPart(order, line, weight)).setScale(2, RoundingMode.HALF_UP);
  }

  String stockAccount(UUID company, ItemCatalog.ItemView item) {
    String map = parameters.string("production.stock-accounts", company,
        "PRODUIT:355,SOUSPRODUIT:358,MATIERE:31,DEFAULT:355");
    String fallback = "355";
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

  /** End of production (PCI 4): the loss not declared as scrap must stay within the tolerance. */
  public Map<String, Object> complete(UUID orderId) {
    access.require("production:declaration:create");
    Map<String, Object> o = row("production_order", orderId);
    if (!"IN_PROGRESS".equals(o.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PRD_ORDER_STATUS_INVALID", o.get("number"), o.get("status"));
    }
    UUID company = (UUID) o.get("company_id");
    BigDecimal input = (BigDecimal) o.get("input_weight");
    if (((BigDecimal) o.get("output_weight")).signum() == 0) {
      throw new BusinessException("PRD_NO_OUTPUT", o.get("number"));
    }
    BigDecimal unexplained = input.subtract((BigDecimal) o.get("output_weight")).subtract((BigDecimal) o.get(
        "scrap_weight"));
    BigDecimal pct = input.signum() == 0 ? BigDecimal.ZERO : unexplained.multiply(BigDecimal.valueOf(100))
        .divide(input, 3, RoundingMode.HALF_UP);
    rules.enforceMax("PRD_UNDECLARED_LOSS", company, pct.abs(), o.get("number"), pct.toPlainString());
    stock.cancelReservations(SOURCE, orderId.toString());
    jdbc.update("UPDATE production.production_order SET status = 'COMPLETED', completed_by = ?, completed_at = ?, "
        + "version = version + 1 WHERE id = ?", me(), Timestamp.from(Instant.now()), orderId);
    audit.record("production", "ProductionOrder", (String) o.get("number"), "COMPLETE", Map.of("status", "IN_PROGRESS"),
        Map.of("status", "COMPLETED", "undeclaredLossPct", pct.toPlainString()), null, company);
    return get(orderId);
  }

  /** Financial closing (PCI 6) by management control: yield, variance between consumed and produced values. */
  public Map<String, Object> close(UUID orderId) {
    access.require("production:costing:validate");
    Map<String, Object> o = row("production_order", orderId);
    if (!"COMPLETED".equals(o.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PRD_ORDER_STATUS_INVALID", o.get("number"), o.get("status"));
    }
    UUID company = (UUID) o.get("company_id");
    BigDecimal input = (BigDecimal) o.get("input_weight");
    BigDecimal yield = input.signum() == 0 ? null : ((BigDecimal) o.get("output_weight")).multiply(BigDecimal.valueOf(
        100)).divide(input, 3, RoundingMode.HALF_UP);
    BigDecimal variance = ((BigDecimal) o.get("consumed_value")).subtract((BigDecimal) o.get("output_value"));
    if (variance.signum() != 0) {
      String cc = (String) o.get("cost_center");
      ledger.post(new Ledger.PostingRequest(company, "PRODUCTION_VARIANCE", LocalDate.now(), (String) o.get("number"),
          "Écart OF " + o.get("number"), null, null, Map.of("loss", variance.max(BigDecimal.ZERO), "gain",
              variance.negate().max(BigDecimal.ZERO)), Map.of("wipAccount", wipAccount(company), "varianceAccount",
              parameters.string("production.variance-account", company, "603")),
          cc == null || cc.isBlank() ? Map.of() : Map.of("CC", cc), "production", "Variance", orderId.toString()));
    }
    jdbc.update("UPDATE production.production_order SET status = 'CLOSED', closed_by = ?, closed_at = ?, variance = ?, "
        + "yield_pct = ?, version = version + 1 WHERE id = ?", me(), Timestamp.from(Instant.now()), variance, yield,
        orderId);
    audit.record("production", "ProductionOrder", (String) o.get("number"), "CLOSE", Map.of("status", "COMPLETED"),
        Map.of("status", "CLOSED", "yield", String.valueOf(yield), "variance", variance.toPlainString()), null,
        company);
    events.publishEvent(new ProductionEvents.OrderClosed(company, orderId, (String) o.get("number")));
    return get(orderId);
  }

  // ------------------------------------------------------------------ queries and genealogy

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID orderId) {
    access.require("production:order:read");
    Map<String, Object> o = describe(jdbc.queryForMap("SELECT * FROM production.production_order WHERE id = ?",
        orderId));
    o.put("bom_code", jdbc.queryForObject("SELECT code || ' v' || version FROM production.bom WHERE id = "
        + "?", String.class,
        o.get("bom_id")));
    o.put("lines", jdbc.queryForList("SELECT * FROM production.order_line WHERE order_id = ? ORDER BY role, item_id",
        orderId).stream().map(this::describe).toList());
    o.put("consumptions", jdbc.queryForList("SELECT * FROM production.consumption WHERE order_id = ? ORDER BY "
        + "consumed_at", orderId).stream().map(this::describe).toList());
    o.put("declarations", jdbc.queryForList("SELECT * FROM production.declaration WHERE order_id = ? ORDER BY "
        + "declared_at", orderId).stream().map(this::describe).toList());
    if (o.get("subcontractor_id") != null) {
      partners.find((UUID) o.get("subcontractor_id")).ifPresent(p -> o.put("subcontractor_name", p.code() + " — "
          + p.legalName()));
    }
    return o;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, int page, int size) {
    access.require("production:order:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    String st = status == null ? "" : status;
    long total = jdbc.queryForObject("SELECT count(*) FROM production.production_order WHERE company_id = ? AND (? "
        + "= '' "
        + "OR status = ?)", Long.class, companyId, st, st);
    return new PageResponse<>(jdbc.queryForList("SELECT * FROM production.production_order WHERE company_id = ? AND "
        + "(? = '' OR status = ?) ORDER BY planned_start DESC, number DESC LIMIT ? OFFSET ?", companyId, st, st, s,
        (long) p * s).stream().map(this::describe).toList(), p, s, total, (int) ((total + s - 1) / s));
  }

  /** Genealogy of a lot: upstream (lots consumed to make it) and downstream (lots made from it) (SCE-025). */
  @Transactional(readOnly = true)
  public Map<String, Object> genealogy(UUID lotId) {
    access.require("production:order:read");
    List<Map<String, Object>> upstream = jdbc.queryForList("SELECT o.number AS order_number, c.item_id, c.lot_id, "
        + "c.lot_number, c.qty_primary, c.qty_secondary FROM production.declaration d JOIN "
        + "production.production_order o "
        + "ON o.id = d.order_id JOIN production.consumption c ON c.order_id = d.order_id WHERE d.lot_id = ?", lotId)
        .stream().map(this::describe).toList();
    List<Map<String, Object>> downstream = jdbc.queryForList("SELECT o.number AS order_number, d.item_id, d.lot_id, "
        + "d.lot_number, d.qty_primary, d.qty_secondary FROM production.consumption c JOIN "
        + "production.production_order o "
        + "ON o.id = c.order_id JOIN production.declaration d ON d.order_id = c.order_id AND d.kind = 'OUTPUT' WHERE "
        + "c.lot_id = ?", lotId).stream().map(this::describe).toList();
    return Map.of("upstream", upstream, "downstream", downstream);
  }

  /** Yield and variance analysis of closed orders (SCE-026). */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> yields(UUID companyId, LocalDate from, LocalDate to) {
    access.require("production:costing:read");
    return jdbc.queryForList("SELECT o.number, o.item_id, o.input_weight, o.output_weight, o.scrap_weight, "
        + "o.yield_pct, "
        + "o.standard_yield_pct, o.yield_pct - o.standard_yield_pct AS yield_gap, o.consumed_value, o.output_value, "
        + "o.variance, o.closed_at FROM production.production_order o WHERE o.company_id = ? AND o.status = 'CLOSED' "
        + "AND o.closed_at::date BETWEEN ? AND ? ORDER BY o.closed_at DESC LIMIT 500", companyId,
        from == null ? LocalDate.now().minusMonths(1) : from, to == null ? LocalDate.now() : to).stream()
        .map(this::describe).toList();
  }

  // ------------------------------------------------------------------ ProductionPlans (planning)

  @Override
  @Transactional(readOnly = true)
  public Optional<BomView> activeBomFor(UUID companyId, UUID itemId) {
    return jdbc.queryForList("SELECT * FROM production.bom WHERE company_id = ? AND status = 'ACTIVE' AND (item_id = ? "
        + "OR id IN (SELECT bom_id FROM production.bom_line WHERE item_id = ? AND role = 'OUTPUT')) ORDER BY "
        + "(item_id = ?) DESC LIMIT 1", companyId, itemId, itemId, itemId).stream().findFirst().map(b -> {
          UUID id = (UUID) b.get("id");
          List<Component> inputs = jdbc.queryForList("SELECT item_id, qty_per_base FROM production.bom_line WHERE "
              + "bom_id = ? AND role = 'INPUT'", id).stream().map(r -> new Component((UUID) r.get("item_id"),
                  (BigDecimal) r.get("qty_per_base"))).toList();
          List<Operation> ops = jdbc.queryForList("SELECT o.workcenter_id, w.code, o.minutes_per_base, w.hours_per_day "
              + "FROM production.bom_operation o JOIN production.workcenter w ON w.id = o.workcenter_id WHERE "
              + "o.bom_id = ? ORDER BY o.seq", id).stream().map(r -> new Operation((UUID) r.get("workcenter_id"),
                  (String) r.get("code"), (BigDecimal) r.get("minutes_per_base"), (BigDecimal) r.get("hours_per_day")))
              .toList();
          return new BomView(id, (UUID) b.get("item_id"), (String) b.get("kind"), (BigDecimal) b.get("base_qty"),
              inputs, ops);
        });
  }

  @Override
  @Transactional(readOnly = true)
  public List<OpenOrder> openOrders(UUID companyId) {
    return jdbc.query("SELECT id, number, item_id, qty_planned, planned_start, status FROM production.production_order "
        + "WHERE company_id = ? AND status IN ('CREATED', 'RELEASED', 'IN_PROGRESS') ORDER BY planned_start", (rs, i) ->
          new OpenOrder(rs.getObject("id", UUID.class), rs.getString("number"), rs.getObject("item_id", UUID.class),
              rs.getBigDecimal("qty_planned"), rs.getObject("planned_start", LocalDate.class), rs.getString("status")),
        companyId);
  }

  @Override
  public void reschedule(UUID orderId, LocalDate start, LocalDate end) {
    jdbc.update("UPDATE production.production_order SET planned_start = ?, planned_end = ?, version = version + 1 "
        + "WHERE "
        + "id = ? AND status IN ('CREATED', 'RELEASED')", start, end, orderId);
  }

  @Override
  public UUID createFromPlan(UUID companyId, UUID bomId, BigDecimal qty, LocalDate start, String source) {
    return create(companyId, bomId, qty, start, null, source);
  }
}
