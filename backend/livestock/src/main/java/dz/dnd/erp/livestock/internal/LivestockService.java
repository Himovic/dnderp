package dz.dnd.erp.livestock.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.inventory.StockService;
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
 * Live animals: purchase with a health certificate (each animal identified by its ear tag, cost at the live weight
 * price), weighings, veterinary inspections and treatments (withdrawal period), mortality, live sales and slaughter.
 * Only animals inspected FIT within the ante-mortem delay and out of any withdrawal period can be slaughtered (rule
 * LIV_ANTE_MORTEM_REQUIRED); the slaughter creates a carcass lot in stock (traceability tag → carcass → cuts) and
 * moves the value from the livestock account to stock.
 */
@Service
@Transactional
public class LivestockService {

  public record AnimalEntry(String tag, String species, String sex, String breed, BigDecimal weight) {
  }

  public record PurchaseCommand(UUID supplierId, LocalDate date, BigDecimal pricePerKg, String healthCertificate,
      String origin, UUID penId, List<AnimalEntry> animals) {
  }

  public record SlaughterLine(UUID animalId, BigDecimal carcassWeight) {
  }

  public record SaleCommand(UUID customerId, BigDecimal pricePerKg, String costCenter, List<UUID> animalIds) {
  }

  private final JdbcTemplate jdbc;
  private final StockService stock;
  private final ItemCatalog items;
  private final PartnerDirectory partners;
  private final Ledger ledger;
  private final TaxEngine tax;
  private final AccessControl access;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  LivestockService(JdbcTemplate jdbc, StockService stock, ItemCatalog items, PartnerDirectory partners, Ledger ledger,
      TaxEngine tax, AccessControl access, ControlRules rules, Parameters parameters, NumberingService numbering,
      AuditTrail audit, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.stock = stock;
    this.items = items;
    this.partners = partners;
    this.ledger = ledger;
    this.tax = tax;
    this.access = access;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  private String livestockAccount(UUID company) {
    return parameters.string("livestock.account", company, "37");
  }

  private Map<String, Object> animal(UUID id) {
    return jdbc.queryForList("SELECT * FROM livestock.animal WHERE id = ? FOR UPDATE", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Animal", id));
  }

  public UUID addPen(UUID companyId, String code, String name, int capacity) {
    access.require("livestock:config:admin");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO livestock.pen (id, company_id, code, name, capacity) VALUES (?, ?, ?, ?, "
        + "?)", id, companyId,
        code, name, capacity);
    return id;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> pens(UUID companyId) {
    access.require("livestock:animal:read");
    return jdbc.queryForList("SELECT p.*, (SELECT count(*) FROM livestock.animal a WHERE a.pen_id = p.id AND "
        + "a.status = "
        + "'IN_PEN') AS occupancy FROM livestock.pen p WHERE p.company_id = ? ORDER BY p.code", companyId);
  }

  /** Purchase of live animals: health certificate mandatory, unique tags, pen capacity, posted to the livestock. */
  public UUID purchase(UUID companyId, PurchaseCommand c) {
    access.require("livestock:purchase:create");
    PartnerDirectory.PartnerView supplier = partners.requireUsable(c.supplierId(), "SUPPLIER");
    if (c.healthCertificate() == null || c.healthCertificate().isBlank()) {
      throw new BusinessException("LIV_HEALTH_CERTIFICATE_REQUIRED");
    }
    if (c.animals() == null || c.animals().isEmpty()) {
      throw new BusinessException("INV_LINES_REQUIRED");
    }
    if (c.penId() != null) {
      Map<String, Object> pen = jdbc.queryForMap("SELECT p.capacity, (SELECT count(*) FROM livestock.animal a WHERE "
          + "a.pen_id = p.id AND a.status = 'IN_PEN') AS occupancy FROM livestock.pen p WHERE p.id = ?", c.penId());
      if (((Number) pen.get("occupancy")).intValue() + c.animals().size() > ((Number) pen.get("capacity")).intValue()) {
        throw new BusinessException("LIV_PEN_FULL");
      }
    }
    LocalDate date = c.date() == null ? LocalDate.now() : c.date();
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "LIVESTOCK_PURCHASE", date);
    BigDecimal weight = c.animals().stream().map(AnimalEntry::weight).reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal value = weight.multiply(c.pricePerKg()).setScale(2, RoundingMode.HALF_UP);
    jdbc.update("INSERT INTO livestock.purchase (id, company_id, number, supplier_id, purchase_date, price_per_kg, "
        + "head_count, live_weight, value, health_certificate, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, "
        + "?, ?, "
        + "?, ?, ?)", id, companyId, number, supplier.id(), date, c.pricePerKg(), c.animals().size(), weight, value,
        c.healthCertificate().trim(), me(), Timestamp.from(Instant.now()));
    for (AnimalEntry a : c.animals()) {
      if (!jdbc.queryForList("SELECT 1 FROM livestock.animal WHERE company_id = ? AND tag = "
          + "?", Integer.class, companyId,
          a.tag()).isEmpty()) {
        throw new BusinessException(HttpStatus.CONFLICT, "LIV_TAG_DUPLICATE", a.tag());
      }
      UUID animal = UUID.randomUUID();
      jdbc.update("INSERT INTO livestock.animal (id, company_id, tag, species, sex, breed, origin, purchase_id, "
          + "pen_id, "
          + "entry_date, entry_weight, last_weight, cost) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", animal,
          companyId, a.tag().trim(), a.species() == null ? "BOVINE" : a.species(), a.sex(), a.breed(), c.origin(), id,
          c.penId(), date, a.weight(), a.weight(),
          a.weight().multiply(c.pricePerKg()).setScale(2, RoundingMode.HALF_UP));
      event(animal, "WEIGHING", a.weight(), null, "Pesée d’entrée", null);
    }
    String entry = ledger.post(new Ledger.PostingRequest(companyId, "LIVESTOCK_PURCHASE", date, number,
        "Achat de bétail " + number + " — " + supplier.legalName(), supplier.id(), date.plusDays(
            supplier.paymentTermsDays()), Map.of("value", value),
        Map.of("livestockAccount", livestockAccount(companyId)),
        Map.of(), "livestock", "LivestockPurchase", id.toString())).number();
    jdbc.update("UPDATE livestock.purchase SET entry_number = ? WHERE id = ?", entry, id);
    audit.record("livestock", "Purchase", number, "CREATE", null, Map.of("heads", c.animals().size(), "value",
        value.toPlainString()), c.healthCertificate(), companyId);
    return id;
  }

  private void event(UUID animal, String kind, BigDecimal weight, String result, String notes, LocalDate withdrawal) {
    jdbc.update("INSERT INTO livestock.animal_event (id, animal_id, kind, at, weight, result, notes, withdrawal_until, "
        + "recorded_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), animal, kind, Timestamp.from(
            Instant.now()), weight, result, notes, withdrawal, me());
  }

  public Map<String, Object> weigh(UUID animalId, BigDecimal weight) {
    access.require("livestock:animal:update");
    Map<String, Object> a = animal(animalId);
    requireInPen(a);
    jdbc.update("UPDATE livestock.animal SET last_weight = ?, version = version + 1 WHERE id = ?", weight, animalId);
    event(animalId, "WEIGHING", weight, null, null, null);
    return get(animalId);
  }

  /** Veterinary inspection (ante-mortem) or treatment with its withdrawal period, by quality / veterinarian. */
  public Map<String, Object> inspect(UUID animalId, String result, String notes, Integer withdrawalDays) {
    access.require("livestock:inspection:create");
    Map<String, Object> a = animal(animalId);
    requireInPen(a);
    if (withdrawalDays != null && withdrawalDays > 0) {
      event(animalId, "TREATMENT", null, null, notes, LocalDate.now().plusDays(withdrawalDays));
    } else {
      if (!"FIT".equals(result) && !"UNFIT".equals(result)) {
        throw new BusinessException("LIV_INSPECTION_RESULT_REQUIRED");
      }
      event(animalId, "INSPECTION", null, result, notes, null);
    }
    return get(animalId);
  }

  /** Death: the animal leaves the herd, its cost is a loss (reason mandatory). */
  public Map<String, Object> death(UUID animalId, String reason, String costCenter) {
    access.require("livestock:animal:update");
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Map<String, Object> a = animal(animalId);
    requireInPen(a);
    UUID company = (UUID) a.get("company_id");
    BigDecimal cost = (BigDecimal) a.get("cost");
    jdbc.update("UPDATE livestock.animal SET status = 'DEAD', exit_date = current_date, exit_ref = ?, version = "
        + "version + "
        + "1 WHERE id = ?", reason, animalId);
    event(animalId, "DEATH", null, null, reason, null);
    if (cost.signum() > 0) {
      ledger.post(new Ledger.PostingRequest(company, "LIVESTOCK_LOSS", LocalDate.now(), (String) a.get("tag"),
          "Mortalité " + a.get("tag"), null, null, Map.of("value", cost), Map.of("livestockAccount",
              livestockAccount(company), "lossAccount", parameters.string("livestock.loss-account", company, "658")),
          costCenter == null || costCenter.isBlank() ? Map.of() : Map.of("CC", costCenter), "livestock", "Death",
          animalId.toString()));
    }
    audit.record("livestock", "Animal", (String) a.get("tag"), "DEATH", Map.of("status", "IN_PEN"),
        Map.of("status", "DEAD"), reason, company);
    return get(animalId);
  }

  private static void requireInPen(Map<String, Object> a) {
    if (!"IN_PEN".equals(a.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "LIV_ANIMAL_NOT_IN_PEN", a.get("tag"), a.get("status"));
    }
  }

  /** Why an animal cannot be slaughtered (empty when it can): FIT ante-mortem within the delay, no withdrawal. */
  String slaughterBlock(UUID animalId, UUID company) {
    int hours = parameters.integer("livestock.ante-mortem-hours", company, 24);
    List<String> last = jdbc.queryForList("SELECT result FROM livestock.animal_event WHERE animal_id = ? AND kind = "
        + "'INSPECTION' AND at >= now() - make_interval(hours => ?) ORDER BY at DESC LIMIT 1", String.class, animalId,
        hours);
    if (last.isEmpty()) {
      return "inspection ante-mortem manquante";
    }
    if (!"FIT".equals(last.get(0))) {
      return "inapte";
    }
    if (!jdbc.queryForList("SELECT 1 FROM livestock.animal_event WHERE animal_id = ? AND kind = 'TREATMENT' AND "
        + "withdrawal_until > current_date", Integer.class, animalId).isEmpty()) {
      return "délai d’attente médicamenteux";
    }
    return "";
  }

  /**
   * Slaughter batch: each animal must be slaughterable; the carcass lot (catch weight: one carcass per head) enters
   * the stock in quarantine (quality release) at the cost of the animals; yield = carcass / live weight.
   */
  public Map<String, Object> slaughter(UUID companyId, UUID carcassItemId, List<SlaughterLine> lines) {
    access.require("livestock:slaughter:create");
    if (lines == null || lines.isEmpty()) {
      throw new BusinessException("INV_LINES_REQUIRED");
    }
    items.requireUsable(carcassItemId);
    List<String> blocked = new ArrayList<>();
    BigDecimal live = BigDecimal.ZERO;
    BigDecimal carcass = BigDecimal.ZERO;
    BigDecimal value = BigDecimal.ZERO;
    List<Map<String, Object>> animals = new ArrayList<>();
    for (SlaughterLine l : lines) {
      Map<String, Object> a = animal(l.animalId());
      requireInPen(a);
      String why = slaughterBlock(l.animalId(), companyId);
      if (!why.isEmpty()) {
        blocked.add(a.get("tag") + " (" + why + ")");
      }
      live = live.add((BigDecimal) a.get("last_weight"));
      carcass = carcass.add(l.carcassWeight());
      value = value.add((BigDecimal) a.get("cost"));
      animals.add(a);
    }
    rules.enforce("LIV_ANTE_MORTEM_REQUIRED", companyId, !blocked.isEmpty(), String.join(", ", blocked));
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "SLAUGHTER", LocalDate.now());
    BigDecimal yield = carcass.multiply(BigDecimal.valueOf(100)).divide(live, 3, RoundingMode.HALF_UP);
    String account = parameters.string("livestock.carcass-stock-account", companyId, "31");
    UUID lot = stock.receive(new StockService.Receipt(companyId, carcassItemId, number, null, LocalDate.now(), null,
        BigDecimal.valueOf(lines.size()), carcass, value, account, "QUARANTINE", "SLAUGHTER", number, null, "Slaughter",
        id.toString()));
    jdbc.update("INSERT INTO livestock.slaughter (id, company_id, number, slaughter_date, carcass_item_id, head_count, "
        + "live_weight, carcass_weight, yield_pct, value, lot_id, lot_number, created_by, created_at) VALUES (?, ?, "
        + "?, ?, "
        + "?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number, LocalDate.now(), carcassItemId, lines.size(), live,
        carcass, yield, value, lot, number, me(), Timestamp.from(Instant.now()));
    for (int i = 0; i < lines.size(); i++) {
      jdbc.update("INSERT INTO livestock.slaughter_line (slaughter_id, animal_id, carcass_weight) VALUES (?, ?, ?)", id,
          lines.get(i).animalId(), lines.get(i).carcassWeight());
      jdbc.update("UPDATE livestock.animal SET status = 'SLAUGHTERED', exit_date = current_date, exit_ref = ?, "
          + "version = version + 1 WHERE id = ?", number, animals.get(i).get("id"));
    }
    if (value.signum() > 0) {
      ledger.post(new Ledger.PostingRequest(companyId, "LIVESTOCK_TRANSFER", LocalDate.now(), number, "Abattage "
          + number, null, null, Map.of("value", value), Map.of("stockAccount", account, "livestockAccount",
              livestockAccount(companyId)), Map.of(), "livestock", "Slaughter", id.toString()));
    }
    audit.record("livestock", "Slaughter", number, "CREATE", null, Map.of("heads", lines.size(), "yield",
        yield.toPlainString()), null, companyId);
    return slaughterBatch(id);
  }

  /** Live sale (heads at a price per kg of live weight): invoice and cost of the animals posted. */
  public Map<String, Object> sell(UUID companyId, SaleCommand c) {
    access.require("livestock:sale:create");
    PartnerDirectory.PartnerView customer = partners.requireUsable(c.customerId(), "CUSTOMER");
    BigDecimal live = BigDecimal.ZERO;
    BigDecimal cost = BigDecimal.ZERO;
    List<Map<String, Object>> animals = new ArrayList<>();
    for (UUID a : c.animalIds()) {
      Map<String, Object> row = animal(a);
      requireInPen(row);
      if (!jdbc.queryForList("SELECT 1 FROM livestock.animal_event WHERE animal_id = ? AND kind = 'TREATMENT' AND "
          + "withdrawal_until > current_date", Integer.class, a).isEmpty()) {
        throw new BusinessException("LIV_WITHDRAWAL_PERIOD", row.get("tag"));
      }
      live = live.add((BigDecimal) row.get("last_weight"));
      cost = cost.add((BigDecimal) row.get("cost"));
      animals.add(row);
    }
    BigDecimal net = live.multiply(c.pricePerKg()).setScale(2, RoundingMode.HALF_UP);
    BigDecimal vat = tax.vatOnNet(parameters.string("livestock.sale-vat", companyId, "TVA9"), net, LocalDate.now())
        .vat();
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "LIVESTOCK_SALE", LocalDate.now());
    String entry = ledger.post(new Ledger.PostingRequest(companyId, "LIVESTOCK_SALE", LocalDate.now(), number,
        "Vente de vif " + number + " — " + customer.legalName(), customer.id(), LocalDate.now().plusDays(
            customer.paymentTermsDays()), Map.of("gross", net.add(vat), "net", net, "vat", vat, "cost", cost),
        Map.of("revenueAccount", parameters.string("livestock.revenue-account", companyId, "700"), "costAccount",
            parameters.string("livestock.cost-account", companyId, "600"), "livestockAccount",
            livestockAccount(companyId)), c.costCenter() == null || c.costCenter().isBlank() ? Map.of()
            : Map.of("CC", c.costCenter()), "livestock", "LivestockSale", id.toString())).number();
    jdbc.update("INSERT INTO livestock.sale (id, company_id, number, customer_id, sale_date, head_count, live_weight, "
        + "price_per_kg, net, vat, cost, entry_number, created_by, created_at) VALUES (?, ?, ?, ?, current_date, ?, "
        + "?, ?, "
        + "?, ?, ?, ?, ?, "
        + "?)", id, companyId, number, customer.id(), animals.size(), live, c.pricePerKg(), net, vat, cost,
        entry, me(), Timestamp.from(Instant.now()));
    for (Map<String, Object> a : animals) {
      jdbc.update("UPDATE livestock.animal SET status = 'SOLD', exit_date = current_date, exit_ref = ?, version = "
          + "version + 1 WHERE id = ?", number, a.get("id"));
    }
    audit.record("livestock", "Sale", number, "CREATE", null, Map.of("heads", animals.size(), "net",
        net.toPlainString()), null, companyId);
    return jdbc.queryForMap("SELECT * FROM livestock.sale WHERE id = ?", id);
  }

  // ------------------------------------------------------------------ queries

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID animalId) {
    access.require("livestock:animal:read");
    Map<String, Object> a = new LinkedHashMap<>(jdbc.queryForMap("SELECT * FROM livestock.animal WHERE id = ?",
        animalId));
    a.put("events", jdbc.queryForList("SELECT * FROM livestock.animal_event WHERE animal_id = ? ORDER BY "
        + "at", animalId));
    a.put("slaughterable", "IN_PEN".equals(a.get("status")) && slaughterBlock(animalId,
        (UUID) a.get("company_id")).isEmpty());
    jdbc.queryForList("SELECT s.number, s.lot_id, s.lot_number FROM livestock.slaughter_line l JOIN "
        + "livestock.slaughter "
        + "s ON s.id = l.slaughter_id WHERE l.animal_id = ?", animalId).stream().findFirst()
        .ifPresent(s -> a.put("carcass", s));
    return a;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> animals(UUID companyId, String status, String tag, int page, int size) {
    access.require("livestock:animal:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    String st = status == null ? "" : status;
    String t = tag == null ? "" : tag;
    long total = jdbc.queryForObject("SELECT count(*) FROM livestock.animal WHERE company_id = ? AND (? = '' OR "
        + "status = "
        + "?) AND (? = '' OR tag ILIKE '%' || ? || '%')", Long.class, companyId, st, st, t, t);
    return new PageResponse<>(jdbc.queryForList("SELECT a.*, p.code AS pen_code, (SELECT e.result FROM "
        + "livestock.animal_event e WHERE e.animal_id = a.id AND e.kind = 'INSPECTION' ORDER BY e.at DESC LIMIT 1) AS "
        + "last_inspection FROM livestock.animal a LEFT JOIN livestock.pen p ON p.id = a.pen_id WHERE a.company_id = ? "
        + "AND (? = '' OR a.status = ?) AND (? = '' OR a.tag ILIKE '%' || ? || '%') ORDER BY a.entry_date DESC, a.tag "
        + "LIMIT ? OFFSET ?", companyId, st, st, t, t, s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> slaughterBatch(UUID id) {
    access.require("livestock:slaughter:read");
    Map<String, Object> s = new LinkedHashMap<>(jdbc.queryForMap("SELECT * FROM livestock.slaughter WHERE id = ?", id));
    s.put("animals", jdbc.queryForList("SELECT a.tag, a.species, a.last_weight, l.carcass_weight FROM "
        + "livestock.slaughter_line l JOIN livestock.animal a ON a.id = l.animal_id WHERE l.slaughter_id = ?", id));
    return s;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> slaughters(UUID companyId) {
    access.require("livestock:slaughter:read");
    return jdbc.queryForList("SELECT * FROM livestock.slaughter WHERE company_id = ? ORDER BY created_at DESC LIMIT "
        + "200",
        companyId);
  }
}
