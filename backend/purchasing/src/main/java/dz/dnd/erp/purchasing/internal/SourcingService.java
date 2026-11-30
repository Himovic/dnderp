package dz.dnd.erp.purchasing.internal;

import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
 * Competitive sourcing (PCI 2: minimum number of quotes by amount band, declaration of absence of
 * conflict of interest, motivated decision) and framework contracts with negotiated prices.
 */
@Service
@Transactional
public class SourcingService {

  /** A supplier quote: unit price per requisition line. */
  public record QuoteCommand(UUID supplierId, String supplierReference, LocalDate receivedAt, Integer deliveryDays,
      LocalDate validUntil, boolean noConflictOfInterest, Map<UUID, BigDecimal> prices, UUID documentId) {
  }

  /** Contract price of an item (from a minimum quantity). */
  public record ContractPrice(UUID itemId, BigDecimal unitPrice, BigDecimal discountPct, BigDecimal minQty) {
  }

  public record ContractCommand(UUID supplierId, String title, LocalDate validFrom, LocalDate validTo, String terms,
      Integer alertDays, List<ContractPrice> prices) {
  }

  private final JdbcTemplate jdbc;
  private final PurchasingSupport support;
  private final PartnerDirectory partners;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;

  SourcingService(JdbcTemplate jdbc, PurchasingSupport support, PartnerDirectory partners, AccessControl access,
      SegregationOfDuties sod, ControlRules rules, Parameters parameters, NumberingService numbering,
      AuditTrail audit) {
    this.jdbc = jdbc;
    this.support = support;
    this.partners = partners;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
  }

  // ------------------------------------------------------------------ consultations

  public UUID createRfq(UUID requisitionId, LocalDate deadline) {
    access.require("purchasing:rfq:create");
    Map<String, Object> r = support.row("requisition", requisitionId, true);
    if (!"APPROVED".equals(r.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_REQUISITION_NOT_APPROVED", r.get("number"));
    }
    UUID company = (UUID) r.get("company_id");
    UUID id = UUID.randomUUID();
    String number = numbering.next(company, "RFQ", LocalDate.now());
    jdbc.update("INSERT INTO purchasing.rfq (id, company_id, number, requisition_id, deadline, buyer, created_at) "
        + "VALUES (?, ?, ?, ?, ?, ?, ?)", id, company, number, requisitionId, deadline, support.me(),
        PurchasingSupport.now());
    audit.record("purchasing", "Rfq", number, "CREATE", null, Map.of("requisition", r.get("number")), null, company);
    return id;
  }

  public UUID addQuote(UUID rfqId, QuoteCommand q) {
    access.require("purchasing:rfq:update");
    Map<String, Object> rfq = support.row("rfq", rfqId, true);
    if (!"OPEN".equals(rfq.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_RFQ_CLOSED", rfq.get("number"));
    }
    if (!q.noConflictOfInterest()) {
      throw new BusinessException("PCI_P2P_2_CONFLICT_DECLARATION_REQUIRED");
    }
    partners.requireUsable(q.supplierId(), "SUPPLIER");
    List<Map<String, Object>> lines = jdbc.queryForList("SELECT id, qty_primary FROM purchasing.requisition_line "
        + "WHERE requisition_id = ?", rfq.get("requisition_id"));
    BigDecimal total = BigDecimal.ZERO;
    for (Map<String, Object> l : lines) {
      BigDecimal price = q.prices() == null ? null : q.prices().get((UUID) l.get("id"));
      if (price == null) {
        throw new BusinessException("PUR_QUOTE_INCOMPLETE");
      }
      total = total.add(price.multiply((BigDecimal) l.get("qty_primary")));
    }
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO purchasing.rfq_quote (id, rfq_id, supplier_id, supplier_reference, received_at, "
        + "delivery_days, valid_until, total, document_id, no_conflict_declared_by, created_at) "
        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, rfqId, q.supplierId(), q.supplierReference(),
        q.receivedAt() == null ? LocalDate.now() : q.receivedAt(), q.deliveryDays(), q.validUntil(),
        total.setScale(2, RoundingMode.HALF_UP), q.documentId(), support.me(), PurchasingSupport.now());
    for (Map<String, Object> l : lines) {
      jdbc.update("INSERT INTO purchasing.rfq_quote_line (quote_id, requisition_line_id, unit_price) VALUES (?, ?, ?)",
          id, l.get("id"), q.prices().get((UUID) l.get("id")));
    }
    audit.record("purchasing", "Rfq", (String) rfq.get("number"), "QUOTE", null,
        Map.of("supplier", q.supplierId().toString(), "total", total.toPlainString()), null,
        (UUID) rfq.get("company_id"));
    return id;
  }

  /** Comparison table: quotes ranked by total, with delivery days and the cheapest flagged. */
  @Transactional(readOnly = true)
  public Map<String, Object> comparison(UUID rfqId) {
    access.require("purchasing:rfq:read");
    Map<String, Object> rfq = new LinkedHashMap<>(support.row("rfq", rfqId, false));
    List<Map<String, Object>> quotes = new ArrayList<>(jdbc.queryForList("SELECT * FROM purchasing.rfq_quote WHERE "
        + "rfq_id = ? ORDER BY total, delivery_days NULLS LAST", rfqId));
    for (Map<String, Object> q : quotes) {
      q.put("supplierName", partners.find((UUID) q.get("supplier_id")).map(PartnerDirectory.PartnerView::legalName)
          .orElse("?"));
      q.put("lines", jdbc.queryForList("SELECT requisition_line_id, unit_price FROM purchasing.rfq_quote_line "
          + "WHERE quote_id = ?", q.get("id")));
    }
    rfq.put("quotes", quotes);
    rfq.put("requiredQuotes", requiredQuotes((UUID) rfq.get("company_id"),
        estimated((UUID) rfq.get("requisition_id"))));
    return rfq;
  }

  /** Minimum number of quotes for an amount: bands {@code amount:quotes} (parameter, ascending). */
  int requiredQuotes(UUID companyId, BigDecimal amount) {
    String bands = parameters.string("purchasing.quotes.min", companyId, "0:1,100000:3");
    int required = 1;
    for (String band : bands.split(",")) {
      String[] kv = band.trim().split(":");
      if (amount.compareTo(new BigDecimal(kv[0].trim())) >= 0) {
        required = Integer.parseInt(kv[1].trim());
      }
    }
    return required;
  }

  private BigDecimal estimated(UUID requisitionId) {
    return jdbc.queryForObject("SELECT estimated_total FROM purchasing.requisition WHERE id = ?", BigDecimal.class,
        requisitionId);
  }

  /** PCI 2: award with enough quotes and a motivated decision (mandatory). */
  public Map<String, Object> award(UUID rfqId, UUID quoteId, String reason) {
    access.require("purchasing:rfq:validate");
    PurchasingSupport.requireReason(reason);
    Map<String, Object> rfq = support.row("rfq", rfqId, true);
    if (!"OPEN".equals(rfq.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_RFQ_CLOSED", rfq.get("number"));
    }
    UUID company = (UUID) rfq.get("company_id");
    long quotes = jdbc.queryForObject("SELECT count(*) FROM purchasing.rfq_quote WHERE rfq_id = ?", Long.class, rfqId);
    int required = requiredQuotes(company, estimated((UUID) rfq.get("requisition_id")));
    rules.enforce("PCI_P2P_2_MIN_QUOTES", company, quotes < required, quotes, required);
    Map<String, Object> quote = support.row("rfq_quote", quoteId, false);
    if (!rfqId.equals(quote.get("rfq_id"))) {
      throw new BusinessException("PUR_QUOTE_NOT_IN_RFQ");
    }
    jdbc.update("UPDATE purchasing.rfq SET status = 'AWARDED', awarded_quote_id = ?, decision_reason = ? WHERE id = ?",
        quoteId, reason, rfqId);
    audit.record("purchasing", "Rfq", (String) rfq.get("number"), "AWARD", null,
        Map.of("supplier", quote.get("supplier_id").toString(), "quotes", quotes, "required", required), reason,
        company);
    return comparison(rfqId);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> rfqs(UUID companyId, int page, int size) {
    access.require("purchasing:rfq:read");
    String where = " FROM purchasing.rfq q JOIN purchasing.requisition r ON r.id = q.requisition_id "
        + "WHERE q.company_id = ?";
    return support.page("SELECT count(*)" + where, "SELECT q.id, q.number, q.status, q.deadline, q.buyer, "
        + "r.number AS requisition_number, r.estimated_total, (SELECT count(*) FROM purchasing.rfq_quote x WHERE "
        + "x.rfq_id = q.id) AS quotes" + where + " ORDER BY q.created_at DESC", page, size, companyId);
  }

  // ------------------------------------------------------------------ contracts

  public UUID createContract(UUID companyId, ContractCommand c) {
    access.require("purchasing:contract:create");
    partners.requireUsable(c.supplierId(), "SUPPLIER");
    if (c.validTo().isBefore(c.validFrom())) {
      throw new BusinessException("PUR_CONTRACT_DATES_INVALID");
    }
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "PURCHASE_CONTRACT", c.validFrom());
    jdbc.update("INSERT INTO purchasing.contract (id, company_id, number, supplier_id, title, valid_from, valid_to, "
        + "terms, alert_days, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId,
        number, c.supplierId(), c.title(), c.validFrom(), c.validTo(), c.terms(),
        c.alertDays() == null ? 30 : c.alertDays(), support.me(), PurchasingSupport.now());
    for (ContractPrice p : c.prices() == null ? List.<ContractPrice>of() : c.prices()) {
      jdbc.update("INSERT INTO purchasing.contract_price (contract_id, item_id, unit_price, discount_pct, min_qty) "
          + "VALUES (?, ?, ?, ?, ?)", id, p.itemId(), p.unitPrice(),
          p.discountPct() == null ? BigDecimal.ZERO : p.discountPct(),
          p.minQty() == null ? BigDecimal.ZERO : p.minQty());
    }
    audit.record("purchasing", "Contract", number, "CREATE", null, Map.of("supplier", c.supplierId().toString(),
        "to", c.validTo().toString()), null, companyId);
    return id;
  }

  /** A contract becomes usable once validated by another user than its author. */
  public void validateContract(UUID contractId) {
    access.require("purchasing:contract:validate");
    Map<String, Object> c = support.row("contract", contractId, true);
    if (!"DRAFT".equals(c.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_DOCUMENT_NOT_EDITABLE", c.get("number"), c.get("status"));
    }
    sod.assertDistinct("PUR_CONTRACT_VALIDATION", (String) c.get("created_by"), support.me());
    jdbc.update("UPDATE purchasing.contract SET status = 'ACTIVE', validated_by = ? WHERE id = ?", support.me(),
        contractId);
    audit.record("purchasing", "Contract", (String) c.get("number"), "VALIDATE", Map.of("status", "DRAFT"),
        Map.of("status", "ACTIVE"), null, (UUID) c.get("company_id"));
  }

  /** Net contract price of an item at a date for a quantity (best applicable band). */
  Optional<BigDecimal> contractPrice(UUID contractId, UUID itemId, LocalDate date, BigDecimal qty) {
    Map<String, Object> c = support.row("contract", contractId, false);
    if (!"ACTIVE".equals(c.get("status")) || date.isBefore(PurchasingSupport.date(c, "valid_from"))
        || date.isAfter(PurchasingSupport.date(c, "valid_to"))) {
      throw new BusinessException("PUR_CONTRACT_NOT_APPLICABLE", c.get("number"));
    }
    return jdbc.queryForList("SELECT unit_price, discount_pct FROM purchasing.contract_price WHERE contract_id = ? "
        + "AND item_id = ? AND min_qty <= ? ORDER BY min_qty DESC LIMIT 1", contractId, itemId, qty).stream()
        .findFirst().map(p -> ((BigDecimal) p.get("unit_price")).multiply(BigDecimal.ONE.subtract(
            ((BigDecimal) p.get("discount_pct")).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)))
            .setScale(4, RoundingMode.HALF_UP));
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> contracts(UUID companyId, int page, int size) {
    access.require("purchasing:contract:read");
    String where = " FROM purchasing.contract WHERE company_id = ?";
    return support.page("SELECT count(*)" + where, "SELECT id, number, supplier_id, title, valid_from, valid_to, "
        + "status, created_by, validated_by" + where + " ORDER BY valid_to", page, size, companyId);
  }
}
