package dz.dnd.erp.purchasing.internal;

import dz.dnd.erp.budget.BudgetControl;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.masterdata.DualQuantity;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.WorkflowCompleted;
import dz.dnd.erp.platform.api.WorkflowService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Purchase requisitions (PCI 0: real need, specifications, valid cost centre; PCI 1: approval circuit by
 * thresholds and budget commitment at approval). The requester never approves its own requisition: the
 * workflow engine refuses self-approval.
 */
@Service
@Transactional
public class RequisitionService {

  public static final String DOCUMENT_TYPE = "PURCHASE_REQUISITION";
  public static final String COMMITMENT_TYPE = "RequisitionLine";

  /** Requisition line command. */
  public record LineCommand(UUID itemId, String description, String specifications, BigDecimal qtyPrimary,
      BigDecimal qtySecondary, BigDecimal estimatedPrice) {
  }

  /** Requisition command. */
  public record RequisitionCommand(String costCenter, LocalDate neededBy, String description, String justification,
      List<LineCommand> lines) {
  }

  private final JdbcTemplate jdbc;
  private final PurchasingSupport support;
  private final ItemCatalog items;
  private final Ledger ledger;
  private final BudgetControl budget;
  private final WorkflowService workflow;
  private final AccessControl access;
  private final NumberingService numbering;
  private final Parameters parameters;
  private final AuditTrail audit;

  RequisitionService(JdbcTemplate jdbc, PurchasingSupport support, ItemCatalog items, Ledger ledger,
      BudgetControl budget, WorkflowService workflow, AccessControl access, NumberingService numbering,
      Parameters parameters, AuditTrail audit) {
    this.jdbc = jdbc;
    this.support = support;
    this.items = items;
    this.ledger = ledger;
    this.budget = budget;
    this.workflow = workflow;
    this.access = access;
    this.numbering = numbering;
    this.parameters = parameters;
    this.audit = audit;
  }

  public UUID create(UUID companyId, RequisitionCommand c) {
    access.require("purchasing:requisition:create");
    validate(companyId, c);
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, DOCUMENT_TYPE, LocalDate.now());
    jdbc.update("INSERT INTO purchasing.requisition (id, company_id, number, requester, cost_center, needed_by, "
        + "description, justification, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number,
        support.me(), c.costCenter(), c.neededBy(), c.description(), c.justification(), PurchasingSupport.now());
    saveLines(id, c.lines());
    audit.record("purchasing", "Requisition", number, "CREATE", null, Map.of("costCenter", c.costCenter(),
        "lines", c.lines().size()), null, companyId);
    return id;
  }

  /** Requisition proposed by the system for another module (no permission check; validations apply). */
  UUID propose(UUID companyId, RequisitionCommand c) {
    validate(companyId, c);
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, DOCUMENT_TYPE, LocalDate.now());
    jdbc.update("INSERT INTO purchasing.requisition (id, company_id, number, requester, cost_center, needed_by, "
        + "description, justification, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number,
        support.me(), c.costCenter(), c.neededBy(), c.description(), c.justification(), PurchasingSupport.now());
    saveLines(id, c.lines());
    audit.record("purchasing", "Requisition", number, "PROPOSE", null, Map.of("costCenter", c.costCenter(),
        "lines", c.lines().size()), c.justification(), companyId);
    return id;
  }

  public void update(UUID id, RequisitionCommand c) {
    access.require("purchasing:requisition:update");
    Map<String, Object> r = support.row("requisition", id, true);
    if (!"DRAFT".equals(r.get("status")) && !"REJECTED".equals(r.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_DOCUMENT_NOT_EDITABLE", r.get("number"), r.get("status"));
    }
    if (!support.me().equals(r.get("requester"))) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "PUR_NOT_REQUESTER", r.get("number"));
    }
    validate((UUID) r.get("company_id"), c);
    jdbc.update("DELETE FROM purchasing.requisition_line WHERE requisition_id = ?", id);
    jdbc.update("UPDATE purchasing.requisition SET cost_center = ?, needed_by = ?, description = ?, justification = ?, "
        + "status = 'DRAFT', version = version + 1 WHERE id = ?", c.costCenter(), c.neededBy(), c.description(),
        c.justification(), id);
    saveLines(id, c.lines());
    audit.record("purchasing", "Requisition", (String) r.get("number"), "UPDATE", Map.of("status", r.get("status")),
        Map.of("lines", c.lines().size()), null, (UUID) r.get("company_id"));
  }

  /** PCI 0: the need is justified, specified and charged to an existing cost centre. */
  private void validate(UUID companyId, RequisitionCommand c) {
    if (c.costCenter() == null || c.costCenter().isBlank()) {
      throw new BusinessException("PCI_P2P_0_COST_CENTER_REQUIRED");
    }
    ledger.requireAnalyticValue(companyId, "CC", c.costCenter());
    if (c.justification() == null || c.justification().trim().length() < 10) {
      throw new BusinessException("PCI_P2P_0_JUSTIFICATION_REQUIRED");
    }
    if (c.lines() == null || c.lines().isEmpty()) {
      throw new BusinessException("PUR_LINES_REQUIRED");
    }
    boolean specsRequired = parameters.bool("purchasing.requisition.specifications-required", companyId, true);
    for (LineCommand l : c.lines()) {
      ItemCatalog.ItemView item = items.requireUsable(l.itemId());
      if (specsRequired && (l.specifications() == null || l.specifications().isBlank())) {
        throw new BusinessException("PCI_P2P_0_SPECIFICATIONS_REQUIRED", item.code());
      }
      items.checkDualQuantity(l.itemId(), new DualQuantity(l.qtyPrimary(), l.qtySecondary()));
    }
  }

  private void saveLines(UUID requisitionId, List<LineCommand> lines) {
    BigDecimal total = BigDecimal.ZERO;
    int n = 1;
    for (LineCommand l : lines) {
      DualQuantity q = items.checkDualQuantity(l.itemId(), new DualQuantity(l.qtyPrimary(), l.qtySecondary()));
      jdbc.update("INSERT INTO purchasing.requisition_line (id, requisition_id, line_no, item_id, description, "
          + "specifications, qty_primary, qty_secondary, estimated_price) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
          UUID.randomUUID(), requisitionId, n++, l.itemId(), l.description(), l.specifications(), q.primary(),
          q.secondary(), l.estimatedPrice());
      total = total.add(pricedQuantity(l.itemId(), q.primary(), q.secondary()).multiply(l.estimatedPrice()));
    }
    jdbc.update("UPDATE purchasing.requisition SET estimated_total = ? WHERE id = ?",
        total.setScale(2, RoundingMode.HALF_UP), requisitionId);
  }

  /** Quantity on which the price applies: real weight for catch-weight items, else the primary quantity. */
  private BigDecimal pricedQuantity(UUID itemId, BigDecimal primary, BigDecimal secondary) {
    return items.requireUsable(itemId).catchWeight() && secondary != null ? secondary : primary;
  }

  /** Submission to the approval circuit of the company (thresholds and approvers are parameters). */
  public Map<String, Object> submit(UUID id) {
    access.require("purchasing:requisition:create");
    Map<String, Object> r = support.row("requisition", id, true);
    if (!"DRAFT".equals(r.get("status")) && !"REJECTED".equals(r.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_DOCUMENT_NOT_EDITABLE", r.get("number"), r.get("status"));
    }
    if (!support.me().equals(r.get("requester"))) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "PUR_NOT_REQUESTER", r.get("number"));
    }
    jdbc.update("UPDATE purchasing.requisition SET status = 'SUBMITTED', submitted_at = ?, version = version + 1 "
        + "WHERE id = ?", PurchasingSupport.now(), id);
    audit.record("purchasing", "Requisition", (String) r.get("number"), "SUBMIT", Map.of("status", r.get("status")),
        Map.of("status", "SUBMITTED"), null, (UUID) r.get("company_id"));
    workflow.start(new WorkflowService.StartRequest((UUID) r.get("company_id"), DOCUMENT_TYPE, id.toString(),
        "DA " + r.get("number") + " — " + r.get("description"), (BigDecimal) r.get("estimated_total"),
        Map.of("costCenter", (String) r.get("cost_center"))));
    return get(id);
  }

  /** End of the approval circuit: budget commitment per line (PCI 1) or rejection. */
  @EventListener
  public void onWorkflowCompleted(WorkflowCompleted event) {
    if (!DOCUMENT_TYPE.equals(event.documentType())) {
      return;
    }
    UUID id = UUID.fromString(event.documentId());
    Map<String, Object> r = support.row("requisition", id, true);
    UUID company = (UUID) r.get("company_id");
    if (event.outcome() != WorkflowService.Status.APPROVED) {
      jdbc.update("UPDATE purchasing.requisition SET status = 'REJECTED', version = version + 1 WHERE id = ?", id);
      audit.record("purchasing", "Requisition", (String) r.get("number"), "REJECT", Map.of("status", "SUBMITTED"),
          Map.of("status", "REJECTED"), event.comment(), company);
      return;
    }
    if (parameters.bool("purchasing.budget-control", company, true)) {
      for (Map<String, Object> l : lines(id)) {
        BigDecimal amount = pricedQuantity((UUID) l.get("item_id"), (BigDecimal) l.get("qty_primary"),
            (BigDecimal) l.get("qty_secondary")).multiply((BigDecimal) l.get("estimated_price"))
            .setScale(2, RoundingMode.HALF_UP);
        if (amount.signum() > 0) {
          budget.commit(new BudgetControl.CommitmentRequest(company, "purchasing", COMMITMENT_TYPE,
              l.get("id").toString(), support.receiptAccount((UUID) l.get("item_id")), (String) r.get("cost_center"),
              LocalDate.now(), amount));
        }
      }
    }
    jdbc.update("UPDATE purchasing.requisition SET status = 'APPROVED', approved_at = ?, version = version + 1 "
        + "WHERE id = ?", PurchasingSupport.now(), id);
    audit.record("purchasing", "Requisition", (String) r.get("number"), "APPROVE", Map.of("status", "SUBMITTED"),
        Map.of("status", "APPROVED", "by", String.valueOf(event.lastDecidedBy())), null, company);
  }

  public void cancel(UUID id, String reason) {
    access.require("purchasing:requisition:update");
    PurchasingSupport.requireReason(reason);
    Map<String, Object> r = support.row("requisition", id, true);
    String status = (String) r.get("status");
    if ("ORDERED".equals(status) || "CANCELLED".equals(status)) {
      throw new BusinessException(HttpStatus.CONFLICT, "PUR_DOCUMENT_NOT_EDITABLE", r.get("number"), status);
    }
    if ("SUBMITTED".equals(status)) {
      workflow.cancel(DOCUMENT_TYPE, id.toString(), reason);
    }
    if ("APPROVED".equals(status)) {
      for (Map<String, Object> l : lines(id)) {
        try {
          budget.cancel(COMMITMENT_TYPE, l.get("id").toString());
        } catch (BusinessException e) {
          // no commitment for this line (budget control disabled or zero amount)
        }
      }
    }
    jdbc.update("UPDATE purchasing.requisition SET status = 'CANCELLED', version = version + 1 WHERE id = ?", id);
    audit.record("purchasing", "Requisition", (String) r.get("number"), "CANCEL", Map.of("status", status),
        Map.of("status", "CANCELLED"), reason, (UUID) r.get("company_id"));
  }

  List<Map<String, Object>> lines(UUID requisitionId) {
    return jdbc.queryForList("SELECT * FROM purchasing.requisition_line WHERE requisition_id = ? ORDER BY line_no",
        requisitionId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID id) {
    access.require("purchasing:requisition:read");
    Map<String, Object> r = new LinkedHashMap<>(support.row("requisition", id, false));
    r.put("lines", support.withItemCodes(lines(id)));
    r.put("workflow", workflow.find(DOCUMENT_TYPE, id.toString()).orElse(null));
    return r;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, boolean mine, int page, int size) {
    access.require("purchasing:requisition:read");
    String where = " FROM purchasing.requisition WHERE company_id = ? AND (? = '' OR status = ?) AND (? = '' OR "
        + "requester = ?)";
    String s = status == null ? "" : status;
    String requester = mine ? support.me() : "";
    return support.page("SELECT count(*)" + where, "SELECT id, number, requester, cost_center, description, status, "
        + "estimated_total, needed_by, created_at" + where + " ORDER BY created_at DESC", page, size, companyId, s, s,
        requester, requester);
  }
}
