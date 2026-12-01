package dz.dnd.erp.quality.internal;

import dz.dnd.erp.inventory.LotQuality;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.quality.NonConformities;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Non-conformities (Q2R PCI 3/4): a lot under NC is isolated at once; its fate is decided by another user than the
 * declarer; a scrap is validated by management control, then by the Direction above the threshold of rule
 * {@code QUA_NC_SCRAP_EXECUTIVE}, and executed (posted) by the last approval; other dispositions put the lot back in
 * quarantine for a normal double-validated release.
 */
@Service
@Transactional
public class NonConformityService implements NonConformities {

  private static final Set<String> DISPOSITIONS = Set.of("SCRAP", "REWORK", "DOWNGRADE", "RETURN", "USE_AS_IS");
  private static final Set<String> SEVERITIES = Set.of("MINOR", "MAJOR", "CRITICAL");

  private final JdbcTemplate jdbc;
  private final QualitySupport support;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final StockService stock;
  private final LotQuality lots;

  NonConformityService(JdbcTemplate jdbc, QualitySupport support, AccessControl access, SegregationOfDuties sod,
      ControlRules rules, Parameters parameters, NumberingService numbering, AuditTrail audit,
      Notifications notifications, StockService stock, LotQuality lots) {
    this.jdbc = jdbc;
    this.support = support;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.notifications = notifications;
    this.stock = stock;
    this.lots = lots;
  }

  /** Declared by quality (technician or manager). */
  public UUID declare(UUID companyId, String source, String sourceRef, UUID lotId, String title, String description,
      String severity) {
    access.require("quality:nonconformity:create");
    return raise(companyId, source == null ? "INTERNAL" : source, sourceRef, lotId, title, description, severity);
  }

  @Override
  public UUID raise(UUID companyId, String source, String sourceRef, UUID lotId, String title, String description,
      String severity) {
    QualitySupport.requireText(title, 5, "QUA_TITLE_REQUIRED");
    if (!SEVERITIES.contains(severity)) {
      throw new BusinessException("QUA_SEVERITY_INVALID", severity);
    }
    UUID item = null;
    String lotNumber = null;
    if (lotId != null) {
      StockService.LotView lot = stock.lot(lotId).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND,
          "NOT_FOUND", "Lot", lotId));
      if (!companyId.equals(lot.companyId())) {
        throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Lot", lotId);
      }
      item = lot.itemId();
      lotNumber = lot.lotNumber();
    }
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "QUALITY_NC", LocalDate.now());
    jdbc.update("INSERT INTO quality.nonconformity (id, company_id, number, source, source_ref, lot_id, item_id, "
        + "lot_number, title, description, severity, declared_by, declared_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, "
        + "?, ?, "
        + "?, ?)", id, companyId, number, source, sourceRef, lotId, item, lotNumber, title, description, severity,
        support.me(), Timestamp.from(Instant.now()));
    if (lotId != null) {
      // PCI 3: automatic blocking and isolation in the NC zone (double lock: status + location)
      StockService.LotView lot = stock.lot(lotId).orElseThrow();
      if (!"NC".equals(lot.status())) {
        lots.declareNonConforming(lotId, "NC " + number + " : " + title);
      }
    }
    audit.record("quality", "NonConformity", number, "DECLARE", null, Map.of("source", source, "severity", severity,
        "lot", String.valueOf(lotNumber)), description, companyId);
    notifications.notifyRole("QUALITY_MANAGER", "QUALITY", "Non-conformité " + number + " (" + severity + ")", title,
        "/quality/nonconformities/" + id);
    return id;
  }

  /**
   * Disposition (PCI 3): by another user than the declarer. A scrap waits for management control (and the Direction
   * above the threshold); other dispositions are applied at once.
   */
  public Map<String, Object> decide(UUID ncId, String disposition, String reason) {
    access.require("quality:nonconformity:update");
    QualitySupport.requireText(reason, 10, "REASON_REQUIRED");
    if (!DISPOSITIONS.contains(disposition)) {
      throw new BusinessException("QUA_DISPOSITION_INVALID", disposition);
    }
    Map<String, Object> nc = support.rowForUpdate("nonconformity", ncId);
    requireStatus(nc, "OPEN");
    sod.assertDistinct("Q2R_ISOLATION_DECISION", (String) nc.get("declared_by"), support.me());
    UUID lot = (UUID) nc.get("lot_id");
    BigDecimal value = lot == null ? BigDecimal.ZERO : lots.value(lot);
    String status = "SCRAP".equals(disposition) && lot != null ? "FINANCE_PENDING" : "DECIDED";
    jdbc.update("UPDATE quality.nonconformity SET disposition = ?, disposition_reason = ?, disposition_by = ?, "
        + "disposition_at = ?, value_estimate = ?, status = ?, version = version + 1 WHERE id = ?", disposition, reason,
        support.me(), Timestamp.from(Instant.now()), value, status, ncId);
    if (lot != null && Set.of("REWORK", "DOWNGRADE", "USE_AS_IS").contains(disposition)) {
      lots.toQuarantine(lot, "NC " + nc.get("number") + " — " + disposition + " : " + reason);
    }
    audit.record("quality", "NonConformity", (String) nc.get("number"), "DISPOSITION", Map.of("status", "OPEN"),
        Map.of("status", status, "disposition", disposition, "value", value.toPlainString()), reason,
        (UUID) nc.get("company_id"));
    if ("FINANCE_PENDING".equals(status)) {
      notifications.notifyRole("MANAGEMENT_CONTROLLER", "QUALITY", "Rebut à valider : NC " + nc.get("number"),
          value.toPlainString() + " DA", "/quality/nonconformities/" + ncId);
    }
    return get(ncId);
  }

  /**
   * Financial validation of a scrap (PCI 4) by management control; above the threshold it goes to the Direction,
   * otherwise the destruction is executed and posted.
   */
  public Map<String, Object> validateFinance(UUID ncId, String costCenter, String comment) {
    access.require("inventory:valuation:validate");
    Map<String, Object> nc = support.rowForUpdate("nonconformity", ncId);
    requireStatus(nc, "FINANCE_PENDING");
    sod.assertDistinct("Q2R_ISOLATION_DECISION", (String) nc.get("declared_by"), support.me());
    UUID company = (UUID) nc.get("company_id");
    BigDecimal value = (BigDecimal) nc.get("value_estimate");
    boolean executive = rules.rule("QUA_NC_SCRAP_EXECUTIVE", company)
        .filter(r -> r.mode() == ControlRules.Mode.BLOCK && r.threshold() != null)
        .map(r -> value.compareTo(r.threshold()) > 0).orElse(false);
    String cc = costCenter == null || costCenter.isBlank() ? parameters.string("quality.nc-cost-center", company, "")
        : costCenter;
    jdbc.update("UPDATE quality.nonconformity SET finance_by = ?, finance_at = ?, cost_center = ?, status = ?, version "
        + "= version + 1 WHERE id = ?", support.me(), Timestamp.from(Instant.now()), cc, executive
        ? "EXECUTIVE_PENDING" : "DECIDED", ncId);
    audit.record("quality", "NonConformity", (String) nc.get("number"), "FINANCE_VALIDATION", null, Map.of("value",
        value.toPlainString(), "executive", executive), comment, company);
    if (executive) {
      notifications.notifyRole("EXECUTIVE", "QUALITY", "Destruction à autoriser : NC " + nc.get("number"),
          value.toPlainString() + " DA", "/quality/nonconformities/" + ncId);
    } else {
      executeScrap(support.row("nonconformity", ncId), comment);
    }
    return get(ncId);
  }

  /** Direction approval of a destruction above the threshold (PCI 4), then execution. */
  public Map<String, Object> validateExecutive(UUID ncId, String comment) {
    access.require("inventory:scrap:admin");
    Map<String, Object> nc = support.rowForUpdate("nonconformity", ncId);
    requireStatus(nc, "EXECUTIVE_PENDING");
    jdbc.update("UPDATE quality.nonconformity SET executive_by = ?, executive_at = ?, status = 'DECIDED', version = "
        + "version + 1 WHERE id = ?", support.me(), Timestamp.from(Instant.now()), ncId);
    audit.record("quality", "NonConformity", (String) nc.get("number"), "EXECUTIVE_VALIDATION", null, Map.of(),
        comment, (UUID) nc.get("company_id"));
    executeScrap(support.row("nonconformity", ncId), comment);
    return get(ncId);
  }

  private void executeScrap(Map<String, Object> nc, String comment) {
    UUID company = (UUID) nc.get("company_id");
    BigDecimal value = lots.scrapAll((UUID) nc.get("lot_id"), (String) nc.get("cost_center"), "Destruction NC "
        + nc.get("number") + " : " + nc.get("disposition_reason"));
    jdbc.update("UPDATE quality.nonconformity SET scrap_value = ? WHERE id = ?", value, nc.get("id"));
    audit.record("quality", "NonConformity", (String) nc.get("number"), "SCRAPPED", null, Map.of("value",
        value.toPlainString()), comment, company);
  }

  /** Closing: the disposition is applied; a major or critical NC needs a corrective action (CAPA). */
  public Map<String, Object> close(UUID ncId) {
    access.require("quality:nonconformity:update");
    Map<String, Object> nc = support.rowForUpdate("nonconformity", ncId);
    requireStatus(nc, "DECIDED");
    Long capas = jdbc.queryForObject("SELECT count(*) FROM quality.capa WHERE nonconformity_id = ?", Long.class, ncId);
    rules.enforce("QUA_NC_CAPA_REQUIRED", (UUID) nc.get("company_id"), !"MINOR".equals(nc.get("severity"))
        && capas == 0, nc.get("number"));
    jdbc.update("UPDATE quality.nonconformity SET status = 'CLOSED', closed_by = ?, closed_at = ?, version = version "
        + "+ 1 WHERE id = ?", support.me(), Timestamp.from(Instant.now()), ncId);
    audit.record("quality", "NonConformity", (String) nc.get("number"), "CLOSE", Map.of("status", "DECIDED"),
        Map.of("status", "CLOSED"), null, (UUID) nc.get("company_id"));
    return get(ncId);
  }

  private static void requireStatus(Map<String, Object> nc, String status) {
    if (!status.equals(nc.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", nc.get("number"), nc.get("status"));
    }
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID ncId) {
    access.require("quality:nonconformity:read");
    Map<String, Object> nc = support.describe(support.row("nonconformity", ncId));
    nc.put("capas", jdbc.queryForList("SELECT id, number, title, status FROM quality.capa WHERE nonconformity_id = ? "
        + "ORDER BY created_at", ncId));
    if (nc.get("lot_id") != null) {
      stock.lot((UUID) nc.get("lot_id")).ifPresent(l -> nc.put("lot_status", l.status()));
    }
    return nc;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, int page, int size) {
    access.require("quality:nonconformity:read");
    String st = status == null ? "" : status;
    return support.page("SELECT * FROM quality.nonconformity WHERE company_id = ? AND (? = '' OR status = ?) ORDER "
        + "BY declared_at DESC, number DESC", "SELECT count(*) FROM quality.nonconformity WHERE company_id = ? AND "
        + "(? = "
        + "'' OR status = ?)", List.of(companyId, st, st), page, size);
  }
}
