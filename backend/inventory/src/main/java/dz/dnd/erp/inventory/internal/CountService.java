package dz.dnd.erp.inventory.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.masterdata.DualQuantity;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Physical counts (SCE-014 cycle counts, SCE-022 annual inventory): the expected quantities are frozen when the
 * session opens and hidden to counters in a blind count; counted quantities are synchronised from mobile
 * terminals idempotently (client reference); the validation is done by another user than the counters
 * (SoD INV_ADJUSTMENT), under a value threshold (rule INV_ADJUSTMENT_VALUE), and posts the differences.
 */
@Service
@Transactional
public class CountService {

  /** A counted quantity: either an existing line, or an item × lot × location found during the count. */
  public record CountEntry(UUID lineId, UUID itemId, String lotNumber, UUID locationId, BigDecimal countedPrimary,
      BigDecimal countedSecondary, String clientRef) {
  }

  private final JdbcTemplate jdbc;
  private final StockLedger stock;
  private final ItemCatalog items;
  private final LogisticsDirectory logistics;
  private final Ledger ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final Parameters parameters;

  CountService(JdbcTemplate jdbc, StockLedger stock, ItemCatalog items, LogisticsDirectory logistics, Ledger ledger,
      AccessControl access, SegregationOfDuties sod, ControlRules rules, NumberingService numbering,
      AuditTrail audit, Parameters parameters) {
    this.parameters = parameters;
    this.jdbc = jdbc;
    this.stock = stock;
    this.items = items;
    this.logistics = logistics;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.numbering = numbering;
    this.audit = audit;
  }

  private Map<String, Object> session(UUID id, boolean lock) {
    return jdbc.queryForList("SELECT * FROM inventory.count_session WHERE id = ?" + (lock ? " FOR UPDATE" : ""), id)
        .stream().findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND",
            "CountSession", id));
  }

  /** Opens a count on a warehouse (optionally one zone): the book quantities are frozen. */
  public UUID open(UUID companyId, UUID warehouseId, String zoneCode, String kind, boolean blind) {
    access.require("inventory:count:create");
    logistics.warehouse(warehouseId).filter(w -> w.companyId().equals(companyId))
        .orElseThrow(() -> new BusinessException("INV_LOCATION_UNKNOWN", String.valueOf(warehouseId)));
    String k = kind == null ? "CYCLE" : kind;
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "STOCK_COUNT", LocalDate.now());
    jdbc.update("INSERT INTO inventory.count_session (id, company_id, number, kind, warehouse_id, zone_code, blind, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number, k, warehouseId,
        zoneCode == null || zoneCode.isBlank() ? null : zoneCode, blind, stock.me(), Timestamp.from(Instant.now()));
    int lines = 0;
    for (LogisticsDirectory.LocationView loc : logistics.locationsOfWarehouse(warehouseId)) {
      if (zoneCode != null && !zoneCode.isBlank() && !zoneCode.equals(loc.zoneCode())) {
        continue;
      }
      lines += jdbc.update("INSERT INTO inventory.count_line (id, session_id, item_id, lot_id, location_id, "
          + "expected_primary, expected_secondary) SELECT gen_random_uuid(), ?, item_id, lot_id, location_id, "
          + "qty_primary, qty_secondary FROM inventory.stock_balance WHERE location_id = ? AND qty_primary > 0", id,
          loc.id());
    }
    audit.record("inventory", "CountSession", number, "OPEN", null, Map.of("kind", k, "lines", lines, "blind", blind),
        null, companyId);
    return id;
  }

  /** Records counted quantities (mobile synchronisation: an entry already applied is ignored). */
  public Map<String, Object> record(UUID sessionId, List<CountEntry> entries) {
    access.require("inventory:count:update");
    Map<String, Object> s = session(sessionId, true);
    if (!"OPEN".equals(s.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_COUNT_CLOSED", s.get("number"));
    }
    UUID company = (UUID) s.get("company_id");
    int applied = 0;
    int duplicates = 0;
    for (CountEntry e : entries) {
      if (e.clientRef() != null && !jdbc.queryForList("SELECT 1 FROM inventory.count_line WHERE session_id = ? AND "
          + "client_ref = ?", Integer.class, sessionId, e.clientRef()).isEmpty()) {
        duplicates++;
        continue;
      }
      UUID lineId = e.lineId();
      UUID itemId = e.itemId();
      if (lineId == null) {
        if (itemId == null || e.locationId() == null) {
          throw new BusinessException("INV_COUNT_LINE_UNKNOWN");
        }
        ItemCatalog.ItemView item = items.requireUsable(itemId);
        if (item.lotManaged() && (e.lotNumber() == null || e.lotNumber().isBlank())) {
          throw new BusinessException("INV_LOT_REQUIRED", item.code());
        }
        UUID lot = stock.lotFor(company, itemId, e.lotNumber(), null, null, "AVAILABLE", "COUNT", (String) s.get(
            "number"), null);
        lineId = jdbc.queryForList("SELECT id FROM inventory.count_line WHERE session_id = ? AND item_id = ? AND "
            + "lot_id = ? AND location_id = ?", UUID.class, sessionId, itemId, lot, e.locationId()).stream()
            .findFirst().orElse(null);
        if (lineId == null) {
          lineId = UUID.randomUUID();
          jdbc.update("INSERT INTO inventory.count_line (id, session_id, item_id, lot_id, location_id, "
              + "expected_primary, expected_secondary) VALUES (?, ?, ?, ?, ?, 0, 0)", lineId, sessionId, itemId, lot,
              e.locationId());
        }
      } else {
        itemId = jdbc.queryForList("SELECT item_id FROM inventory.count_line WHERE id = ? AND session_id = ?",
            UUID.class, lineId, sessionId).stream().findFirst()
            .orElseThrow(() -> new BusinessException("INV_COUNT_LINE_UNKNOWN"));
      }
      DualQuantity q = e.countedPrimary().signum() == 0 ? new DualQuantity(BigDecimal.ZERO, BigDecimal.ZERO)
          : items.checkDualQuantity(itemId, new DualQuantity(e.countedPrimary(), e.countedSecondary()));
      jdbc.update("UPDATE inventory.count_line SET counted_primary = ?, counted_secondary = ?, counted_by = ?, "
          + "counted_at = ?, client_ref = coalesce(?, client_ref) WHERE id = ?", q.primary(),
          q.secondary() == null ? BigDecimal.ZERO : q.secondary(), stock.me(), Timestamp.from(Instant.now()),
          e.clientRef(), lineId);
      applied++;
    }
    return Map.of("applied", applied, "duplicates", duplicates);
  }

  /** Lines of a count; in a blind count the book quantities are hidden until validation. */
  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID sessionId) {
    access.require("inventory:count:read");
    Map<String, Object> s = new LinkedHashMap<>(session(sessionId, false));
    boolean hide = Boolean.TRUE.equals(s.get("blind")) && "OPEN".equals(s.get("status"))
        && !access.has("inventory:adjustment:validate");
    List<Map<String, Object>> lines = new ArrayList<>();
    for (Map<String, Object> l : jdbc.queryForList("SELECT cl.*, l.lot_number, l.expiry_date FROM "
        + "inventory.count_line cl JOIN inventory.lot l ON l.id = cl.lot_id WHERE cl.session_id = ? ORDER BY "
        + "cl.location_id, l.lot_number", sessionId)) {
      Map<String, Object> row = new LinkedHashMap<>(l);
      logistics.location((UUID) l.get("location_id")).ifPresent(v -> row.put("location_code", v.code()));
      if (hide) {
        row.remove("expected_primary");
        row.remove("expected_secondary");
      }
      lines.add(row);
    }
    s.put("lines", stock.describe(lines));
    s.put("blindHidden", hide);
    return s;
  }

  /** Validation: posts the differences between counted and book quantities. */
  public Map<String, Object> validate(UUID sessionId, String costCenter) {
    access.require("inventory:adjustment:validate");
    Map<String, Object> s = session(sessionId, true);
    if (!"OPEN".equals(s.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "INV_COUNT_CLOSED", s.get("number"));
    }
    UUID company = (UUID) s.get("company_id");
    List<Map<String, Object>> all = jdbc.queryForList("SELECT * FROM inventory.count_line WHERE session_id = ?",
        sessionId);
    long uncounted = all.stream().filter(l -> l.get("counted_primary") == null).count();
    // an annual inventory covers every line; a cycle count may leave lines uncounted (not adjusted) unless configured
    boolean allRequired = "ANNUAL".equals(s.get("kind"))
        || parameters.bool("inventory.count.cycle-requires-all-lines", company, false);
    if (uncounted > 0 && (allRequired || uncounted == all.size())) {
      throw new BusinessException("INV_COUNT_INCOMPLETE", uncounted);
    }
    List<Map<String, Object>> lines = all.stream().filter(l -> l.get("counted_primary") != null).toList();
    Set<String> counters = new LinkedHashSet<>();
    lines.forEach(l -> counters.add((String) l.get("counted_by")));
    counters.add((String) s.get("created_by"));
    for (String counter : counters) {
      sod.assertDistinct("INV_ADJUSTMENT", counter, stock.me());
    }
    // value of the differences at the current average cost, checked against the threshold before any change
    BigDecimal absolute = BigDecimal.ZERO;
    for (Map<String, Object> l : lines) {
      BigDecimal diff = diff(l);
      if (diff.signum() != 0) {
        absolute = absolute.add(stock.unitCost(company, (UUID) l.get("item_id")).multiply(basisQty(company, l, diff))
            .abs());
      }
    }
    if (!access.has("inventory:adjustment:admin")) {
      rules.enforceMax("INV_ADJUSTMENT_VALUE", company, absolute.setScale(2, java.math.RoundingMode.HALF_UP),
          s.get("number"));
    }
    Map<String, BigDecimal[]> byAccount = new HashMap<>();
    int adjusted = 0;
    for (Map<String, Object> l : lines) {
      BigDecimal diffP = diff(l);
      BigDecimal diffS = ((BigDecimal) l.get("counted_secondary")).subtract((BigDecimal) l.get("expected_secondary"));
      if (diffP.signum() == 0 && diffS.signum() == 0) {
        continue;
      }
      UUID item = (UUID) l.get("item_id");
      UUID lot = (UUID) l.get("lot_id");
      UUID location = (UUID) l.get("location_id");
      String account = stock.stockAccount(company, item);
      BigDecimal value;
      if (diffP.signum() > 0 || (diffP.signum() == 0 && diffS.signum() > 0)) {
        value = stock.unitCost(company, item).multiply(basisQty(company, l, diffP))
            .setScale(2, java.math.RoundingMode.HALF_UP);
        stock.add(company, item, lot, location, diffP, diffS.max(BigDecimal.ZERO));
        stock.valueIn(company, item, diffP, diffS, value, account);
        byAccount.computeIfAbsent(account, a -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO})[1] =
            byAccount.get(account)[1].add(value);
      } else {
        BigDecimal outP = diffP.negate();
        BigDecimal outS = diffS.negate().max(BigDecimal.ZERO);
        stock.remove(item, lot, location, outP, outS, BigDecimal.ZERO);
        value = stock.valueOut(company, item, outP, outS);
        byAccount.computeIfAbsent(account, a -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO})[0] =
            byAccount.get(account)[0].add(value);
        value = value.negate();
      }
      stock.movement(company, "ADJUSTMENT", item, lot, location, location, diffP, diffS, value, "CountSession",
          sessionId.toString(), "Inventaire " + s.get("number"), null);
      adjusted++;
    }
    BigDecimal net = BigDecimal.ZERO;
    for (Map.Entry<String, BigDecimal[]> e : byAccount.entrySet()) {
      BigDecimal loss = e.getValue()[0];
      BigDecimal gain = e.getValue()[1];
      net = net.add(gain).subtract(loss);
      if (loss.signum() > 0 || gain.signum() > 0) {
        ledger.post(new Ledger.PostingRequest(company, "INVENTORY_ADJUSTMENT", LocalDate.now(), (String) s.get(
            "number"), "Écarts d’inventaire " + s.get("number"), null, null, Map.of("loss", loss, "gain", gain),
            Map.of("stockAccount", e.getKey()), StockLedger.cc(costCenter), "inventory", "CountSession",
            sessionId + "/" + e.getKey()));
      }
    }
    jdbc.update("UPDATE inventory.count_session SET status = 'VALIDATED', validated_by = ?, validated_at = ?, "
        + "adjustment_value = ? WHERE id = ?", stock.me(), Timestamp.from(Instant.now()), net, sessionId);
    audit.record("inventory", "CountSession", (String) s.get("number"), "VALIDATE", Map.of("status", "OPEN"),
        Map.of("status", "VALIDATED", "adjusted", adjusted, "value", net.toPlainString()), null, company);
    return Map.of("adjustedLines", adjusted, "netValue", net, "absoluteValue", absolute);
  }

  private static BigDecimal diff(Map<String, Object> l) {
    return ((BigDecimal) l.get("counted_primary")).subtract((BigDecimal) l.get("expected_primary"));
  }

  /** Quantity on the valuation basis of the item (real weight for catch-weight items). */
  private BigDecimal basisQty(UUID company, Map<String, Object> l, BigDecimal diffPrimary) {
    String basis = jdbc.queryForList("SELECT basis FROM inventory.item_cost WHERE company_id = ? AND item_id = ?",
        String.class, company, l.get("item_id")).stream().findFirst().orElse("PRIMARY");
    if ("SECONDARY".equals(basis)) {
      return ((BigDecimal) l.get("counted_secondary")).subtract((BigDecimal) l.get("expected_secondary"));
    }
    return diffPrimary;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, int page, int size) {
    access.require("inventory:count:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM inventory.count_session WHERE company_id = ?", Long.class,
        companyId);
    return new PageResponse<>(jdbc.queryForList("SELECT cs.*, (SELECT count(*) FROM inventory.count_line cl WHERE "
        + "cl.session_id = cs.id) AS lines, (SELECT count(*) FROM inventory.count_line cl WHERE cl.session_id = cs.id "
        + "AND cl.counted_primary IS NOT NULL) AS counted FROM inventory.count_session cs WHERE cs.company_id = ? "
        + "ORDER BY cs.created_at DESC LIMIT ? OFFSET ?", companyId, s, (long) p * s), p, s, total,
        (int) ((total + s - 1) / s));
  }
}
