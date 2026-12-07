package dz.dnd.erp.maintenance.internal;

import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Contractor contracts (MAI-122): a framework contract with a validated supplier (kind from the parameter list
 * {@code maintenance.contract-kinds}), dates, optional ceiling, response time (SLA) and covered equipment; validated by
 * another user than its author; consumed by the external services of work orders within its ceiling (rule
 * {@code MNT_CONTRACT_CEILING}), only while in force and for covered equipment; expiry notified to maintenance
 * management at the notice period; termination with a reason.
 */
@Service
@Transactional
public class ContractService {

  public record ContractCommand(String code, UUID supplierId, String kind, String subject, LocalDate startDate,
      LocalDate endDate, BigDecimal ceilingAmount, Integer responseHours, Integer noticeDays,
      List<UUID> equipmentIds) {
  }

  private final JdbcTemplate jdbc;
  private final EquipmentService equipment;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final PartnerDirectory partners;

  ContractService(JdbcTemplate jdbc, EquipmentService equipment, AccessControl access, SegregationOfDuties sod,
      ControlRules rules, Parameters parameters, AuditTrail audit, Notifications notifications,
      PartnerDirectory partners) {
    this.jdbc = jdbc;
    this.equipment = equipment;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.audit = audit;
    this.notifications = notifications;
    this.partners = partners;
  }

  private Map<String, Object> lock(UUID contractId) {
    return jdbc.queryForList("SELECT * FROM maintenance.contract WHERE id = ? FOR UPDATE", contractId).stream()
        .findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "contract",
            contractId));
  }

  /** New contract in DRAFT; the supplier must be usable, the kind one of the parameterised kinds. */
  public UUID create(UUID companyId, ContractCommand c) {
    access.require("maintenance:contract:create");
    if (c.code() == null || c.code().isBlank() || c.subject() == null || c.subject().trim().length() < 10
        || c.startDate() == null || c.endDate() == null || c.endDate().isBefore(c.startDate())) {
      throw new BusinessException("MNT_CONTRACT_INVALID");
    }
    List<String> kinds = Arrays.stream(parameters.string("maintenance.contract-kinds", companyId,
        "MAINTENANCE,REGULATORY_INSPECTION,ON_CALL,CALIBRATION,CLEANING").split(",")).map(String::trim).toList();
    if (!kinds.contains(c.kind())) {
      throw new BusinessException("MNT_CONTRACT_KIND_UNKNOWN", c.kind(), String.join(", ", kinds));
    }
    partners.requireUsable(c.supplierId(), "SUPPLIER");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO maintenance.contract (id, company_id, code, supplier_id, kind, subject, start_date, "
        + "end_date, ceiling_amount, response_hours, notice_days, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, "
        + "?, ?, ?, ?, ?, ?)", id, companyId, c.code().trim(), c.supplierId(), c.kind(), c.subject(), c.startDate(),
        c.endDate(), c.ceilingAmount(), c.responseHours(), c.noticeDays() == null ? 30 : c.noticeDays(),
        equipment.me(), Timestamp.from(Instant.now()));
    for (UUID e : c.equipmentIds() == null ? List.<UUID>of() : c.equipmentIds()) {
      Map<String, Object> eq = equipment.row("equipment", e);
      if (!companyId.equals(eq.get("company_id"))) {
        throw new BusinessException("MNT_CONTRACT_INVALID");
      }
      jdbc.update("INSERT INTO maintenance.contract_equipment (contract_id, equipment_id) VALUES (?, ?) ON CONFLICT "
          + "DO NOTHING", id, e);
    }
    audit.record("maintenance", "Contract", c.code(), "CREATE", null, Map.of("supplier", c.supplierId().toString(),
        "kind", c.kind(), "ceiling", String.valueOf(c.ceilingAmount()), "end", c.endDate().toString()), c.subject(),
        companyId);
    return id;
  }

  /** Validation by another user than the author: the contract becomes usable. */
  public Map<String, Object> validate(UUID contractId) {
    access.require("maintenance:contract:validate");
    Map<String, Object> c = lock(contractId);
    if (!"DRAFT".equals(c.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "MNT_STATUS_INVALID", c.get("code"), c.get("status"));
    }
    sod.assertDistinct("MNT_CONTRACT_APPROVAL", (String) c.get("created_by"), equipment.me());
    jdbc.update("UPDATE maintenance.contract SET status = 'ACTIVE', validated_by = ?, validated_at = now(), version = "
        + "version + 1 WHERE id = ?", equipment.me(), contractId);
    audit.record("maintenance", "Contract", (String) c.get("code"), "VALIDATE", Map.of("status", "DRAFT"),
        Map.of("status", "ACTIVE"), null, (UUID) c.get("company_id"));
    return get(contractId);
  }

  public Map<String, Object> terminate(UUID contractId, String reason) {
    access.require("maintenance:contract:update");
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("MNT_REASON_REQUIRED");
    }
    Map<String, Object> c = lock(contractId);
    if ("TERMINATED".equals(c.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "MNT_STATUS_INVALID", c.get("code"), c.get("status"));
    }
    jdbc.update("UPDATE maintenance.contract SET status = 'TERMINATED', terminated_by = ?, terminated_at = now(), "
        + "terminated_reason = ?, version = version + 1 WHERE id = ?", equipment.me(), reason, contractId);
    audit.record("maintenance", "Contract", (String) c.get("code"), "TERMINATE", Map.of("status", c.get("status")),
        Map.of("status", "TERMINATED"), reason, (UUID) c.get("company_id"));
    return get(contractId);
  }

  /**
   * Checks that an external service of a work order may be ordered under the contract: active, in force today, same
   * supplier, equipment covered (when the contract lists equipment), and within the ceiling (rule
   * {@code MNT_CONTRACT_CEILING}). Called inside the work order transaction.
   */
  void checkConsumption(UUID contractId, UUID supplierId, UUID equipmentId, BigDecimal amount) {
    Map<String, Object> c = lock(contractId);
    if (!"ACTIVE".equals(c.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "MNT_CONTRACT_NOT_ACTIVE", c.get("code"), c.get("status"));
    }
    LocalDate today = LocalDate.now();
    if (today.isBefore(((java.sql.Date) c.get("start_date")).toLocalDate())
        || today.isAfter(((java.sql.Date) c.get("end_date")).toLocalDate())) {
      throw new BusinessException("MNT_CONTRACT_NOT_IN_FORCE", c.get("code"), c.get("start_date"), c.get("end_date"));
    }
    if (!supplierId.equals(c.get("supplier_id"))) {
      throw new BusinessException("MNT_CONTRACT_SUPPLIER_MISMATCH", c.get("code"));
    }
    Long covered = jdbc.queryForObject("SELECT count(*) FROM maintenance.contract_equipment WHERE contract_id = ?",
        Long.class, contractId);
    if (covered > 0 && jdbc.queryForObject("SELECT count(*) FROM maintenance.contract_equipment WHERE contract_id = ? "
        + "AND equipment_id = ?", Long.class, contractId, equipmentId) == 0) {
      throw new BusinessException("MNT_CONTRACT_EQUIPMENT_NOT_COVERED", c.get("code"));
    }
    BigDecimal ceiling = (BigDecimal) c.get("ceiling_amount");
    if (ceiling != null) {
      BigDecimal consumed = consumed(contractId);
      rules.enforce("MNT_CONTRACT_CEILING", (UUID) c.get("company_id"), consumed.add(amount).compareTo(ceiling) > 0,
          c.get("code"), consumed.add(amount).toPlainString(), ceiling.toPlainString());
    }
  }

  private BigDecimal consumed(UUID contractId) {
    return jdbc.queryForObject("SELECT coalesce(sum(amount), 0) FROM maintenance.wo_external WHERE contract_id = ?",
        BigDecimal.class, contractId);
  }

  /** Daily: contracts reaching their notice period are notified once to maintenance management. */
  @Scheduled(cron = "${erp.maintenance.contract-check-cron:0 10 6 * * *}")
  public void notifyExpiring() {
    for (Map<String, Object> c : jdbc.queryForList("SELECT * FROM maintenance.contract WHERE status = 'ACTIVE' AND "
        + "expiry_notified_at IS NULL AND end_date - notice_days <= CURRENT_DATE")) {
      jdbc.update("UPDATE maintenance.contract SET expiry_notified_at = now() WHERE id = ?", c.get("id"));
      notifications.notifyRole("MAINTENANCE_MANAGER", "MAINTENANCE", "Contrat " + c.get("code") + " : échéance le "
          + c.get("end_date"), (String) c.get("subject"), "/maintenance/contracts/" + c.get("id"));
      audit.record("maintenance", "Contract", (String) c.get("code"), "EXPIRY_NOTICE", null, Map.of("end",
          String.valueOf(c.get("end_date"))), null, (UUID) c.get("company_id"));
    }
  }

  // ------------------------------------------------------------------ queries

  private Map<String, Object> describe(Map<String, Object> row) {
    Map<String, Object> m = new LinkedHashMap<>(row);
    partners.find((UUID) row.get("supplier_id")).ifPresent(p -> m.put("supplier_name", p.legalName()));
    LocalDate end = ((java.sql.Date) row.get("end_date")).toLocalDate();
    LocalDate start = ((java.sql.Date) row.get("start_date")).toLocalDate();
    LocalDate today = LocalDate.now();
    String state = (String) row.get("status");
    if ("ACTIVE".equals(state)) {
      state = today.isAfter(end) ? "EXPIRED" : today.isBefore(start) ? "NOT_STARTED"
          : !today.isBefore(end.minusDays(((Number) row.get("notice_days")).longValue())) ? "EXPIRING" : "IN_FORCE";
    }
    m.put("state", state);
    BigDecimal consumed = consumed((UUID) row.get("id"));
    m.put("consumed", consumed);
    BigDecimal ceiling = (BigDecimal) row.get("ceiling_amount");
    m.put("remaining", ceiling == null ? null : ceiling.subtract(consumed));
    return m;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID contractId) {
    access.require("maintenance:contract:read");
    Map<String, Object> c = describe(equipment.row("contract", contractId));
    c.put("equipment", jdbc.queryForList("SELECT e.id, e.code, e.name FROM maintenance.contract_equipment ce JOIN "
        + "maintenance.equipment e ON e.id = ce.equipment_id WHERE ce.contract_id = ? ORDER BY e.code", contractId));
    // services under the contract with the response time against the SLA (report time − order time)
    Integer sla = (Integer) c.get("response_hours");
    c.put("services", jdbc.queryForList("SELECT x.id, x.description, x.amount, x.created_at, x.reported_at, "
        + "x.validated_by, w.id AS workorder_id, w.number AS workorder_number, round(extract(epoch FROM (x.reported_at "
        + "- x.created_at)) / 3600, 2) AS response_hours FROM maintenance.wo_external x "
        + "JOIN maintenance.workorder w ON w.id = x.workorder_id WHERE x.contract_id = ? ORDER BY x.created_at",
        contractId).stream().map(r -> {
          Map<String, Object> m = new LinkedHashMap<>(r);
          m.put("late", sla != null && r.get("response_hours") != null
              && ((BigDecimal) r.get("response_hours")).compareTo(BigDecimal.valueOf(sla)) > 0);
          return m;
        }).toList());
    return c;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, UUID supplierId, int page, int size) {
    access.require("maintenance:contract:read");
    int s = Math.max(size, 1);
    int p = Math.max(page, 0);
    String where = " WHERE company_id = ? AND (CAST(? AS VARCHAR) IS NULL OR status = ?) AND (CAST(? AS UUID) IS NULL "
        + "OR supplier_id = ?)";
    Object[] args = {companyId, status, status, supplierId, supplierId};
    long total = jdbc.queryForObject("SELECT count(*) FROM maintenance.contract" + where, Long.class, args);
    List<Object> pageArgs = new java.util.ArrayList<>(Arrays.asList(args));
    pageArgs.add(s);
    pageArgs.add((long) p * s);
    return new PageResponse<>(jdbc.queryForList("SELECT * FROM maintenance.contract" + where + " ORDER BY end_date, "
        + "code LIMIT ? OFFSET ?", pageArgs.toArray()).stream().map(this::describe).toList(), p, s, total,
        (int) ((total + s - 1) / s));
  }
}
