package dz.dnd.erp.purchasing.internal;

import dz.dnd.erp.budget.BudgetControl;
import dz.dnd.erp.masterdata.DualQuantity;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Purchase orders, always issued from an approved requisition (PCI 3), at the awarded quote or contract
 * price; above the consultation threshold an awarded consultation or a valid contract is mandatory
 * (PCI 2). Issued orders are immutable: only cancellation (nothing received) or closure of back-orders.
 */
@Service
@Transactional
public class OrderService {

  /** Ordered line: the requisition line, the quantity (defaults to the requested one) and the price. */
  public record OrderLineCommand(UUID requisitionLineId, BigDecimal qtyPrimary, BigDecimal qtySecondary,
      BigDecimal unitPrice, String priceBasis) {
  }

  public record OrderCommand(UUID requisitionId, UUID supplierId, UUID rfqId, UUID contractId, LocalDate expectedDate,
      List<OrderLineCommand> lines) {
  }

  private final JdbcTemplate jdbc;
  private final PurchasingSupport support;
  private final SourcingService sourcing;
  private final ItemCatalog items;
  private final PartnerDirectory partners;
  private final BudgetControl budget;
  private final AccessControl access;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;

  OrderService(JdbcTemplate jdbc, PurchasingSupport support, SourcingService sourcing, ItemCatalog items,
      PartnerDirectory partners, BudgetControl budget, AccessControl access, ControlRules rules, Parameters parameters,
      NumberingService numbering, AuditTrail audit) {
    this.jdbc = jdbc;
    this.support = support;
    this.sourcing = sourcing;
    this.items = items;
    this.partners = partners;
    this.budget = budget;
    this.access = access;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
  }

  public UUID create(UUID companyId, OrderCommand c) {
    access.require("purchasing:order:create");
    // PCI 3: strict chaining requisition -> purchase order
    Map<String, Object> req = c.requisitionId() == null ? null
        : jdbc.queryForList("SELECT * FROM purchasing.requisition WHERE id = ? FOR UPDATE", c.requisitionId()).stream()
            .findFirst().orElse(null);
    boolean approved = req != null && "APPROVED".equals(req.get("status")) && companyId.equals(req.get("company_id"));
    if (!approved) {
      throw new BusinessException("PCI_P2P_3_PO_WITHOUT_REQUISITION", req == null ? "-" : req.get("number"));
    }
    partners.requireUsable(c.supplierId(), "SUPPLIER");

    Map<UUID, BigDecimal> quotePrices = new HashMap<>();
    if (c.rfqId() != null) {
      Map<String, Object> rfq = support.row("rfq", c.rfqId(), false);
      if (!"AWARDED".equals(rfq.get("status")) || !c.requisitionId().equals(rfq.get("requisition_id"))) {
        throw new BusinessException("PUR_RFQ_NOT_AWARDED", rfq.get("number"));
      }
      Map<String, Object> quote = support.row("rfq_quote", (UUID) rfq.get("awarded_quote_id"), false);
      if (!c.supplierId().equals(quote.get("supplier_id"))) {
        throw new BusinessException("PUR_SUPPLIER_NOT_AWARDED", rfq.get("number"));
      }
      jdbc.query("SELECT requisition_line_id, unit_price FROM purchasing.rfq_quote_line WHERE quote_id = ?",
          rs -> {
            quotePrices.put(rs.getObject(1, UUID.class), rs.getBigDecimal(2));
          }, quote.get("id"));
    }
    if (c.contractId() != null) {
      Map<String, Object> contract = support.row("contract", c.contractId(), false);
      if (!c.supplierId().equals(contract.get("supplier_id"))) {
        throw new BusinessException("PUR_CONTRACT_NOT_APPLICABLE", contract.get("number"));
      }
    }
    BigDecimal estimated = (BigDecimal) req.get("estimated_total");
    // PCI 2: no order above the consultation threshold without awarded consultation or framework contract
    boolean sourced = c.rfqId() != null || c.contractId() != null;
    int required = sourcing.requiredQuotes(companyId, estimated);
    rules.enforce("PCI_P2P_2_MIN_QUOTES", companyId, required > 1 && !sourced, 0, required);

    Map<UUID, Map<String, Object>> reqLines = new LinkedHashMap<>();
    for (Map<String, Object> l : jdbc.queryForList("SELECT * FROM purchasing.requisition_line WHERE requisition_id = ? "
        + "ORDER BY line_no", c.requisitionId())) {
      reqLines.put((UUID) l.get("id"), l);
    }
    List<OrderLineCommand> lines = c.lines() == null || c.lines().isEmpty()
        ? reqLines.values().stream().map(l -> new OrderLineCommand((UUID) l.get("id"), null, null, null, null)).toList()
        : c.lines();
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "PURCHASE_ORDER", LocalDate.now());
    BigDecimal total = BigDecimal.ZERO;
    int n = 1;
    List<Object[]> rows = new java.util.ArrayList<>();
    for (OrderLineCommand l : lines) {
      Map<String, Object> rl = reqLines.get(l.requisitionLineId());
      if (rl == null) {
        throw new BusinessException("PUR_LINE_NOT_IN_REQUISITION");
      }
      UUID itemId = (UUID) rl.get("item_id");
      ItemCatalog.ItemView item = items.requireUsable(itemId);
      DualQuantity q = items.checkDualQuantity(itemId, new DualQuantity(
          l.qtyPrimary() == null ? (BigDecimal) rl.get("qty_primary") : l.qtyPrimary(),
          l.qtyPrimary() == null ? (BigDecimal) rl.get("qty_secondary") : l.qtySecondary()));
      BigDecimal price = l.unitPrice();
      if (price == null && quotePrices.containsKey(l.requisitionLineId())) {
        price = quotePrices.get(l.requisitionLineId());
      }
      if (price == null && c.contractId() != null) {
        price = sourcing.contractPrice(c.contractId(), itemId, LocalDate.now(), q.primary()).orElse(null);
      }
      if (price == null && !sourced) {
        price = (BigDecimal) rl.get("estimated_price");
      }
      if (price == null) {
        throw new BusinessException("PUR_PRICE_REQUIRED", item.code());
      }
      String basis = l.priceBasis() == null ? (item.catchWeight() ? "SECONDARY" : "PRIMARY") : l.priceBasis();
      BigDecimal qtyForPrice = "SECONDARY".equals(basis) && q.secondary() != null ? q.secondary() : q.primary();
      total = total.add(qtyForPrice.multiply(price));
      String vatCode = item.vatCode() != null ? item.vatCode()
          : parameters.string("purchasing.default-vat", companyId, "TVA19");
      rows.add(new Object[] {UUID.randomUUID(), id, n++, l.requisitionLineId(), itemId, rl.get("description"),
          q.primary(), q.secondary(), price, basis, vatCode, support.receiptAccount(itemId)});
    }
    total = total.setScale(2, RoundingMode.HALF_UP);
    // PCI 3: the order cannot exceed the approved requisition beyond the tolerance
    BigDecimal tolerance = parameters.decimal("purchasing.po.tolerance-pct", companyId, new BigDecimal("5"));
    BigDecimal ceiling = estimated.multiply(BigDecimal.ONE.add(tolerance.divide(BigDecimal.valueOf(100), 6,
        RoundingMode.HALF_UP)));
    rules.enforce("PCI_P2P_3_PO_EXCEEDS_REQUISITION", companyId, total.compareTo(ceiling) > 0,
        total.toPlainString(), estimated.toPlainString(), tolerance.toPlainString());

    jdbc.update("INSERT INTO purchasing.purchase_order (id, company_id, number, supplier_id, requisition_id, rfq_id, "
        + "contract_id, order_date, expected_date, total_net, buyer, created_at) "
        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        id, companyId, number, c.supplierId(), c.requisitionId(), c.rfqId(), c.contractId(), LocalDate.now(),
        c.expectedDate(), total, support.me(), PurchasingSupport.now());
    for (Object[] r : rows) {
      jdbc.update("INSERT INTO purchasing.po_line (id, po_id, line_no, requisition_line_id, item_id, description, "
          + "qty_primary, qty_secondary, unit_price, price_basis, vat_code, receipt_account) "
          + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", r);
      jdbc.update("INSERT INTO purchasing.price_history (id, company_id, item_id, supplier_id, price_date, unit_price, "
          + "source, reference) VALUES (?, ?, ?, ?, ?, ?, 'ORDER', ?)", UUID.randomUUID(), companyId, r[4],
          c.supplierId(), LocalDate.now(), r[8], number);
    }
    jdbc.update("UPDATE purchasing.requisition SET status = 'ORDERED', version = version + 1 WHERE id = ?",
        c.requisitionId());
    audit.record("purchasing", "PurchaseOrder", number, "ISSUE", null, Map.of("supplier", c.supplierId().toString(),
        "total", total.toPlainString(), "requisition", req.get("number")), null, companyId);
    return id;
  }

  /** Cancellation of an order with nothing received; the budget commitments are released. */
  public void cancel(UUID poId, String reason) {
    access.require("purchasing:order:update");
    PurchasingSupport.requireReason(reason);
    Map<String, Object> po = support.row("purchase_order", poId, true);
    if (!"ISSUED".equals(po.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_DOCUMENT_NOT_EDITABLE", po.get("number"), po.get("status"));
    }
    jdbc.update("UPDATE purchasing.purchase_order SET status = 'CANCELLED', version = version + 1 WHERE id = ?", poId);
    releaseCommitments(poId);
    audit.record("purchasing", "PurchaseOrder", (String) po.get("number"), "CANCEL", Map.of("status", "ISSUED"),
        Map.of("status", "CANCELLED"), reason, (UUID) po.get("company_id"));
  }

  /** Closes a partially received order: the back-orders are abandoned and their commitments released. */
  public void close(UUID poId, String reason) {
    access.require("purchasing:order:update");
    PurchasingSupport.requireReason(reason);
    Map<String, Object> po = support.row("purchase_order", poId, true);
    if (!"PARTIALLY_RECEIVED".equals(po.get("status")) && !"RECEIVED".equals(po.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_DOCUMENT_NOT_EDITABLE", po.get("number"), po.get("status"));
    }
    jdbc.update("UPDATE purchasing.purchase_order SET status = 'CLOSED', version = version + 1 WHERE id = ?", poId);
    releaseCommitments(poId);
    audit.record("purchasing", "PurchaseOrder", (String) po.get("number"), "CLOSE", Map.of("status", po.get("status")),
        Map.of("status", "CLOSED"), reason, (UUID) po.get("company_id"));
  }

  private void releaseCommitments(UUID poId) {
    for (UUID line : jdbc.queryForList("SELECT requisition_line_id FROM purchasing.po_line WHERE po_id = ? AND "
        + "requisition_line_id IS NOT NULL", UUID.class, poId)) {
      try {
        budget.cancel(RequisitionService.COMMITMENT_TYPE, line.toString());
      } catch (BusinessException e) {
        // no commitment recorded for the line
      }
    }
  }

  /** Supplier confirmation (supplier portal or buyer on behalf of the supplier). */
  public void confirm(UUID poId) {
    Map<String, Object> po = support.row("purchase_order", poId, true);
    jdbc.update("UPDATE purchasing.purchase_order SET supplier_confirmed_at = coalesce(supplier_confirmed_at, ?) "
        + "WHERE id = ?", PurchasingSupport.now(), poId);
    audit.record("purchasing", "PurchaseOrder", (String) po.get("number"), "CONFIRM", null, null, null,
        (UUID) po.get("company_id"));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID poId) {
    access.require("purchasing:order:read");
    return view(poId);
  }

  Map<String, Object> view(UUID poId) {
    Map<String, Object> po = new LinkedHashMap<>(support.row("purchase_order", poId, false));
    po.put("supplierName", partners.find((UUID) po.get("supplier_id")).map(PartnerDirectory.PartnerView::legalName)
        .orElse("?"));
    po.put("lines", support.withItemCodes(jdbc.queryForList("SELECT l.*, l.qty_primary - l.received_primary AS "
        + "remaining_primary FROM purchasing.po_line l WHERE l.po_id = ? ORDER BY l.line_no", poId)));
    po.put("receipts", jdbc.queryForList("SELECT id, number, delivered_at, receiver, late_warning FROM "
        + "purchasing.receipt WHERE po_id = ? ORDER BY recorded_at", poId));
    po.put("invoices", jdbc.queryForList("SELECT id, number, kind, supplier_number, gross, status, match_status FROM "
        + "purchasing.supplier_invoice WHERE po_id = ? ORDER BY recorded_at", poId));
    return po;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, UUID supplierId, int page, int size) {
    access.require("purchasing:order:read");
    return listFor(companyId, status, supplierId, page, size);
  }

  PageResponse<Map<String, Object>> listFor(UUID companyId, String status, UUID supplierId, int page, int size) {
    String s = status == null ? "" : status;
    String where = " FROM purchasing.purchase_order WHERE company_id = ? AND (? = '' OR status = ?) "
        + "AND (CAST(? AS UUID) IS NULL OR supplier_id = ?)";
    return support.page("SELECT count(*)" + where, "SELECT id, number, supplier_id, order_date, expected_date, status, "
        + "total_net, buyer, supplier_confirmed_at" + where + " ORDER BY created_at DESC", page, size, companyId, s, s,
        supplierId, supplierId);
  }

  /** Back-orders: ordered lines not fully received on open orders. */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> backorders(UUID companyId, int page, int size) {
    access.require("purchasing:order:read");
    String where = " FROM purchasing.po_line l JOIN purchasing.purchase_order o ON o.id = l.po_id WHERE "
        + "o.company_id = ? AND o.status IN ('ISSUED', 'PARTIALLY_RECEIVED') AND l.received_primary < l.qty_primary";
    return support.page("SELECT count(*)" + where, "SELECT o.id AS po_id, o.number, o.supplier_id, o.expected_date, "
        + "l.line_no, l.item_id, l.qty_primary, l.received_primary, l.qty_primary - l.received_primary AS remaining"
        + where + " ORDER BY o.expected_date NULLS LAST, o.number", page, size, companyId);
  }
}
