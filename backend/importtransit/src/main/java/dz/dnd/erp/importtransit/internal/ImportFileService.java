package dz.dnd.erp.importtransit.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.importtransit.ImportEvents;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.purchasing.PurchaseOrders;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Import files: banking domiciliation, shipments, mandatory documents, customs clearance (duties and
 * deductible import VAT), landed costs allocated to the received order lines by value, weight or quantity
 * and capitalised in stock. Closing a file publishes the landed unit costs for inventory valuation.
 */
@Service
@Transactional
public class ImportFileService {

  public record FileCommand(UUID purchaseOrderId, String incoterm, String currency, BigDecimal invoiceAmountFx,
      String paymentMode, String domiciliationBank, String domiciliationNumber, LocalDate domiciliationDate) {
  }

  public record ShipmentCommand(String transportMode, String billOfLading, String vessel, String portLoading,
      String portDischarge, String containers, LocalDate etd, LocalDate eta) {
  }

  public record DeclarationCommand(String number, LocalDate date, String customsOffice, BigDecimal customsValue,
      BigDecimal duties, BigDecimal importVat, BigDecimal otherTaxes, UUID brokerId) {
  }

  public record CostCommand(String kind, String label, BigDecimal amount, String allocationKey, UUID partnerId,
      String counterAccount, String reference) {
  }

  private final JdbcTemplate jdbc;
  private final PurchaseOrders orders;
  private final PartnerDirectory partners;
  private final Ledger ledger;
  private final AccessControl access;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final CurrentUserProvider users;
  private final ApplicationEventPublisher events;

  ImportFileService(JdbcTemplate jdbc, PurchaseOrders orders, PartnerDirectory partners, Ledger ledger,
      AccessControl access, ControlRules rules, Parameters parameters, NumberingService numbering, AuditTrail audit,
      CurrentUserProvider users, ApplicationEventPublisher events) {
    this.jdbc = jdbc;
    this.orders = orders;
    this.partners = partners;
    this.ledger = ledger;
    this.access = access;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.users = users;
    this.events = events;
  }

  private String me() {
    return users.require().username();
  }

  private static Timestamp now() {
    return Timestamp.from(Instant.now());
  }

  private Map<String, Object> file(UUID id, boolean lock) {
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM importtransit.import_file WHERE id = ?"
        + (lock ? " FOR UPDATE" : ""), id);
    if (rows.isEmpty()) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "ImportFile", id);
    }
    return rows.get(0);
  }

  private static void requireStatus(Map<String, Object> f, String... allowed) {
    if (!Arrays.asList(allowed).contains((String) f.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "IMP_FILE_STATUS_INVALID", f.get("number"), f.get("status"));
    }
  }

  // ------------------------------------------------------------------ file

  public UUID create(UUID companyId, FileCommand c) {
    access.require("importtransit:file:create");
    PurchaseOrders.OrderView po = orders.find(c.purchaseOrderId())
        .filter(o -> o.companyId().equals(companyId) && !"CANCELLED".equals(o.status()))
        .orElseThrow(() -> new BusinessException("IMP_ORDER_INVALID"));
    if (c.invoiceAmountFx() == null || c.invoiceAmountFx().signum() <= 0) {
      throw new BusinessException("IMP_AMOUNT_REQUIRED");
    }
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "IMPORT_FILE", LocalDate.now());
    jdbc.update("INSERT INTO importtransit.import_file (id, company_id, number, po_id, supplier_id, incoterm, "
        + "currency, "
        + "invoice_amount_fx, payment_mode, domiciliation_bank, domiciliation_number, domiciliation_date, created_by, "
        + "created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number, po.id(),
        po.supplierId(), c.incoterm(), c.currency(), c.invoiceAmountFx(), c.paymentMode(), c.domiciliationBank(),
        c.domiciliationNumber(), c.domiciliationDate(), me(), now());
    audit.record("importtransit", "ImportFile", number, "CREATE", null, Map.of("order", po.number(),
        "incoterm", c.incoterm(), "amount", c.invoiceAmountFx().toPlainString() + " " + c.currency()), null,
        companyId);
    return id;
  }

  /** Banking domiciliation (prior to the payment and to the clearance). */
  public void domiciliate(UUID fileId, String bank, String number, LocalDate date) {
    access.require("importtransit:file:update");
    Map<String, Object> f = file(fileId, true);
    requireStatus(f, "OPEN");
    jdbc.update("UPDATE importtransit.import_file SET domiciliation_bank = ?, domiciliation_number = ?, "
        + "domiciliation_date = ?, version = version + 1 WHERE id = ?", bank, number, date, fileId);
    audit.record("importtransit", "ImportFile", (String) f.get("number"), "DOMICILIATE", null,
        Map.of("bank", bank, "number", number), null, (UUID) f.get("company_id"));
  }

  public UUID addShipment(UUID fileId, ShipmentCommand c) {
    access.require("importtransit:file:update");
    Map<String, Object> f = file(fileId, true);
    requireStatus(f, "OPEN");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO importtransit.shipment (id, file_id, transport_mode, bill_of_lading, vessel, "
        + "port_loading, "
        + "port_discharge, containers, etd, eta, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, fileId,
        c.transportMode(), c.billOfLading(), c.vessel(), c.portLoading(), c.portDischarge(), c.containers(), c.etd(),
        c.eta(), now());
    audit.record("importtransit", "ImportFile", (String) f.get("number"), "SHIPMENT", null,
        Map.of("bl", c.billOfLading(), "eta", String.valueOf(c.eta())), null, (UUID) f.get("company_id"));
    return id;
  }

  public void recordArrival(UUID shipmentId, LocalDate arrivedAt) {
    access.require("importtransit:file:update");
    jdbc.update("UPDATE importtransit.shipment SET arrived_at = ? WHERE id = ?", arrivedAt, shipmentId);
    audit.record("importtransit", "Shipment", shipmentId.toString(), "ARRIVAL", null,
        Map.of("date", arrivedAt.toString()));
  }

  public UUID addDocument(UUID fileId, String docType, String reference, UUID documentId, LocalDate receivedAt) {
    access.require("importtransit:file:update");
    Map<String, Object> f = file(fileId, false);
    requireStatus(f, "OPEN", "CLEARED");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO importtransit.import_document (id, file_id, doc_type, reference, document_id, "
        + "received_at, "
        + "recorded_by) VALUES (?, ?, ?, ?, ?, ?, ?)", id, fileId, docType, reference, documentId,
        receivedAt == null ? LocalDate.now() : receivedAt, me());
    audit.record("importtransit", "ImportFile", (String) f.get("number"), "DOCUMENT", null,
        Map.of("type", docType, "reference", reference), null, (UUID) f.get("company_id"));
    return id;
  }

  /** Mandatory document types not yet received (parameter {@code importtransit.required-documents}). */
  List<String> missingDocuments(UUID fileId, UUID companyId) {
    List<String> required = Arrays.stream(parameters.string("importtransit.required-documents", companyId,
        "COMMERCIAL_INVOICE,BILL_OF_LADING,ORIGIN_CERTIFICATE,HEALTH_CERTIFICATE").split(","))
        .map(String::trim).filter(s -> !s.isEmpty()).toList();
    List<String> present = jdbc.queryForList("SELECT DISTINCT doc_type FROM importtransit.import_document WHERE "
        + "file_id = ?", String.class, fileId);
    return required.stream().filter(r -> !present.contains(r)).toList();
  }

  // ------------------------------------------------------------------ customs

  /**
   * Customs clearance: domiciliation and mandatory documents are controlled; duties and other taxes
   * become landed costs; import VAT is posted as deductible.
   */
  public void clear(UUID fileId, DeclarationCommand d) {
    access.require("importtransit:customs:create");
    Map<String, Object> f = file(fileId, true);
    requireStatus(f, "OPEN");
    UUID company = (UUID) f.get("company_id");
    if (parameters.bool("importtransit.domiciliation-required", company, true)
        && (f.get("domiciliation_number") == null || f.get("domiciliation_date") == null)) {
      throw new BusinessException("IMP_DOMICILIATION_REQUIRED", f.get("number"));
    }
    List<String> missing = missingDocuments(fileId, company);
    rules.enforce("IMP_DOCUMENTS_MISSING", company, !missing.isEmpty(), String.join(", ", missing));
    String customsAccount = parameters.string("importtransit.customs-account", company, "447");
    jdbc.update("INSERT INTO importtransit.customs_declaration (id, file_id, number, declaration_date, customs_office, "
        + "customs_value, duties, import_vat, other_taxes, broker_id, recorded_by, recorded_at) "
        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), fileId, d.number(), d.date(),
        d.customsOffice(), d.customsValue(), zero(d.duties()), zero(d.importVat()), zero(d.otherTaxes()), d.brokerId(),
        me(), now());
    if (zero(d.duties()).signum() > 0) {
      insertCost(fileId, new CostCommand("DUTIES", "Droits de douane " + d.number(), d.duties(), "VALUE", null,
          customsAccount, d.number()));
    }
    if (zero(d.otherTaxes()).signum() > 0) {
      insertCost(fileId, new CostCommand("OTHER_TAXES", "Taxes à l’importation " + d.number(), d.otherTaxes(),
          "VALUE", null, customsAccount, d.number()));
    }
    if (zero(d.importVat()).signum() > 0) {
      ledger.post(new Ledger.PostingRequest(company, "IMPORT_VAT", d.date(), d.number(), "TVA import " + d.number(),
          null, null, Map.of("vat", d.importVat()), Map.of("counterAccount", customsAccount), Map.of(),
          "importtransit", "CustomsDeclaration", fileId.toString()));
    }
    jdbc.update("UPDATE importtransit.import_file SET status = 'CLEARED', version = version + 1 WHERE id = ?", fileId);
    audit.record("importtransit", "ImportFile", (String) f.get("number"), "CLEAR", Map.of("status", "OPEN"),
        Map.of("declaration", d.number(), "duties", zero(d.duties()).toPlainString(), "vat",
            zero(d.importVat()).toPlainString()), null, company);
  }

  private static BigDecimal zero(BigDecimal v) {
    return v == null ? BigDecimal.ZERO : v;
  }

  // ------------------------------------------------------------------ landed costs

  public UUID addCost(UUID fileId, CostCommand c) {
    access.require("importtransit:cost:create");
    Map<String, Object> f = file(fileId, true);
    requireStatus(f, "OPEN", "CLEARED");
    if (c.amount() == null || c.amount().signum() == 0) {
      throw new BusinessException("IMP_AMOUNT_REQUIRED");
    }
    if (c.partnerId() != null) {
      partners.requireUsable(c.partnerId(), null);
    }
    String counter = c.counterAccount() != null ? c.counterAccount()
        : c.partnerId() != null ? parameters.string("importtransit.provider-account", (UUID) f.get("company_id"), "401")
        : parameters.string("importtransit.customs-account", (UUID) f.get("company_id"), "447");
    UUID id = insertCost(fileId, new CostCommand(c.kind(), c.label(), c.amount(), c.allocationKey() == null ? "VALUE"
        : c.allocationKey(), c.partnerId(), counter, c.reference()));
    audit.record("importtransit", "ImportFile", (String) f.get("number"), "COST", null,
        Map.of("kind", c.kind(), "amount", c.amount().toPlainString()), null, (UUID) f.get("company_id"));
    return id;
  }

  private UUID insertCost(UUID fileId, CostCommand c) {
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO importtransit.landed_cost (id, file_id, kind, label, amount, allocation_key, partner_id, "
        + "counter_account, reference, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, fileId,
        c.kind(), c.label(), c.amount(), c.allocationKey(), c.partnerId(), c.counterAccount(), c.reference(), me(),
        now());
    return id;
  }

  /** Exchange difference between the goods at the rate of the day and their value at the order price. */
  @Transactional(readOnly = true)
  public Map<String, Object> exchangeDifference(UUID fileId, LocalDate date) {
    access.require("importtransit:file:read");
    Map<String, Object> f = file(fileId, false);
    PurchaseOrders.OrderView po = orders.find((UUID) f.get("po_id")).orElseThrow();
    BigDecimal rate = ledger.exchangeRate((String) f.get("currency"), date, "SPOT");
    BigDecimal goodsDzd = ((BigDecimal) f.get("invoice_amount_fx")).multiply(rate).setScale(2, RoundingMode.HALF_UP);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("rate", rate);
    out.put("goodsDzd", goodsDzd);
    out.put("orderValueDzd", po.totalNet());
    out.put("difference", goodsDzd.subtract(po.totalNet()));
    return out;
  }

  /**
   * Closes a cleared file: every landed cost is allocated to the received lines with its key (the last
   * line takes the rounding remainder) and capitalised; the landed unit costs are published.
   */
  public Map<String, Object> close(UUID fileId) {
    access.require("importtransit:file:validate");
    Map<String, Object> f = file(fileId, true);
    requireStatus(f, "CLEARED");
    UUID company = (UUID) f.get("company_id");
    PurchaseOrders.OrderView po = orders.find((UUID) f.get("po_id")).orElseThrow();
    List<PurchaseOrders.OrderLineView> lines = po.lines().stream()
        .filter(l -> l.receivedPrimary().signum() > 0).toList();
    if (lines.isEmpty()) {
      throw new BusinessException("IMP_NOTHING_RECEIVED", po.number());
    }
    Map<UUID, BigDecimal> allocatedByLine = new LinkedHashMap<>();
    for (Map<String, Object> cost : jdbc.queryForList("SELECT * FROM importtransit.landed_cost WHERE file_id = ? "
        + "ORDER BY created_at", fileId)) {
      String key = (String) cost.get("allocation_key");
      BigDecimal amount = (BigDecimal) cost.get("amount");
      List<BigDecimal> bases = lines.stream().map(l -> switch (key) {
        case "WEIGHT" -> l.receivedSecondary();
        case "QUANTITY" -> l.receivedPrimary();
        default -> l.receivedValue();
      }).toList();
      BigDecimal total = bases.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
      if (total.signum() == 0) {
        throw new BusinessException("IMP_ALLOCATION_BASE_ZERO", key);
      }
      BigDecimal spread = BigDecimal.ZERO;
      Map<String, BigDecimal> byAccount = new TreeMap<>();
      for (int i = 0; i < lines.size(); i++) {
        PurchaseOrders.OrderLineView l = lines.get(i);
        BigDecimal share = i == lines.size() - 1 ? amount.subtract(spread)
            : amount.multiply(bases.get(i)).divide(total, 2, RoundingMode.HALF_UP);
        spread = spread.add(share);
        jdbc.update("INSERT INTO importtransit.landed_cost_allocation (file_id, landed_cost_id, po_line_id, item_id, "
            + "base, allocated) VALUES (?, ?, ?, ?, ?, ?)", fileId, cost.get("id"), l.id(), l.itemId(), bases.get(i),
            share);
        allocatedByLine.merge(l.id(), share, BigDecimal::add);
        byAccount.merge(l.receiptAccount(), share, BigDecimal::add);
      }
      byAccount.forEach((account, value) -> ledger.post(new Ledger.PostingRequest(company, "LANDED_COST",
          LocalDate.now(), (String) f.get("number"), cost.get("label") + " — " + f.get("number"),
          (UUID) cost.get("partner_id"), null, Map.of("amount", value), Map.of("stockAccount", account,
              "counterAccount", (String) cost.get("counter_account")), Map.of("CC", po.costCenter()), "importtransit",
          "LandedCost", cost.get("id") + "/" + account)));
    }
    List<ImportEvents.LandedLine> landed = new ArrayList<>();
    List<Map<String, Object>> result = new ArrayList<>();
    for (PurchaseOrders.OrderLineView l : lines) {
      BigDecimal allocated = allocatedByLine.getOrDefault(l.id(), BigDecimal.ZERO);
      BigDecimal unitCost = l.receivedValue().add(allocated).divide(l.receivedPrimary(), 4, RoundingMode.HALF_UP);
      landed.add(new ImportEvents.LandedLine(l.id(), l.itemId(), l.receivedPrimary(), l.receivedValue(), allocated,
          unitCost));
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("poLineId", l.id());
      row.put("itemId", l.itemId());
      row.put("receivedValue", l.receivedValue());
      row.put("landedCosts", allocated);
      row.put("unitLandedCost", unitCost);
      result.add(row);
    }
    jdbc.update("UPDATE importtransit.import_file SET status = 'CLOSED', closed_by = ?, closed_at = ?, "
        + "version = version + 1 WHERE id = ?", me(), now(), fileId);
    audit.record("importtransit", "ImportFile", (String) f.get("number"), "CLOSE", Map.of("status", "CLEARED"),
        Map.of("lines", result.size()), null, company);
    events.publishEvent(new ImportEvents.LandedCostsAllocated(company, fileId, po.id(), landed));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("lines", result);
    return out;
  }

  // ------------------------------------------------------------------ queries

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID fileId) {
    access.require("importtransit:file:read");
    Map<String, Object> f = new LinkedHashMap<>(file(fileId, false));
    f.put("supplierName", partners.find((UUID) f.get("supplier_id")).map(PartnerDirectory.PartnerView::legalName)
        .orElse("?"));
    f.put("shipments", jdbc.queryForList("SELECT * FROM importtransit.shipment WHERE file_id = ? ORDER BY created_at",
        fileId));
    f.put("documents", jdbc.queryForList("SELECT * FROM importtransit.import_document WHERE file_id = ? ORDER BY "
        + "received_at", fileId));
    f.put("missingDocuments", missingDocuments(fileId, (UUID) f.get("company_id")));
    f.put("declaration", jdbc.queryForList("SELECT * FROM importtransit.customs_declaration WHERE file_id = ?",
        fileId).stream().findFirst().orElse(null));
    f.put("costs", jdbc.queryForList("SELECT * FROM importtransit.landed_cost WHERE file_id = ? ORDER BY created_at",
        fileId));
    f.put("allocations", jdbc.queryForList("SELECT po_line_id, sum(allocated) AS allocated FROM "
        + "importtransit.landed_cost_allocation WHERE file_id = ? GROUP BY po_line_id", fileId));
    return f;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, int page, int size) {
    access.require("importtransit:file:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM importtransit.import_file WHERE company_id = ?", Long.class,
        companyId);
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT f.id, f.number, f.incoterm, f.currency, "
        + "f.invoice_amount_fx, f.payment_mode, f.status, (SELECT min(eta) FROM importtransit.shipment s WHERE "
        + "s.file_id = f.id) AS eta FROM importtransit.import_file f WHERE f.company_id = ? ORDER BY f.created_at DESC "
        + "LIMIT ? OFFSET ?", companyId, s, (long) p * s);
    return new PageResponse<>(rows, p, s, total, (int) ((total + s - 1) / s));
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> incoterms() {
    return jdbc.queryForList("SELECT * FROM importtransit.incoterm ORDER BY code");
  }
}
