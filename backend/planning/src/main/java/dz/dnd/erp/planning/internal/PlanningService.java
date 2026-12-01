package dz.dnd.erp.planning.internal;

import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.production.ProductionPlans;
import dz.dnd.erp.sales.SalesOrders;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Planning (P2Pr PCI 0/1): forecasts entered by sales, MRP (net requirements = forecasts + open orders − available
 * stock − open production orders; MAKE orders exploded one level into BUY suggestions), capacity load of the work
 * centres against their capacity, validation by the planner only (overload refused without a motivated override)
 * which firms the MAKE orders; finite-capacity forward scheduling of the open production orders.
 */
@Service
@Transactional
public class PlanningService {

  public record ForecastLine(UUID itemId, LocalDate period, BigDecimal qty) {
  }

  private final JdbcTemplate jdbc;
  private final ProductionPlans production;
  private final SalesOrders sales;
  private final StockService stock;
  private final ItemCatalog items;
  private final AccessControl access;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final Notifications notifications;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  PlanningService(JdbcTemplate jdbc, ProductionPlans production, SalesOrders sales, StockService stock,
      ItemCatalog items, AccessControl access, ControlRules rules, Parameters parameters, NumberingService numbering,
      Notifications notifications, AuditTrail audit, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.production = production;
    this.sales = sales;
    this.stock = stock;
    this.items = items;
    this.access = access;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.notifications = notifications;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  // ------------------------------------------------------------------ forecasts (sales formulate the need)

  public void saveForecasts(UUID companyId, List<ForecastLine> lines) {
    access.require("planning:forecast:create");
    for (ForecastLine l : lines) {
      items.requireUsable(l.itemId());
      jdbc.update("INSERT INTO planning.forecast (id, company_id, item_id, period, qty, entered_by, updated_at) VALUES "
          + "(?, ?, ?, ?, ?, ?, ?) ON CONFLICT (company_id, item_id, period) DO UPDATE SET qty = EXCLUDED.qty, "
          + "entered_by = EXCLUDED.entered_by, updated_at = EXCLUDED.updated_at", UUID.randomUUID(), companyId,
          l.itemId(), l.period().withDayOfMonth(1), l.qty(), me(), Timestamp.from(Instant.now()));
    }
    audit.record("planning", "Forecast", companyId.toString(), "SAVE", null, Map.of("lines", lines.size()), null,
        companyId);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> forecasts(UUID companyId) {
    access.require("planning:forecast:read");
    return describe(jdbc.queryForList("SELECT * FROM planning.forecast WHERE company_id = ? AND period >= "
        + "date_trunc('month', current_date) ORDER BY period, item_id LIMIT 1000", companyId));
  }

  // ------------------------------------------------------------------ MRP

  /** Net requirements run up to the horizon; proposes MAKE / BUY orders with their work-centre load. */
  public UUID run(UUID companyId, LocalDate horizon) {
    access.require("planning:mrp:create");
    LocalDate to = horizon == null ? LocalDate.now().plusMonths(1) : horizon;
    int maxAge = parameters.integer("planning.forecast-max-age-days", companyId, 45);
    Long stale = jdbc.queryForObject("SELECT count(*) FROM planning.forecast WHERE company_id = ? AND period <= ? AND "
        + "period >= date_trunc('month', current_date) AND updated_at < now() - make_interval(days => ?)", Long.class,
        companyId, to, maxAge);
    rules.enforce("PLN_FORECAST_STALE", companyId, stale > 0, stale, maxAge);
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO planning.mrp_run (id, company_id, number, horizon_to, stale_forecasts, run_by, run_at) "
        + "VALUES (?, ?, ?, ?, ?, ?, ?)", id, companyId, numbering.next(companyId, "MRP_RUN", LocalDate.now()), to,
        stale.intValue(), me(), Timestamp.from(Instant.now()));
    Map<UUID, BigDecimal> gross = new LinkedHashMap<>();
    for (Map<String, Object> f : jdbc.queryForList("SELECT item_id, sum(qty) AS qty FROM planning.forecast WHERE "
        + "company_id = ? AND period >= date_trunc('month', current_date) AND period <= ? GROUP BY item_id", companyId,
        to)) {
      gross.merge((UUID) f.get("item_id"), (BigDecimal) f.get("qty"), BigDecimal::add);
    }
    for (UUID item : List.copyOf(gross.keySet())) {
      gross.merge(item, sales.openDemand(companyId, item, to), BigDecimal::add);
    }
    Map<UUID, BigDecimal> scheduled = new LinkedHashMap<>();
    production.openOrders(companyId).forEach(o -> scheduled.merge(o.itemId(), o.qtyPlanned(), BigDecimal::add));
    // Multi-level explosion: items are planned by low-level code (deepest use in any BOM), so the dependent demand of
    // every parent is known before a component is netted. No depth limit; a BOM cycle is refused.
    Map<UUID, Integer> lowLevel = new LinkedHashMap<>();
    Map<UUID, Optional<ProductionPlans.BomView>> boms = new HashMap<>();
    for (UUID item : gross.keySet()) {
      lowLevelCodes(companyId, item, 0, new ArrayDeque<>(), lowLevel, boms);
    }
    List<UUID> order = new ArrayList<>(lowLevel.keySet());
    order.sort(Comparator.comparing(lowLevel::get));
    for (UUID item : order) {
      BigDecimal demand = gross.getOrDefault(item, BigDecimal.ZERO);
      if (demand.signum() > 0) {
        plan(id, companyId, item, demand, scheduled, to, gross, boms.get(item));
      }
    }
    int overloaded = (int) capacity(id).stream().filter(c -> Boolean.TRUE.equals(c.get("overloaded"))).count();
    jdbc.update("UPDATE planning.mrp_run SET overloaded_days = ? WHERE id = ?", overloaded, id);
    audit.record("planning", "MrpRun", id.toString(), "RUN", null, Map.of("items", gross.size(), "overloaded",
        overloaded), null, companyId);
    return id;
  }

  private void lowLevelCodes(UUID company, UUID item, int level, Deque<UUID> path, Map<UUID, Integer> lowLevel,
      Map<UUID, Optional<ProductionPlans.BomView>> boms) {
    if (path.contains(item)) {
      throw new BusinessException("PLN_BOM_CYCLE", item);
    }
    Integer known = lowLevel.get(item);
    if (known != null && known >= level) {
      return;
    }
    lowLevel.put(item, level);
    Optional<ProductionPlans.BomView> bom = boms.computeIfAbsent(item, i -> production.activeBomFor(company, i)
        .filter(b -> "ASSEMBLY".equals(b.kind())));
    path.push(item);
    bom.ifPresent(b -> b.inputs().forEach(c -> lowLevelCodes(company, c.itemId(), level + 1, path, lowLevel, boms)));
    path.pop();
  }

  private BigDecimal plan(UUID runId, UUID company, UUID item, BigDecimal gross, Map<UUID, BigDecimal> scheduled,
      LocalDate due, Map<UUID, BigDecimal> dependent, Optional<ProductionPlans.BomView> assembly) {
    BigDecimal available = stock.available(company, item).stream().map(StockService.StockLine::freePrimary)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal sched = scheduled.getOrDefault(item, BigDecimal.ZERO);
    BigDecimal net = gross.subtract(available).subtract(sched);
    if (net.signum() <= 0) {
      return net;
    }
    var bom = assembly;
    String kind = bom.isPresent() ? "MAKE" : "BUY";
    BigDecimal load = BigDecimal.ZERO;
    UUID workcenter = null;
    if (bom.isPresent()) {
      BigDecimal factor = net.divide(bom.get().baseQty(), 6, RoundingMode.HALF_UP);
      for (ProductionPlans.Operation op : bom.get().operations()) {
        load = load.add(op.minutesPerBase().multiply(factor).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
        workcenter = workcenter == null ? op.workcenterId() : workcenter;
      }
      if (dependent != null) {
        for (ProductionPlans.Component c : bom.get().inputs()) {
          dependent.merge(c.itemId(), c.qtyPerBase().multiply(factor).setScale(3, RoundingMode.UP), BigDecimal::add);
        }
      }
    }
    jdbc.update("INSERT INTO planning.planned_order (id, run_id, item_id, kind, gross, available, scheduled, qty, "
        + "due_date, bom_id, workcenter_id, load_hours) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
        runId, item, kind, gross, available, sched, net, due, bom.map(ProductionPlans.BomView::id).orElse(null),
        workcenter, load);
    return net;
  }

  /** Load per work centre and day (open production orders + planned MAKE orders of the run) against capacity. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> capacity(UUID runId) {
    Map<String, Object> run = jdbc.queryForMap("SELECT * FROM planning.mrp_run WHERE id = ?", runId);
    UUID company = (UUID) run.get("company_id");
    Map<String, BigDecimal[]> load = new TreeMap<>();
    Map<UUID, BigDecimal> capacityOf = new LinkedHashMap<>();
    Map<UUID, String> codeOf = new LinkedHashMap<>();
    for (ProductionPlans.OpenOrder o : production.openOrders(company)) {
      production.activeBomFor(company, o.itemId()).ifPresent(b -> {
        BigDecimal factor = o.qtyPlanned().divide(b.baseQty(), 6, RoundingMode.HALF_UP);
        for (ProductionPlans.Operation op : b.operations()) {
          capacityOf.put(op.workcenterId(), op.hoursPerDay());
          codeOf.put(op.workcenterId(), op.workcenterCode());
          add(load, op.workcenterId() + "|" + o.plannedStart(), op.minutesPerBase().multiply(factor)
              .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
        }
      });
    }
    for (Map<String, Object> p : jdbc.queryForList("SELECT * FROM planning.planned_order WHERE run_id = ? AND kind = "
        + "'MAKE' AND workcenter_id IS NOT NULL", runId)) {
      UUID wc = (UUID) p.get("workcenter_id");
      production.activeBomFor(company, (UUID) p.get("item_id")).ifPresent(b -> b.operations().forEach(op -> {
        capacityOf.put(op.workcenterId(), op.hoursPerDay());
        codeOf.put(op.workcenterId(), op.workcenterCode());
      }));
      add(load, wc + "|" + ((java.sql.Date) p.get("due_date")).toLocalDate().minusDays(1), (BigDecimal) p.get(
          "load_hours"));
    }
    List<Map<String, Object>> out = new ArrayList<>();
    load.forEach((key, v) -> {
      String[] k = key.split("\\|");
      UUID wc = UUID.fromString(k[0]);
      BigDecimal cap = capacityOf.getOrDefault(wc, BigDecimal.ZERO);
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("workcenter_id", wc);
      m.put("workcenter_code", codeOf.get(wc));
      m.put("day", k[1]);
      m.put("load_hours", v[0]);
      m.put("capacity_hours", cap);
      m.put("overloaded", v[0].compareTo(cap) > 0);
      out.add(m);
    });
    return out;
  }

  private static void add(Map<String, BigDecimal[]> load, String key, BigDecimal hours) {
    load.computeIfAbsent(key, k -> new BigDecimal[] {BigDecimal.ZERO})[0] = load.get(key)[0].add(hours);
  }

  /** Validation by the planner (PCI 0/1): an overload needs a motivated override; MAKE orders become firm orders. */
  public Map<String, Object> validate(UUID runId, String overrideReason) {
    access.require("planning:mrp:validate");
    Map<String, Object> run = jdbc.queryForList("SELECT * FROM planning.mrp_run WHERE id = ? FOR UPDATE", runId)
        .stream().findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "MrpRun",
            runId));
    if (!"PROPOSED".equals(run.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PLN_RUN_NOT_PROPOSED", run.get("number"));
    }
    UUID company = (UUID) run.get("company_id");
    long overloaded = capacity(runId).stream().filter(c -> Boolean.TRUE.equals(c.get("overloaded"))).count();
    boolean motivated = overrideReason != null && overrideReason.trim().length() >= 10;
    rules.enforce("PLN_CAPACITY_EXCEEDED", company, overloaded > 0 && !motivated, run.get("number"), overloaded);
    int firmed = 0;
    List<String> buy = new ArrayList<>();
    for (Map<String, Object> p : jdbc.queryForList("SELECT * FROM planning.planned_order WHERE run_id = ?", runId)) {
      if ("MAKE".equals(p.get("kind")) && p.get("bom_id") != null) {
        UUID order = production.createFromPlan(company, (UUID) p.get("bom_id"), (BigDecimal) p.get("qty"),
            ((java.sql.Date) p.get("due_date")).toLocalDate().minusDays(1), "MRP " + run.get("number"));
        jdbc.update("UPDATE planning.planned_order SET production_order_id = ? WHERE id = ?", order, p.get("id"));
        firmed++;
      } else {
        buy.add(items.find((UUID) p.get("item_id")).map(ItemCatalog.ItemView::code).orElse("?") + " × "
            + ((BigDecimal) p.get("qty")).stripTrailingZeros().toPlainString());
      }
    }
    if (!buy.isEmpty()) {
      notifications.notifyRole("BUYER", "PLANNING", "Besoins d’achat du CBN " + run.get("number"),
          String.join(", ", buy), "/planning");
    }
    jdbc.update("UPDATE planning.mrp_run SET status = 'VALIDATED', validated_by = ?, validated_at = ?, override_reason "
        + "= ? WHERE id = ?", me(), Timestamp.from(Instant.now()), overrideReason, runId);
    audit.record("planning", "MrpRun", (String) run.get("number"), "VALIDATE", Map.of("status", "PROPOSED"),
        Map.of("status", "VALIDATED", "firmed", firmed), overrideReason, company);
    return get(runId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID runId) {
    access.require("planning:mrp:read");
    Map<String, Object> run = new LinkedHashMap<>(jdbc.queryForMap("SELECT * FROM planning.mrp_run WHERE id = ?",
        runId));
    run.put("orders", describe(jdbc.queryForList("SELECT * FROM planning.planned_order WHERE run_id = ? ORDER BY kind, "
        + "item_id", runId)));
    run.put("capacity", capacity(runId));
    return run;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> runs(UUID companyId, int page, int size) {
    access.require("planning:mrp:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM planning.mrp_run WHERE company_id = ?", Long.class,
        companyId);
    return new PageResponse<>(jdbc.queryForList("SELECT * FROM planning.mrp_run WHERE company_id = ? ORDER BY run_at "
        + "DESC LIMIT ? OFFSET ?", companyId, s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }

  // ------------------------------------------------------------------ finite-capacity scheduling (APS)

  /**
   * Forward scheduling of the open orders not started, by planned start: each order is placed on its first work
   * centre from today, filling the daily capacity; {@code apply} moves the planned dates.
   */
  public List<Map<String, Object>> schedule(UUID companyId, boolean apply) {
    access.require(apply ? "planning:schedule:update" : "planning:schedule:read");
    Map<UUID, LocalDate> dayOf = new LinkedHashMap<>();
    Map<UUID, BigDecimal> usedOf = new LinkedHashMap<>();
    List<Map<String, Object>> out = new ArrayList<>();
    for (ProductionPlans.OpenOrder o : production.openOrders(companyId)) {
      if ("IN_PROGRESS".equals(o.status())) {
        continue;
      }
      var bom = production.activeBomFor(companyId, o.itemId());
      if (bom.isEmpty() || bom.get().operations().isEmpty()) {
        continue;
      }
      ProductionPlans.Operation op = bom.get().operations().get(0);
      BigDecimal hours = bom.get().operations().stream().map(x -> x.minutesPerBase().multiply(o.qtyPlanned())
          .divide(bom.get().baseQty(), 6, RoundingMode.HALF_UP).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP))
          .reduce(BigDecimal.ZERO, BigDecimal::add);
      LocalDate day = dayOf.getOrDefault(op.workcenterId(), LocalDate.now());
      BigDecimal used = usedOf.getOrDefault(op.workcenterId(), BigDecimal.ZERO);
      LocalDate start = day;
      BigDecimal remaining = hours;
      while (remaining.signum() > 0) {
        BigDecimal free = op.hoursPerDay().subtract(used);
        if (free.signum() <= 0) {
          day = day.plusDays(1);
          used = BigDecimal.ZERO;
          if (remaining.equals(hours)) {
            start = day;
          }
          continue;
        }
        BigDecimal take = free.min(remaining);
        used = used.add(take);
        remaining = remaining.subtract(take);
      }
      dayOf.put(op.workcenterId(), day);
      usedOf.put(op.workcenterId(), used);
      if (apply) {
        production.reschedule(o.id(), start, day);
      }
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("order_id", o.id());
      m.put("number", o.number());
      m.put("workcenter_code", op.workcenterCode());
      m.put("hours", hours);
      m.put("start", start.toString());
      m.put("end", day.toString());
      out.add(m);
    }
    return out;
  }

  private List<Map<String, Object>> describe(List<Map<String, Object>> rows) {
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> r : rows) {
      Map<String, Object> m = new LinkedHashMap<>(r);
      items.find((UUID) r.get("item_id")).ifPresent(i -> {
        m.put("item_code", i.code());
        m.put("item_name", i.nameFr());
      });
      out.add(m);
    }
    return out;
  }
}
