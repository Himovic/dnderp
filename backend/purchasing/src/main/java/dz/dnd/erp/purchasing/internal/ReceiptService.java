package dz.dnd.erp.purchasing.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.masterdata.DualQuantity;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.purchasing.PurchasingEvents;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Duration;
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
 * Goods receipts (PCI 4): recorded by another user than the buyer, within the parameterised delay,
 * quantitative (dual unit, over-receipt control, partial receipts with back-orders) and qualitative
 * (quality-controlled item types go to quarantine until a quality decision by another user). Valued at
 * the order price and posted against "invoices not yet received".
 */
@Service
@Transactional
public class ReceiptService {

  public record ReceiptLineCommand(UUID poLineId, BigDecimal qtyPrimary, BigDecimal qtySecondary, String lotNumber,
      LocalDate expiryDate, UUID locationId) {
  }

  public record ReceiptCommand(Instant deliveredAt, String deliveryNote, List<ReceiptLineCommand> lines) {
  }

  private final JdbcTemplate jdbc;
  private final PurchasingSupport support;
  private final ItemCatalog items;
  private final Ledger ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final ApplicationEventPublisher events;

  ReceiptService(JdbcTemplate jdbc, PurchasingSupport support, ItemCatalog items, Ledger ledger, AccessControl access,
      SegregationOfDuties sod, ControlRules rules, Parameters parameters, NumberingService numbering, AuditTrail audit,
      ApplicationEventPublisher events) {
    this.jdbc = jdbc;
    this.support = support;
    this.items = items;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.events = events;
  }

  public UUID receive(UUID poId, ReceiptCommand c) {
    access.require("purchasing:receipt:create");
    Map<String, Object> po = support.row("purchase_order", poId, true);
    if (!"ISSUED".equals(po.get("status")) && !"PARTIALLY_RECEIVED".equals(po.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_ORDER_NOT_RECEIVABLE", po.get("number"), po.get("status"));
    }
    String me = support.me();
    sod.assertDistinct("PUR_ORDER_RECEIPT", (String) po.get("buyer"), me);
    UUID company = (UUID) po.get("company_id");
    if (c.lines() == null || c.lines().isEmpty()) {
      throw new BusinessException("PUR_LINES_REQUIRED");
    }
    Instant delivered = c.deliveredAt() == null ? Instant.now() : c.deliveredAt();
    if (delivered.isAfter(Instant.now().plus(Duration.ofMinutes(5)))) {
      throw new BusinessException("PUR_DELIVERY_IN_FUTURE");
    }
    // PCI 4: the receipt is recorded within N hours of the physical delivery
    int maxHours = parameters.integer("purchasing.receipt.max-delay-hours", company, 24);
    long hours = Duration.between(delivered, Instant.now()).toHours();
    ControlRules.Outcome late = rules.enforce("PCI_P2P_4_LATE_RECEIPT", company, hours > maxHours, hours, maxHours);
    List<String> qualityTypes = Arrays.asList(parameters.string("purchasing.receipt.quality-types", company,
        "CARCASS,RAW_MATERIAL,CUT,LIVESTOCK").split(","));
    BigDecimal overTolerance = parameters.decimal("purchasing.receipt.over-tolerance-pct", company, BigDecimal.ZERO);

    UUID id = UUID.randomUUID();
    String number = numbering.next(company, "GOODS_RECEIPT", LocalDate.now());
    jdbc.update("INSERT INTO purchasing.receipt (id, company_id, number, po_id, delivered_at, recorded_at, receiver, "
        + "delivery_note, late_warning) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", id, company, number, poId,
        Timestamp.from(delivered), PurchasingSupport.now(), me, c.deliveryNote(),
        late.warning() ? "BR saisi " + hours + " h après la livraison (délai " + maxHours + " h)" : null);

    Map<String, BigDecimal> valueByAccount = new TreeMap<>();
    List<PurchasingEvents.ReceivedLine> received = new ArrayList<>();
    for (ReceiptLineCommand l : c.lines()) {
      Map<String, Object> pl = support.row("po_line", l.poLineId(), true);
      if (!poId.equals(pl.get("po_id"))) {
        throw new BusinessException("PUR_LINE_NOT_IN_ORDER");
      }
      UUID itemId = (UUID) pl.get("item_id");
      ItemCatalog.ItemView item = items.requireUsable(itemId);
      DualQuantity q = items.checkDualQuantity(itemId, new DualQuantity(l.qtyPrimary(), l.qtySecondary()));
      BigDecimal ordered = (BigDecimal) pl.get("qty_primary");
      BigDecimal after = ((BigDecimal) pl.get("received_primary")).add(q.primary());
      BigDecimal max = ordered.multiply(BigDecimal.ONE.add(overTolerance.divide(BigDecimal.valueOf(100), 6,
          RoundingMode.HALF_UP)));
      if (after.compareTo(max) > 0) {
        throw new BusinessException("PUR_OVER_RECEIPT", item.code(), after.toPlainString(), ordered.toPlainString());
      }
      if (item.lotManaged() && (l.lotNumber() == null || l.lotNumber().isBlank())) {
        throw new BusinessException("PUR_LOT_REQUIRED", item.code());
      }
      String quality = qualityTypes.contains(item.type()) ? "QUARANTINE" : "ACCEPTED";
      BigDecimal value = valueOf(pl, q);
      UUID lineId = UUID.randomUUID();
      jdbc.update("INSERT INTO purchasing.receipt_line (id, receipt_id, po_line_id, qty_primary, qty_secondary, "
          + "lot_number, expiry_date, location_id, quality_status, value) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
          lineId, id, l.poLineId(), q.primary(), q.secondary(), l.lotNumber(), l.expiryDate(), l.locationId(), quality,
          value);
      BigDecimal secondary = q.secondary() == null ? BigDecimal.ZERO : q.secondary();
      jdbc.update("UPDATE purchasing.po_line SET received_primary = received_primary + ?, received_secondary = "
          + "received_secondary + ?, accepted_primary = accepted_primary + ?, accepted_secondary = "
          + "accepted_secondary + ? WHERE id = ?", q.primary(), secondary,
          "ACCEPTED".equals(quality) ? q.primary() : BigDecimal.ZERO,
          "ACCEPTED".equals(quality) ? secondary : BigDecimal.ZERO, l.poLineId());
      valueByAccount.merge((String) pl.get("receipt_account"), value, BigDecimal::add);
      received.add(new PurchasingEvents.ReceivedLine(lineId, itemId, q.primary(), q.secondary(), l.lotNumber(),
          l.expiryDate(), l.locationId(), quality, value, (String) pl.get("receipt_account")));
    }
    refreshStatus(poId);
    String costCenter = jdbc.queryForObject("SELECT r.cost_center FROM purchasing.requisition r WHERE r.id = ?",
        String.class, po.get("requisition_id"));
    List<String> entries = new ArrayList<>();
    valueByAccount.forEach((account, value) -> entries.add(ledger.post(new Ledger.PostingRequest(company,
        "PURCHASE_RECEIPT", LocalDate.now(), number, "Réception " + number + " / " + po.get("number"),
        (UUID) po.get("supplier_id"), null, Map.of("value", value), Map.of("receiptAccount", account),
        Map.of("CC", costCenter), "purchasing", "Receipt", id + "/" + account)).number()));
    jdbc.update("UPDATE purchasing.receipt SET entry_number = ? WHERE id = ?", String.join(",", entries), id);
    audit.record("purchasing", "Receipt", number, "RECEIVE", null, Map.of("order", po.get("number"),
        "lines", c.lines().size(), "late", late.warning()), null, company);
    events.publishEvent(new PurchasingEvents.GoodsReceived(company, id, number, poId, (UUID) po.get("supplier_id"),
        received));
    return id;
  }

  /** Value at the order price, on the pricing basis of the line (pieces or real weight). */
  static BigDecimal valueOf(Map<String, Object> poLine, DualQuantity q) {
    BigDecimal qty = "SECONDARY".equals(poLine.get("price_basis")) && q.secondary() != null ? q.secondary()
        : q.primary();
    return qty.multiply((BigDecimal) poLine.get("unit_price")).setScale(2, RoundingMode.HALF_UP);
  }

  private void refreshStatus(UUID poId) {
    Long open = jdbc.queryForObject("SELECT count(*) FROM purchasing.po_line WHERE po_id = ? AND "
        + "received_primary < qty_primary", Long.class, poId);
    Long any = jdbc.queryForObject("SELECT count(*) FROM purchasing.po_line WHERE po_id = ? AND received_primary > 0",
        Long.class, poId);
    String status = open == 0 ? "RECEIVED" : any > 0 ? "PARTIALLY_RECEIVED" : "ISSUED";
    jdbc.update("UPDATE purchasing.purchase_order SET status = ?, version = version + 1 WHERE id = ? AND status IN "
        + "('ISSUED', 'PARTIALLY_RECEIVED', 'RECEIVED')", status, poId);
  }

  /**
   * Quality decision on a quarantined line, by another user than the receiver. A rejected line is
   * returned to the supplier: its value is reversed and the quantity becomes a back-order again.
   */
  public void qualityDecision(UUID receiptLineId, boolean accepted, String note) {
    access.require("purchasing:receipt:validate");
    Map<String, Object> line = support.row("receipt_line", receiptLineId, true);
    if (!"QUARANTINE".equals(line.get("quality_status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_NOT_IN_QUARANTINE");
    }
    Map<String, Object> receipt = support.row("receipt", (UUID) line.get("receipt_id"), false);
    sod.assertDistinct("PUR_QUALITY_DECISION", (String) receipt.get("receiver"), support.me());
    if (!accepted) {
      PurchasingSupport.requireReason(note);
    }
    Map<String, Object> pl = support.row("po_line", (UUID) line.get("po_line_id"), true);
    BigDecimal primary = (BigDecimal) line.get("qty_primary");
    BigDecimal secondary = PurchasingSupport.dec(line, "qty_secondary");
    UUID company = (UUID) receipt.get("company_id");
    if (accepted) {
      jdbc.update("UPDATE purchasing.po_line SET accepted_primary = accepted_primary + ?, accepted_secondary = "
          + "accepted_secondary + ? WHERE id = ?", primary, secondary, pl.get("id"));
    } else {
      jdbc.update("UPDATE purchasing.po_line SET received_primary = received_primary - ?, received_secondary = "
          + "received_secondary - ? WHERE id = ?", primary, secondary, pl.get("id"));
      Map<String, Object> po = support.row("purchase_order", (UUID) pl.get("po_id"), false);
      String costCenter = jdbc.queryForObject("SELECT cost_center FROM purchasing.requisition WHERE id = ?",
          String.class, po.get("requisition_id"));
      ledger.post(new Ledger.PostingRequest(company, "PURCHASE_RECEIPT", LocalDate.now(),
          (String) receipt.get("number"),
          "Rejet qualité " + receipt.get("number"), (UUID) po.get("supplier_id"), null,
          Map.of("value", ((BigDecimal) line.get("value")).negate()),
          Map.of("receiptAccount", (String) pl.get("receipt_account")), Map.of("CC", costCenter), "purchasing",
          "ReceiptRejection", receiptLineId.toString()));
      refreshStatus((UUID) pl.get("po_id"));
    }
    jdbc.update("UPDATE purchasing.receipt_line SET quality_status = ?, quality_decided_by = ?, quality_note = ? "
        + "WHERE id = ?", accepted ? "ACCEPTED" : "REJECTED", support.me(), note, receiptLineId);
    audit.record("purchasing", "ReceiptLine", receiptLineId.toString(), accepted ? "QUALITY_ACCEPT" : "QUALITY_REJECT",
        Map.of("status", "QUARANTINE"), Map.of("status", accepted ? "ACCEPTED" : "REJECTED"), note, company);
    events.publishEvent(new PurchasingEvents.ReceiptQualityDecided(company, receiptLineId, (UUID) pl.get("item_id"),
        accepted));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID receiptId) {
    access.require("purchasing:receipt:read");
    Map<String, Object> r = new LinkedHashMap<>(support.row("receipt", receiptId, false));
    r.put("lines", jdbc.queryForList("SELECT * FROM purchasing.receipt_line WHERE receipt_id = ?", receiptId));
    return r;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> quarantine(UUID companyId, int page, int size) {
    access.require("purchasing:receipt:read");
    String where = " FROM purchasing.receipt_line l JOIN purchasing.receipt r ON r.id = l.receipt_id JOIN "
        + "purchasing.po_line p ON p.id = l.po_line_id WHERE r.company_id = ? AND l.quality_status = 'QUARANTINE'";
    return support.page("SELECT count(*)" + where, "SELECT l.id, r.number, r.receiver, r.delivered_at, p.item_id, "
        + "l.qty_primary, l.qty_secondary, l.lot_number" + where + " ORDER BY r.delivered_at", page, size, companyId);
  }
}
