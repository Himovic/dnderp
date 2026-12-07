package dz.dnd.erp.maintenance.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.purchasing.PurchaseRequisitions;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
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
 * Intervention requests and work orders (maintenance PCI 0 to 6): a qualified request is turned into a work order by
 * another user than the requester; diagnosis against the equipment history; HSE permit and lockout before execution
 * (the permit validator is not the only executor); spare parts reserved at release and issued by the store against
 * the work order only, posted; actual hours, report and consumed parts before submission; external services above the
 * commitment threshold go through a purchase requisition and the contractor report is validated by maintenance
 * management; acceptance by production (not by an executor) with joint lockout lifting; valuation frozen at submission
 * and complete before closing, closing by another user than the executors. Spare parts below their reorder point
 * propose a purchase requisition.
 */
@Service
@Transactional
public class WorkOrderService {

  private static final Set<String> CRITICALITIES = Set.of("SAFETY", "STOP", "DEGRADED");
  private static final String SOURCE = "WorkOrder";

  public record Assignment(String technician, LocalDate date, BigDecimal hours) {
  }

  private final JdbcTemplate jdbc;
  private final EquipmentService equipment;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final StockService stock;
  private final Ledger ledger;
  private final PartnerDirectory partners;
  private final PurchaseRequisitions requisitions;
  private final ContractService contracts;

  WorkOrderService(JdbcTemplate jdbc, EquipmentService equipment, AccessControl access, SegregationOfDuties sod,
      ControlRules rules, Parameters parameters, NumberingService numbering, AuditTrail audit,
      Notifications notifications, StockService stock, Ledger ledger, PartnerDirectory partners,
      PurchaseRequisitions requisitions, ContractService contracts) {
    this.jdbc = jdbc;
    this.equipment = equipment;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.notifications = notifications;
    this.stock = stock;
    this.ledger = ledger;
    this.partners = partners;
    this.requisitions = requisitions;
    this.contracts = contracts;
  }

  private String me() {
    return equipment.me();
  }

  private Map<String, Object> lock(UUID workorderId) {
    return jdbc.queryForList("SELECT * FROM maintenance.workorder WHERE id = ? FOR UPDATE", workorderId).stream()
        .findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "workorder",
            workorderId));
  }

  private static void requireStatus(Map<String, Object> wo, String... statuses) {
    if (!List.of(statuses).contains(wo.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "MNT_STATUS_INVALID", wo.get("number"), wo.get("status"));
    }
  }

  private void update(String sql, Object... args) {
    jdbc.update("UPDATE maintenance.workorder SET " + sql, args);
  }

  // ------------------------------------------------------------------ requests (PCI 0)

  public UUID request(UUID companyId, UUID equipmentId, String description, String criticality,
      boolean equipmentDown) {
    access.require("maintenance:request:create");
    if (description == null || description.trim().length() < 15) {
      throw new BusinessException("MNT_REQUEST_DESCRIPTION_REQUIRED");
    }
    if (!CRITICALITIES.contains(criticality)) {
      throw new BusinessException("MNT_CRITICALITY_REQUIRED");
    }
    Map<String, Object> e = equipment.row("equipment", equipmentId);
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "MAINTENANCE_DI", LocalDate.now());
    jdbc.update("INSERT INTO maintenance.request (id, company_id, number, equipment_id, description, criticality, "
        + "equipment_down, requested_by, requested_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number,
        equipmentId, description, criticality, equipmentDown, me(), Timestamp.from(Instant.now()));
    if (equipmentDown) {
      jdbc.update("UPDATE maintenance.equipment SET status = 'DOWN', down_since = coalesce(down_since, now()) WHERE id "
          + "= ?", equipmentId);
    }
    audit.record("maintenance", "Request", number, "CREATE", null, Map.of("equipment", e.get("code"), "criticality",
        criticality, "down", equipmentDown), description, companyId);
    notifications.notifyRole("MAINTENANCE_MANAGER", "MAINTENANCE", "DI " + number + " (" + criticality + ") — "
        + e.get("code"), description, "/maintenance/requests");
    return id;
  }

  /** The request becomes a corrective work order, decided by another user than the requester (PCI 0). */
  public UUID convert(UUID requestId, LocalDate plannedDate) {
    access.require("maintenance:workorder:create");
    Map<String, Object> r = jdbc.queryForList("SELECT * FROM maintenance.request WHERE id = ? FOR UPDATE", requestId)
        .stream().findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "request",
            requestId));
    if (!"OPEN".equals(r.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "MNT_STATUS_INVALID", r.get("number"), r.get("status"));
    }
    sod.assertDistinct("MNT_REQUEST_TO_WORKORDER", (String) r.get("requested_by"), me());
    UUID company = (UUID) r.get("company_id");
    UUID id = UUID.randomUUID();
    String number = numbering.next(company, "MAINTENANCE_WO", LocalDate.now());
    int priority = switch ((String) r.get("criticality")) {
      case "SAFETY", "STOP" -> 1;
      default -> 2;
    };
    jdbc.update("INSERT INTO maintenance.workorder (id, company_id, number, kind, equipment_id, request_id, priority, "
        + "title, planned_date, downtime_start, created_by, created_at) VALUES (?, ?, ?, 'CORRECTIVE', ?, ?, ?, ?, "
        + "?, ?, "
        + "?, ?)", id, company, number, r.get("equipment_id"), requestId, priority, "DI " + r.get("number") + " — "
        + abbreviate((String) r.get("description")), plannedDate == null ? LocalDate.now() : plannedDate,
        Boolean.TRUE.equals(r.get("equipment_down")) ? r.get("requested_at") : null, me(),
        Timestamp.from(Instant.now()));
    jdbc.update("UPDATE maintenance.request SET status = 'CONVERTED', decided_by = ?, workorder_id = ? WHERE id = ?",
        me(), id, requestId);
    audit.record("maintenance", "WorkOrder", number, "CREATE", null, Map.of("request", r.get("number")), null,
        company);
    return id;
  }

  public void rejectRequest(UUID requestId, String reason) {
    access.require("maintenance:workorder:create");
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Map<String, Object> r = equipment.row("request", requestId);
    sod.assertDistinct("MNT_REQUEST_TO_WORKORDER", (String) r.get("requested_by"), me());
    jdbc.update("UPDATE maintenance.request SET status = 'REJECTED', decided_by = ?, decision_comment = ? WHERE id = ? "
        + "AND status = 'OPEN'", me(), reason, requestId);
  }

  private static String abbreviate(String s) {
    return s.length() <= 200 ? s : s.substring(0, 197) + "...";
  }

  // ------------------------------------------------------------------ planning, diagnosis, permit (PCI 1, 2)

  /** Diagnosis (PCI 1): recorded with the equipment history, which is returned with the work order. */
  public Map<String, Object> diagnose(UUID workorderId, String diagnosis) {
    access.require("maintenance:diagnosis:create");
    if (diagnosis == null || diagnosis.trim().length() < 15) {
      throw new BusinessException("MNT_DIAGNOSIS_REQUIRED");
    }
    Map<String, Object> wo = lock(workorderId);
    requireStatus(wo, "CREATED", "RELEASED", "IN_PROGRESS");
    update("diagnosis = ?, diagnosed_by = ?, version = version + 1 WHERE id = ?", diagnosis, me(), workorderId);
    return get(workorderId);
  }

  public Map<String, Object> addPart(UUID workorderId, UUID itemId, BigDecimal qty) {
    access.require("maintenance:workorder:update");
    Map<String, Object> wo = lock(workorderId);
    requireStatus(wo, "CREATED", "RELEASED", "IN_PROGRESS");
    if (qty == null || qty.signum() <= 0) {
      throw new BusinessException("MNT_QTY_INVALID");
    }
    UUID part = UUID.randomUUID();
    jdbc.update("INSERT INTO maintenance.wo_part (id, workorder_id, item_id, qty_planned) VALUES (?, ?, ?, ?)", part,
        workorderId, itemId, qty);
    if (!"CREATED".equals(wo.get("status"))) {
      reserve((UUID) wo.get("company_id"), part, itemId, qty, workorderId);
    }
    return get(workorderId);
  }

  /** Release (planning): technicians assigned, parts reserved FEFO. */
  public Map<String, Object> release(UUID workorderId, List<Assignment> assignments) {
    access.require("maintenance:workorder:create");
    Map<String, Object> wo = lock(workorderId);
    requireStatus(wo, "CREATED");
    if (assignments == null || assignments.isEmpty()) {
      throw new BusinessException("MNT_ASSIGNMENT_REQUIRED");
    }
    for (Assignment a : assignments) {
      jdbc.update("INSERT INTO maintenance.wo_assignment (workorder_id, technician, work_date, planned_hours) VALUES "
          + "(?, ?, ?, ?) ON CONFLICT (workorder_id, technician, work_date) DO UPDATE SET planned_hours = "
          + "EXCLUDED.planned_hours", workorderId, a.technician(), a.date() == null ? wo.get("planned_date")
          : a.date(), a.hours());
    }
    UUID company = (UUID) wo.get("company_id");
    for (Map<String, Object> p : jdbc.queryForList("SELECT * FROM maintenance.wo_part WHERE workorder_id = ?",
        workorderId)) {
      BigDecimal free = stock.available(company, (UUID) p.get("item_id")).stream()
          .map(StockService.StockLine::freePrimary).reduce(BigDecimal.ZERO, BigDecimal::add);
      reserve(company, (UUID) p.get("id"), (UUID) p.get("item_id"), ((BigDecimal) p.get("qty_planned")).min(free),
          workorderId);
    }
    update("status = 'RELEASED', version = version + 1 WHERE id = ?", workorderId);
    audit.record("maintenance", "WorkOrder", (String) wo.get("number"), "RELEASE", Map.of("status", "CREATED"),
        Map.of("status", "RELEASED", "technicians", assignments.size()), null, company);
    return get(workorderId);
  }

  /** FEFO reservation of a planned part (SCE-032), its allocations kept for the issue. */
  private void reserve(UUID company, UUID woPartId, UUID itemId, BigDecimal qty, UUID workorderId) {
    if (qty.signum() <= 0) {
      return;
    }
    for (StockService.Allocation a : stock.reserve(company, itemId, qty, SOURCE, workorderId.toString())) {
      jdbc.update("INSERT INTO maintenance.wo_part_allocation (id, wo_part_id, lot_id, location_id, qty_remaining) "
          + "VALUES (?, ?, ?, ?, ?)", UUID.randomUUID(), woPartId, a.lotId(), a.locationId(), a.qtyPrimary());
    }
  }

  /** HSE work permit and lockout (PCI 2), validated by maintenance management. */
  public Map<String, Object> validatePermit(UUID workorderId, String permitNumber, boolean lockout) {
    access.require("maintenance:permit:validate");
    if (permitNumber == null || permitNumber.isBlank()) {
      throw new BusinessException("MNT_PERMIT_NUMBER_REQUIRED");
    }
    Map<String, Object> wo = lock(workorderId);
    requireStatus(wo, "CREATED", "RELEASED");
    update("permit_number = ?, permit_validated_by = ?, permit_validated_at = now(), lockout = ?, version = version "
        + "+ 1 "
        + "WHERE id = ?", permitNumber, me(), lockout, workorderId);
    audit.record("maintenance", "WorkOrder", (String) wo.get("number"), "PERMIT", null, Map.of("permit", permitNumber,
        "lockout", lockout), null, (UUID) wo.get("company_id"));
    return get(workorderId);
  }

  /**
   * Start of the work (PCI 2): a validated permit is required for critical or flagged equipment; the permit validator
   * is never the only executor.
   */
  public Map<String, Object> start(UUID workorderId) {
    access.require("maintenance:workorder:update");
    Map<String, Object> wo = lock(workorderId);
    requireStatus(wo, "RELEASED");
    Map<String, Object> e = equipment.row("equipment", (UUID) wo.get("equipment_id"));
    boolean needsPermit = "A".equals(e.get("criticality")) || Boolean.TRUE.equals(e.get("permit_required"));
    rules.enforce("MNT_PERMIT_REQUIRED", (UUID) wo.get("company_id"), needsPermit && wo.get("permit_validated_by")
        == null, wo.get("number"), e.get("code"));
    String validator = (String) wo.get("permit_validated_by");
    if (validator != null) {
      Set<String> executors = new LinkedHashSet<>(jdbc.queryForList("SELECT DISTINCT technician FROM "
          + "maintenance.wo_assignment WHERE workorder_id = ?", String.class, workorderId));
      executors.add(me());
      if (executors.size() == 1) {
        sod.assertDistinct("MNT_PERMIT", validator, executors.iterator().next());
      }
    }
    update("status = 'IN_PROGRESS', started_at = now(), version = version + 1 WHERE id = ?", workorderId);
    audit.record("maintenance", "WorkOrder", (String) wo.get("number"), "START", Map.of("status", "RELEASED"),
        Map.of("status", "IN_PROGRESS"), null, (UUID) wo.get("company_id"));
    return get(workorderId);
  }

  // ------------------------------------------------------------------ execution (PCI 3, 4)

  /**
   * Spare part issue by the store (PCI 3): only against a released / in-progress work order, FEFO from the
   * reservation, posted to the maintenance expense of the equipment's cost centre. Reorder point checked.
   */
  public Map<String, Object> issuePart(UUID woPartId, BigDecimal qty) {
    access.require("maintenance:issue:create");
    Map<String, Object> p = jdbc.queryForList("SELECT * FROM maintenance.wo_part WHERE id = ? FOR UPDATE", woPartId)
        .stream().findFirst().orElseThrow(() -> new BusinessException("MNT_NO_VALID_WORKORDER"));
    Map<String, Object> wo = lock((UUID) p.get("workorder_id"));
    if (!List.of("RELEASED", "IN_PROGRESS").contains(wo.get("status"))) {
      throw new BusinessException("MNT_NO_VALID_WORKORDER", wo.get("number"), wo.get("status"));
    }
    if (qty == null || qty.signum() <= 0) {
      throw new BusinessException("MNT_QTY_INVALID");
    }
    UUID company = (UUID) wo.get("company_id");
    UUID item = (UUID) p.get("item_id");
    Map<String, Object> e = equipment.row("equipment", (UUID) wo.get("equipment_id"));
    BigDecimal own = jdbc.queryForObject("SELECT coalesce(sum(qty_remaining), 0) FROM maintenance.wo_part_allocation "
        + "WHERE wo_part_id = ?", BigDecimal.class, woPartId);
    BigDecimal free = stock.available(company, item).stream().map(StockService.StockLine::freePrimary)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    if (own.add(free).compareTo(qty) < 0) {
      throw new BusinessException("MNT_PART_SHORTAGE", qty.subtract(own.add(free)).toPlainString());
    }
    BigDecimal remaining = qty;
    BigDecimal value = BigDecimal.ZERO;
    // the work order's own reservation first, then free stock (FEFO)
    for (Map<String, Object> a : jdbc.queryForList("SELECT * FROM maintenance.wo_part_allocation WHERE wo_part_id = ? "
        + "AND qty_remaining > 0 FOR UPDATE", woPartId)) {
      if (remaining.signum() <= 0) {
        break;
      }
      BigDecimal take = remaining.min((BigDecimal) a.get("qty_remaining"));
      value = value.add(issueLine(wo, e, woPartId, item, (UUID) a.get("lot_id"), (UUID) a.get("location_id"), take));
      jdbc.update("UPDATE maintenance.wo_part_allocation SET qty_remaining = qty_remaining - ? WHERE id = ?", take,
          a.get("id"));
      remaining = remaining.subtract(take);
    }
    for (StockService.StockLine l : stock.available(company, item)) {
      if (remaining.signum() <= 0) {
        break;
      }
      BigDecimal take = remaining.min(l.freePrimary());
      if (take.signum() > 0) {
        value = value.add(issueLine(wo, e, woPartId, item, l.lotId(), l.locationId(), take));
        remaining = remaining.subtract(take);
      }
    }
    if (remaining.signum() > 0) {
      throw new BusinessException("MNT_PART_SHORTAGE", remaining.toPlainString());
    }
    jdbc.update("UPDATE maintenance.wo_part SET qty_issued = qty_issued + ?, value = value + ? WHERE id = ?", qty,
        value, woPartId);
    reorder(company, item);
    return get((UUID) wo.get("id"));
  }

  private BigDecimal issueLine(Map<String, Object> wo, Map<String, Object> e, UUID woPartId, UUID item, UUID lot,
      UUID location, BigDecimal qty) {
    UUID company = (UUID) wo.get("company_id");
    StockService.Issued issued = stock.issue(company, item, lot, location, qty, null, SOURCE, wo.get("id").toString(),
        "OT " + wo.get("number"));
    jdbc.update("INSERT INTO maintenance.wo_part_issue (id, wo_part_id, lot_id, location_id, qty, value, issued_by, "
        + "issued_at) VALUES (?, ?, ?, ?, ?, ?, ?, now())", UUID.randomUUID(), woPartId, lot, location, qty,
        issued.value(), me());
    if (issued.value().signum() > 0) {
      ledger.post(new Ledger.PostingRequest(company, "MAINTENANCE_CONSUMPTION", LocalDate.now(),
          (String) wo.get("number"), "Pièces OT " + wo.get("number") + " — " + e.get("code"), null, null,
          Map.of("value", issued.value()), Map.of("expenseAccount", parameters.string("maintenance.expense-account",
              company, "615"), "stockAccount", issued.stockAccount()), e.get("cost_center") == null ? Map.of()
              : Map.of("CC", (String) e.get("cost_center")), "maintenance", "PartIssue",
          issued.movementId().toString()));
    }
    return issued.value();
  }

  /** Reorder point of a spare part: below it, a purchase requisition is proposed (once while it is open). */
  private void reorder(UUID company, UUID item) {
    Map<String, Object> sp = jdbc.queryForList("SELECT * FROM maintenance.spare_part WHERE company_id = ? AND item_id "
        + "= ? FOR UPDATE", company, item).stream().findFirst().orElse(null);
    if (sp == null) {
      return;
    }
    BigDecimal free = stock.available(company, item).stream().map(StockService.StockLine::freePrimary)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    if (free.compareTo((BigDecimal) sp.get("reorder_point")) >= 0) {
      return;
    }
    UUID open = (UUID) sp.get("open_requisition_id");
    if (open != null && requisitions.numberAndStatus(open).map(s -> !List.of("ORDERED", "REJECTED", "CANCELLED",
        "CLOSED").contains(s[1])).orElse(false)) {
      return;
    }
    BigDecimal price = jdbc.queryForObject("SELECT coalesce(round(sum(i.value) / nullif(sum(i.qty), 0), 4), 0) FROM "
        + "maintenance.wo_part_issue i JOIN maintenance.wo_part p ON p.id = i.wo_part_id WHERE p.item_id = ?",
        BigDecimal.class, item);
    UUID da = requisitions.propose(company, (String) sp.get("cost_center"), "Réapprovisionnement pièce de rechange",
        "Stock libre " + free.toPlainString() + " sous le point de commande " + sp.get("reorder_point"),
        List.of(new PurchaseRequisitions.Line(item, "Pièce de rechange", "Selon référence constructeur de la pièce",
            (BigDecimal) sp.get("reorder_qty"), price)));
    jdbc.update("UPDATE maintenance.spare_part SET open_requisition_id = ? WHERE company_id = ? AND item_id = ?", da,
        company, item);
  }

  public void setReorderPoint(UUID companyId, UUID itemId, BigDecimal point, BigDecimal qty, String costCenter) {
    access.require("maintenance:sparepart:update");
    jdbc.update("INSERT INTO maintenance.spare_part (company_id, item_id, reorder_point, reorder_qty, cost_center) "
        + "VALUES (?, ?, ?, ?, ?) ON CONFLICT (company_id, item_id) DO UPDATE SET reorder_point = "
        + "EXCLUDED.reorder_point, "
        + "reorder_qty = EXCLUDED.reorder_qty, cost_center = EXCLUDED.cost_center", companyId, itemId, point, qty,
        costCenter);
  }

  /** Actual hours of a technician (PCI 4). */
  public Map<String, Object> recordLabour(UUID workorderId, String technician, LocalDate date, BigDecimal hours) {
    access.require("maintenance:workorder:update");
    Map<String, Object> wo = lock(workorderId);
    requireStatus(wo, "IN_PROGRESS");
    if (hours == null || hours.signum() <= 0) {
      throw new BusinessException("MNT_QTY_INVALID");
    }
    jdbc.update("INSERT INTO maintenance.wo_labour (id, workorder_id, technician, work_date, hours, recorded_by, "
        + "recorded_at) VALUES (?, ?, ?, ?, ?, ?, now())", UUID.randomUUID(), workorderId, technician == null ? me()
        : technician, date == null ? LocalDate.now() : date, hours, me());
    return get(workorderId);
  }

  /**
   * External service (PCI 1): by a validated supplier; above the commitment threshold ({@code
   * MNT_SUBCONTRACT_THRESHOLD}) it must be backed by an approved purchase requisition (purchasing workflow, budget).
   */
  public Map<String, Object> addExternal(UUID workorderId, UUID supplierId, String description, BigDecimal amount,
      UUID requisitionId) {
    return addExternal(workorderId, supplierId, description, amount, requisitionId, null);
  }

  /**
   * External service, optionally under a validated contractor contract (MAI-122): the contract must be in force, with
   * the same supplier, cover the equipment and keep within its ceiling; a validated contract is the commitment, so the
   * purchase requisition threshold does not apply to it.
   */
  public Map<String, Object> addExternal(UUID workorderId, UUID supplierId, String description, BigDecimal amount,
      UUID requisitionId, UUID contractId) {
    access.require("maintenance:workorder:update");
    Map<String, Object> wo = lock(workorderId);
    requireStatus(wo, "RELEASED", "IN_PROGRESS");
    partners.requireUsable(supplierId, "SUPPLIER");
    if (amount == null || amount.signum() < 0 || description == null || description.trim().length() < 5) {
      throw new BusinessException("MNT_EXTERNAL_INVALID");
    }
    UUID company = (UUID) wo.get("company_id");
    boolean above = rules.rule("MNT_SUBCONTRACT_THRESHOLD", company).filter(r -> r.mode() != ControlRules.Mode.OFF
        && r.threshold() != null).map(r -> amount.compareTo(r.threshold()) > 0).orElse(false);
    boolean approved = requisitionId != null && requisitions.numberAndStatus(requisitionId).map(r -> List.of(
        "APPROVED", "ORDERED").contains(r[1])).orElse(false);
    if (contractId != null) {
      contracts.checkConsumption(contractId, supplierId, (UUID) wo.get("equipment_id"), amount);
    } else {
      rules.enforce("MNT_SUBCONTRACT_THRESHOLD", company, above && !approved, wo.get("number"),
          amount.toPlainString());
    }
    jdbc.update("INSERT INTO maintenance.wo_external (id, workorder_id, supplier_id, description, amount, "
        + "requisition_id, contract_id, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, now())",
        UUID.randomUUID(), workorderId, supplierId, description, amount, requisitionId, contractId, me());
    return get(workorderId);
  }

  /** Contractor intervention report (PCI 4): entered for the contractor, validated by maintenance management. */
  public Map<String, Object> reportExternal(UUID externalId, String report) {
    access.require("maintenance:contractorreport:create");
    if (report == null || report.trim().length() < 15) {
      throw new BusinessException("MNT_REPORT_REQUIRED");
    }
    jdbc.update("UPDATE maintenance.wo_external SET report = ?, reported_by = ?, reported_at = now() WHERE id = ? AND "
        + "validated_by IS NULL", report, me(), externalId);
    return get((UUID) equipment.row("wo_external", externalId).get("workorder_id"));
  }

  public Map<String, Object> validateExternal(UUID externalId) {
    access.require("maintenance:contractorreport:validate");
    Map<String, Object> x = equipment.row("wo_external", externalId);
    if (x.get("report") == null) {
      throw new BusinessException("MNT_REPORT_REQUIRED");
    }
    sod.assertDistinct("MNT_CONTRACTOR_REPORT", (String) x.get("reported_by"), me());
    jdbc.update("UPDATE maintenance.wo_external SET validated_by = ?, validated_at = now() WHERE id = ?", me(),
        externalId);
    return get((UUID) x.get("workorder_id"));
  }

  /**
   * Submission (PCI 4/6): actual hours, a technical report and every planned part issued (or declared unused); the
   * valuation is computed and frozen (hours × rate + parts + validated external services); lockout lifted by the
   * executor.
   */
  public Map<String, Object> submit(UUID workorderId, String report, List<UUID> unusedParts) {
    access.require("maintenance:workorder:update");
    Map<String, Object> wo = lock(workorderId);
    requireStatus(wo, "IN_PROGRESS");
    UUID company = (UUID) wo.get("company_id");
    for (UUID p : unusedParts == null ? List.<UUID>of() : unusedParts) {
      jdbc.update("UPDATE maintenance.wo_part SET qty_returned_plan = TRUE WHERE id = ? AND workorder_id = ?", p,
          workorderId);
    }
    BigDecimal hours = jdbc.queryForObject("SELECT coalesce(sum(hours), 0) FROM maintenance.wo_labour WHERE "
        + "workorder_id = ?", BigDecimal.class, workorderId);
    Long pending = jdbc.queryForObject("SELECT count(*) FROM maintenance.wo_part WHERE workorder_id = ? AND qty_issued "
        + "= 0 AND NOT qty_returned_plan", Long.class, workorderId);
    boolean incomplete = hours.signum() == 0 || report == null || report.trim().length() < 20 || pending > 0;
    rules.enforce("MNT_REPORT_INCOMPLETE", company, incomplete, wo.get("number"), hours.toPlainString(), pending);
    BigDecimal rate = new BigDecimal(parameters.string("maintenance.labour-rate", company, "1200"));
    BigDecimal labour = hours.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    BigDecimal parts = jdbc.queryForObject("SELECT coalesce(sum(value), 0) FROM maintenance.wo_part WHERE workorder_id "
        + "= ?", BigDecimal.class, workorderId);
    BigDecimal external = jdbc.queryForObject("SELECT coalesce(sum(amount), 0) FROM maintenance.wo_external WHERE "
        + "workorder_id = ?", BigDecimal.class, workorderId);
    stock.cancelReservations(SOURCE, workorderId.toString());
    update("status = 'SUBMITTED', report = ?, finished_at = now(), labour_hours = ?, labour_cost = ?, parts_cost = ?, "
        + "external_cost = ?, total_cost = ?, submitted_by = ?, submitted_at = now(), lockout_lifted_by = CASE WHEN "
        + "lockout THEN ? ELSE NULL END, version = version + 1 WHERE id = ?", report, hours, labour, parts, external,
        labour.add(parts).add(external), me(), me(), workorderId);
    audit.record("maintenance", "WorkOrder", (String) wo.get("number"), "SUBMIT", Map.of("status", "IN_PROGRESS"),
        Map.of("status", "SUBMITTED", "hours", hours.toPlainString(), "total", labour.add(parts).add(external)
            .toPlainString()), report, company);
    notifications.notifyRole("PRODUCTION_LEAD", "MAINTENANCE", "Recette à réaliser : OT " + wo.get("number"),
        (String) wo.get("title"), "/maintenance/workorders/" + workorderId);
    return get(workorderId);
  }

  private Set<String> executors(UUID workorderId) {
    Set<String> out = new LinkedHashSet<>(jdbc.queryForList("SELECT DISTINCT technician FROM maintenance.wo_labour "
        + "WHERE workorder_id = ?", String.class, workorderId));
    out.addAll(jdbc.queryForList("SELECT DISTINCT technician FROM maintenance.wo_assignment WHERE workorder_id = ?",
        String.class, workorderId));
    return out;
  }

  /**
   * Acceptance (PCI 5): no-load then load test by production, never by an executor; joint lockout lifting; the
   * equipment is back in service and the downtime ends.
   */
  public Map<String, Object> accept(UUID workorderId, boolean noLoadOk, boolean loadOk, String comment) {
    access.require("maintenance:acceptance:validate");
    Map<String, Object> wo = lock(workorderId);
    requireStatus(wo, "SUBMITTED");
    for (String executor : executors(workorderId)) {
      sod.assertDistinct("MNT_ACCEPTANCE", executor, me());
    }
    if (!noLoadOk || !loadOk) {
      update("status = 'IN_PROGRESS', acceptance_comment = ?, version = version + 1 WHERE id = ?", comment,
          workorderId);
      audit.record("maintenance", "WorkOrder", (String) wo.get("number"), "ACCEPTANCE_REFUSED", null, Map.of(),
          comment, (UUID) wo.get("company_id"));
      return get(workorderId);
    }
    update("status = 'ACCEPTED', accepted_by = ?, accepted_at = now(), acceptance_comment = ?, downtime_end = CASE "
        + "WHEN "
        + "downtime_start IS NOT NULL THEN now() ELSE NULL END, version = version + 1 WHERE id = ?", me(), comment,
        workorderId);
    jdbc.update("UPDATE maintenance.equipment SET status = 'ACTIVE', down_since = NULL WHERE id = ? AND status = "
        + "'DOWN'", wo.get("equipment_id"));
    audit.record("maintenance", "WorkOrder", (String) wo.get("number"), "ACCEPT", Map.of("status", "SUBMITTED"),
        Map.of("status", "ACCEPTED", "lockoutLiftedBy", String.valueOf(wo.get("lockout_lifted_by")) + " + " + me()),
        comment, (UUID) wo.get("company_id"));
    return get(workorderId);
  }

  /**
   * Closing (PCI 6): every external service validated (valuation complete), by another user than the executors; the
   * frozen valuation is kept.
   */
  public Map<String, Object> close(UUID workorderId) {
    access.require("maintenance:closing:validate");
    Map<String, Object> wo = lock(workorderId);
    requireStatus(wo, "ACCEPTED");
    for (String executor : executors(workorderId)) {
      sod.assertDistinct("MNT_CLOSING", executor, me());
    }
    sod.assertDistinct("MNT_CLOSING", (String) wo.get("submitted_by"), me());
    Long unvalidated = jdbc.queryForObject("SELECT count(*) FROM maintenance.wo_external WHERE workorder_id = ? AND "
        + "validated_by IS NULL", Long.class, workorderId);
    rules.enforce("MNT_VALUATION_INCOMPLETE", (UUID) wo.get("company_id"), unvalidated > 0, wo.get("number"),
        unvalidated);
    update("status = 'CLOSED', closed_by = ?, closed_at = now(), version = version + 1 WHERE id = ?", me(),
        workorderId);
    audit.record("maintenance", "WorkOrder", (String) wo.get("number"), "CLOSE", Map.of("status", "ACCEPTED"),
        Map.of("status", "CLOSED", "total", String.valueOf(wo.get("total_cost"))), null, (UUID) wo.get("company_id"));
    return get(workorderId);
  }

  // ------------------------------------------------------------------ queries

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID workorderId) {
    access.require("maintenance:workorder:read");
    Map<String, Object> wo = new LinkedHashMap<>(equipment.row("workorder", workorderId));
    Map<String, Object> e = equipment.row("equipment", (UUID) wo.get("equipment_id"));
    wo.put("equipment_code", e.get("code"));
    wo.put("equipment_name", e.get("name"));
    wo.put("equipment_criticality", e.get("criticality"));
    wo.put("equipment_status", e.get("status"));
    wo.put("assignments", jdbc.queryForList("SELECT * FROM maintenance.wo_assignment WHERE workorder_id = ? ORDER BY "
        + "work_date, technician", workorderId));
    wo.put("labour", jdbc.queryForList("SELECT * FROM maintenance.wo_labour WHERE workorder_id = ? ORDER BY "
        + "recorded_at", workorderId));
    wo.put("parts", jdbc.queryForList("SELECT * FROM maintenance.wo_part WHERE workorder_id = ? ORDER BY item_id",
        workorderId));
    wo.put("externals", jdbc.queryForList("SELECT * FROM maintenance.wo_external WHERE workorder_id = ? ORDER BY "
        + "created_at", workorderId).stream().map(x -> {
          Map<String, Object> m = new LinkedHashMap<>(x);
          partners.find((UUID) x.get("supplier_id")).ifPresent(p -> m.put("supplier_name", p.legalName()));
          if (x.get("requisition_id") != null) {
            requisitions.numberAndStatus((UUID) x.get("requisition_id")).ifPresent(r -> {
              m.put("requisition_number", r[0]);
              m.put("requisition_status", r[1]);
            });
          }
          return m;
        }).toList());
    wo.put("history", equipment.history((UUID) wo.get("equipment_id")).stream().filter(h -> !workorderId.equals(
        h.get("id"))).toList());
    return wo;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, int page, int size) {
    access.require("maintenance:workorder:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    String st = status == null ? "" : status;
    long total = jdbc.queryForObject("SELECT count(*) FROM maintenance.workorder WHERE company_id = ? AND (? = '' OR "
        + "status = ?)", Long.class, companyId, st, st);
    return new PageResponse<>(jdbc.queryForList("SELECT w.*, e.code AS equipment_code, e.name AS equipment_name FROM "
        + "maintenance.workorder w JOIN maintenance.equipment e ON e.id = w.equipment_id WHERE w.company_id = ? AND (? "
        + "= '' OR w.status = ?) ORDER BY w.priority, w.planned_date DESC, w.number DESC LIMIT ? OFFSET ?", companyId,
        st, st, s, (long) p * s), p, s, total, (int) ((total + s - 1) / s));
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> requests(UUID companyId, String status, int page, int size) {
    access.require("maintenance:request:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    String st = status == null ? "" : status;
    long total = jdbc.queryForObject("SELECT count(*) FROM maintenance.request WHERE company_id = ? AND (? = '' OR "
        + "status = ?)", Long.class, companyId, st, st);
    return new PageResponse<>(jdbc.queryForList("SELECT r.*, e.code AS equipment_code, e.name AS equipment_name FROM "
        + "maintenance.request r JOIN maintenance.equipment e ON e.id = r.equipment_id WHERE r.company_id = ? AND (? = "
        + "'' OR r.status = ?) ORDER BY r.requested_at DESC LIMIT ? OFFSET "
        + "?", companyId, st, st, s, (long) p * s), p, s,
        total, (int) ((total + s - 1) / s));
  }
}
