package dz.dnd.erp.quality.internal;

import dz.dnd.erp.inventory.InventoryEvents;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Control plans and inspections (Q2R PCI 0 to 2): plans validated by another user; an inspection lot is opened when a
 * lot is created for an item under an active plan; sampling and results by quality only, with calibrated
 * instruments and traced reagents; conformity computed against the plan tolerances; usage decision, derogation by
 * another user than the analyst; the release of a lot is gated by {@link QualityReleaseGuard}.
 */
@Service
@Transactional
public class InspectionService {

  public record Characteristic(String name, String kind, String unit, BigDecimal min, BigDecimal max, String method,
      boolean instrumentRequired, boolean reagentRequired, Boolean critical) {
  }

  public record Result(UUID characteristicId, BigDecimal value, Boolean attributeOk, UUID instrumentId,
      String reagentLot) {
  }

  private final JdbcTemplate jdbc;
  private final QualitySupport support;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final StockService stock;
  private final NonConformityService nonconformities;

  InspectionService(JdbcTemplate jdbc, QualitySupport support, AccessControl access, SegregationOfDuties sod,
      ControlRules rules, NumberingService numbering, AuditTrail audit, Notifications notifications,
      StockService stock, NonConformityService nonconformities) {
    this.jdbc = jdbc;
    this.support = support;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.numbering = numbering;
    this.audit = audit;
    this.notifications = notifications;
    this.stock = stock;
    this.nonconformities = nonconformities;
  }

  // ------------------------------------------------------------------ instruments

  public UUID addInstrument(UUID companyId, String code, String name, LocalDate calibratedOn, Integer days) {
    access.require("quality:instrument:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO quality.instrument (id, company_id, code, name, calibrated_on, calibration_days, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, code, name, calibratedOn,
        days == null ? 365 : days, support.me(), Timestamp.from(Instant.now()));
    audit.record("quality", "Instrument", code, "CREATE", null, Map.of("name", name), null, companyId);
    return id;
  }

  /** Calibration certificate recorded (PCI 0): restarts the calibration period. */
  public void calibrate(UUID instrumentId, LocalDate on) {
    access.require("quality:instrument:update");
    Map<String, Object> i = support.row("instrument", instrumentId);
    jdbc.update("UPDATE quality.instrument SET calibrated_on = ? WHERE id = ?", on, instrumentId);
    audit.record("quality", "Instrument", (String) i.get("code"), "CALIBRATE", Map.of("calibratedOn",
        String.valueOf(i.get("calibrated_on"))), Map.of("calibratedOn", String.valueOf(on)), null,
        (UUID) i.get("company_id"));
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> instruments(UUID companyId) {
    access.require("quality:instrument:read");
    return jdbc.queryForList("SELECT i.*, (i.calibrated_on + i.calibration_days) AS calibration_due FROM "
        + "quality.instrument i WHERE company_id = ? ORDER BY code", companyId);
  }

  // ------------------------------------------------------------------ control plans

  /** New plan (or new version of an existing code), in DRAFT until validated by another user. */
  public UUID createPlan(UUID companyId, String code, String name, UUID itemId, String trigger, int sampleSize,
      List<Characteristic> characteristics) {
    access.require("quality:plan:create");
    if (characteristics == null || characteristics.isEmpty()) {
      throw new BusinessException("QUA_PLAN_EMPTY");
    }
    for (Characteristic c : characteristics) {
      if ("MEASURE".equals(c.kind()) && c.min() == null && c.max() == null) {
        throw new BusinessException("QUA_TOLERANCE_REQUIRED", c.name());
      }
    }
    Integer version = jdbc.queryForObject("SELECT coalesce(max(version), 0) + 1 FROM quality.control_plan WHERE "
        + "company_id = ? AND code = ?", Integer.class, companyId, code);
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO quality.control_plan (id, company_id, code, version, name, item_id, trigger_kind, "
        + "sample_size, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, code, version,
        name, itemId, trigger == null ? "ANY" : trigger, Math.max(sampleSize, 1), support.me(),
        Timestamp.from(Instant.now()));
    int seq = 10;
    for (Characteristic c : characteristics) {
      jdbc.update("INSERT INTO quality.plan_characteristic (id, plan_id, seq, name, kind, unit, min_value, max_value, "
          + "method, instrument_required, reagent_required, critical) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
          UUID.randomUUID(), id, seq, c.name(), c.kind() == null ? "MEASURE" : c.kind(), c.unit(), c.min(), c.max(),
          c.method(), c.instrumentRequired(), c.reagentRequired(), c.critical() == null || c.critical());
      seq += 10;
    }
    audit.record("quality", "ControlPlan", code + " v" + version, "CREATE", null, Map.of("characteristics",
        characteristics.size()), null, companyId);
    return id;
  }

  /** Validation by another user than the author; the previous active version is retired. */
  public Map<String, Object> validatePlan(UUID planId) {
    access.require("quality:plan:validate");
    Map<String, Object> p = support.rowForUpdate("control_plan", planId);
    if (!"DRAFT".equals(p.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", p.get("code"), p.get("status"));
    }
    sod.assertDistinct("QUA_PLAN_APPROVAL", (String) p.get("created_by"), support.me());
    jdbc.update("UPDATE quality.control_plan SET status = 'RETIRED' WHERE company_id = ? AND code = ? AND status = "
        + "'ACTIVE'", p.get("company_id"), p.get("code"));
    jdbc.update("UPDATE quality.control_plan SET status = 'ACTIVE', validated_by = ?, validated_at = ? WHERE id = ?",
        support.me(), Timestamp.from(Instant.now()), planId);
    audit.record("quality", "ControlPlan", p.get("code") + " v" + p.get("version"), "VALIDATE", Map.of("status",
        "DRAFT"), Map.of("status", "ACTIVE"), null, (UUID) p.get("company_id"));
    return plan(planId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> plan(UUID planId) {
    access.require("quality:plan:read");
    Map<String, Object> p = support.describe(support.row("control_plan", planId));
    p.put("characteristics", jdbc.queryForList("SELECT * FROM quality.plan_characteristic WHERE plan_id = ? ORDER BY "
        + "seq", planId));
    return p;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> plans(UUID companyId) {
    access.require("quality:plan:read");
    return jdbc.queryForList("SELECT * FROM quality.control_plan WHERE company_id = ? ORDER BY code, version DESC",
        companyId).stream().map(support::describe).toList();
  }

  // ------------------------------------------------------------------ inspections

  /** A new lot under an active plan (receipt, production, any) opens an inspection lot (system, no permission). */
  @EventListener
  void on(InventoryEvents.LotCreated e) {
    String trigger = switch (e.originType() == null ? "" : e.originType()) {
      case "PURCHASE" -> "RECEIPT";
      case "PRODUCTION", "SLAUGHTER" -> "PRODUCTION";
      default -> "STORAGE";
    };
    for (Map<String, Object> p : jdbc.queryForList("SELECT * FROM quality.control_plan WHERE company_id = ? AND "
        + "item_id = ? AND status = 'ACTIVE' AND trigger_kind IN (?, 'ANY')", e.companyId(), e.itemId(), trigger)) {
      open(e.companyId(), (UUID) p.get("id"), e.lotId(), e.itemId(), e.lotNumber(), trigger, e.originRef(),
          ((Number) p.get("sample_size")).intValue());
      notifications.notifyRole("QUALITY_TECHNICIAN", "QUALITY", "Contrôle à réaliser : lot " + e.lotNumber(),
          (String) p.get("name"), "/quality/inspections");
    }
  }

  /** Manual inspection lot (periodic or storage control) by quality. */
  public UUID createInspection(UUID lotId, UUID planId) {
    access.require("quality:inspection:create");
    StockService.LotView lot = stock.lot(lotId).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND,
        "NOT_FOUND", "Lot", lotId));
    Map<String, Object> p = support.row("control_plan", planId);
    if (!"ACTIVE".equals(p.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", p.get("code"), p.get("status"));
    }
    return open(lot.companyId(), planId, lotId, lot.itemId(), lot.lotNumber(), "MANUAL", null,
        ((Number) p.get("sample_size")).intValue());
  }

  private UUID open(UUID company, UUID plan, UUID lot, UUID item, String lotNumber, String origin, String ref,
      int sample) {
    UUID id = UUID.randomUUID();
    String number = numbering.next(company, "QUALITY_INSPECTION", LocalDate.now());
    jdbc.update("INSERT INTO quality.inspection (id, company_id, number, plan_id, lot_id, item_id, lot_number, origin, "
        + "origin_ref, sample_size, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
        + "?)", id, company, number, plan, lot,
        item, lotNumber, origin, ref, sample, Timestamp.from(Instant.now()));
    audit.record("quality", "Inspection", number, "OPEN", null, Map.of("lot", lotNumber, "origin", origin), null,
        company);
    return id;
  }

  /** Sampling (PCI 0): by quality only (never production or handling staff). */
  public Map<String, Object> sample(UUID inspectionId) {
    access.require("quality:sample:create");
    Map<String, Object> i = support.rowForUpdate("inspection", inspectionId);
    if (!"OPEN".equals(i.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", i.get("number"), i.get("status"));
    }
    jdbc.update("UPDATE quality.inspection SET status = 'SAMPLED', sampled_by = ?, sampled_at = ?, version = version "
        + "+ 1 WHERE id = ?", support.me(), Timestamp.from(Instant.now()), inspectionId);
    audit.record("quality", "Inspection", (String) i.get("number"), "SAMPLE", null, Map.of("sampleSize",
        i.get("sample_size")), null, (UUID) i.get("company_id"));
    return inspection(inspectionId);
  }

  /**
   * Results (PCI 0/1): instrument calibrated and reagent lot when required; conformity computed by the system against
   * the validated plan tolerances. Once every characteristic is measured the inspection is MEASURED.
   */
  public Map<String, Object> record(UUID inspectionId, List<Result> results) {
    access.require("quality:result:create");
    Map<String, Object> i = support.rowForUpdate("inspection", inspectionId);
    if (!"SAMPLED".equals(i.get("status")) && !"MEASURED".equals(i.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", i.get("number"), i.get("status"));
    }
    UUID company = (UUID) i.get("company_id");
    for (Result r : results) {
      Map<String, Object> c = jdbc.queryForList("SELECT * FROM quality.plan_characteristic WHERE id = ? AND plan_id = "
          + "?", r.characteristicId(), i.get("plan_id")).stream().findFirst()
          .orElseThrow(() -> new BusinessException("QUA_CHARACTERISTIC_UNKNOWN"));
      if (Boolean.TRUE.equals(c.get("instrument_required"))) {
        if (r.instrumentId() == null) {
          throw new BusinessException("QUA_INSTRUMENT_REQUIRED", c.get("name"));
        }
        Map<String, Object> ins = support.row("instrument", r.instrumentId());
        LocalDate on = ins.get("calibrated_on") == null ? null : ((java.sql.Date) ins.get("calibrated_on"))
            .toLocalDate();
        boolean overdue = on == null || on.plusDays(((Number) ins.get("calibration_days")).longValue())
            .isBefore(LocalDate.now());
        rules.enforce("QUA_INSTRUMENT_CALIBRATION_OVERDUE", company, overdue, ins.get("code"), String.valueOf(on));
      }
      if (Boolean.TRUE.equals(c.get("reagent_required")) && (r.reagentLot() == null || r.reagentLot().isBlank())) {
        throw new BusinessException("QUA_REAGENT_REQUIRED", c.get("name"));
      }
      boolean conform;
      if ("ATTRIBUTE".equals(c.get("kind"))) {
        if (r.attributeOk() == null) {
          throw new BusinessException("QUA_RESULT_REQUIRED", c.get("name"));
        }
        conform = r.attributeOk();
      } else {
        if (r.value() == null) {
          throw new BusinessException("QUA_RESULT_REQUIRED", c.get("name"));
        }
        BigDecimal min = (BigDecimal) c.get("min_value");
        BigDecimal max = (BigDecimal) c.get("max_value");
        conform = (min == null || r.value().compareTo(min) >= 0) && (max == null || r.value().compareTo(max) <= 0);
      }
      jdbc.update("INSERT INTO quality.inspection_result (id, inspection_id, characteristic_id, measured_value, "
          + "attribute_ok, conform, instrument_id, reagent_lot, recorded_by, recorded_at) VALUES (?, ?, ?, ?, ?, ?, ?, "
          + "?, ?, ?) ON CONFLICT (inspection_id, characteristic_id) DO UPDATE SET measured_value = "
          + "EXCLUDED.measured_value, attribute_ok = EXCLUDED.attribute_ok, conform = EXCLUDED.conform, "
          + "instrument_id = EXCLUDED.instrument_id, reagent_lot = EXCLUDED.reagent_lot, recorded_by = "
          + "EXCLUDED.recorded_by, recorded_at = EXCLUDED.recorded_at", UUID.randomUUID(), inspectionId,
          r.characteristicId(), r.value(), r.attributeOk(), conform, r.instrumentId(), r.reagentLot(), support.me(),
          Timestamp.from(Instant.now()));
    }
    Long missing = jdbc.queryForObject("SELECT count(*) FROM quality.plan_characteristic c WHERE c.plan_id = ? AND NOT "
        + "EXISTS (SELECT 1 FROM quality.inspection_result r WHERE r.inspection_id = ? AND r.characteristic_id = c.id)",
        Long.class, i.get("plan_id"), inspectionId);
    if (missing == 0) {
      Boolean conform = jdbc.queryForObject("SELECT bool_and(r.conform OR NOT c.critical) FROM "
          + "quality.inspection_result r JOIN quality.plan_characteristic c ON c.id = r.characteristic_id WHERE "
          + "r.inspection_id = ?", Boolean.class, inspectionId);
      jdbc.update("UPDATE quality.inspection SET status = 'MEASURED', conform = ?, measured_by = ?, version = version "
          + "+ 1 WHERE id = ?", conform, support.me(), inspectionId);
    }
    audit.record("quality", "Inspection", (String) i.get("number"), "RESULTS", null, Map.of("results",
        results.size()), null, company);
    return inspection(inspectionId);
  }

  /**
   * Usage decision: a conforming inspection is accepted; a non-conforming one can only be rejected here (which opens
   * a non-conformity and isolates the lot) or accepted by derogation.
   */
  public Map<String, Object> decide(UUID inspectionId, boolean accept, String comment) {
    access.require("quality:inspection:validate");
    Map<String, Object> i = support.rowForUpdate("inspection", inspectionId);
    if (!"MEASURED".equals(i.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", i.get("number"), i.get("status"));
    }
    boolean conform = Boolean.TRUE.equals(i.get("conform"));
    if (accept && !conform) {
      throw new BusinessException("QUA_RESULTS_OUT_OF_TOLERANCE", i.get("number"));
    }
    String status = accept ? "ACCEPTED" : "REJECTED";
    jdbc.update("UPDATE quality.inspection SET status = ?, decided_by = ?, decided_at = ?, decision_comment = ?, "
        + "version = version + 1 WHERE id = ?", status, support.me(), Timestamp.from(Instant.now()), comment,
        inspectionId);
    audit.record("quality", "Inspection", (String) i.get("number"), "DECIDE", Map.of("status", "MEASURED"),
        Map.of("status", status), comment, (UUID) i.get("company_id"));
    if (!accept) {
      nonconformities.raise((UUID) i.get("company_id"), "INSPECTION", (String) i.get("number"),
          (UUID) i.get("lot_id"), "Contrôle non conforme — lot " + i.get("lot_number"), describeDeviations(
              inspectionId) + (comment == null ? "" : " — " + comment), "MAJOR");
    }
    return inspection(inspectionId);
  }

  /** Derogation (PCI 1): motivated, by another user than the analyst who recorded the results. */
  public Map<String, Object> derogate(UUID inspectionId, String reason) {
    access.require("quality:derogation:validate");
    QualitySupport.requireText(reason, 20, "QUA_DEROGATION_REASON_REQUIRED");
    Map<String, Object> i = support.rowForUpdate("inspection", inspectionId);
    if (!"MEASURED".equals(i.get("status")) || Boolean.TRUE.equals(i.get("conform"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "QUA_STATUS_INVALID", i.get("number"), i.get("status"));
    }
    for (String analyst : jdbc.queryForList("SELECT DISTINCT recorded_by FROM quality.inspection_result WHERE "
        + "inspection_id = ?", String.class, inspectionId)) {
      sod.assertDistinct("Q2R_DEROGATION", analyst, support.me());
    }
    jdbc.update("UPDATE quality.inspection SET status = 'DEROGATION', decided_by = ?, decided_at = ?, "
        + "decision_comment = ?, version = version + 1 WHERE id = ?", support.me(), Timestamp.from(Instant.now()),
        reason, inspectionId);
    audit.record("quality", "Inspection", (String) i.get("number"), "DEROGATION", Map.of("status", "MEASURED"),
        Map.of("status", "DEROGATION", "deviations", describeDeviations(inspectionId)), reason,
        (UUID) i.get("company_id"));
    return inspection(inspectionId);
  }

  private String describeDeviations(UUID inspectionId) {
    List<String> out = new ArrayList<>();
    for (Map<String, Object> r : jdbc.queryForList("SELECT c.name, c.min_value, c.max_value, r.measured_value, "
        + "r.attribute_ok FROM quality.inspection_result r JOIN quality.plan_characteristic c ON c.id = "
        + "r.characteristic_id WHERE r.inspection_id = ? AND NOT r.conform ORDER BY c.seq", inspectionId)) {
      out.add(r.get("name") + " = " + (r.get("measured_value") == null ? "NOK" : r.get("measured_value")
          + " [" + (r.get("min_value") == null ? "" : r.get("min_value")) + " ; "
          + (r.get("max_value") == null ? "" : r.get("max_value")) + "]"));
    }
    return String.join(", ", out);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> inspection(UUID inspectionId) {
    access.require("quality:inspection:read");
    Map<String, Object> i = support.describe(support.row("inspection", inspectionId));
    Map<String, Object> p = support.row("control_plan", (UUID) i.get("plan_id"));
    i.put("plan_code", p.get("code") + " v" + p.get("version"));
    i.put("plan_name", p.get("name"));
    i.put("characteristics", jdbc.queryForList("SELECT c.*, r.measured_value, r.attribute_ok, r.conform, "
        + "r.instrument_id, r.reagent_lot, r.recorded_by FROM quality.plan_characteristic c LEFT JOIN "
        + "quality.inspection_result r ON r.characteristic_id = c.id AND r.inspection_id = ? WHERE c.plan_id = ? "
        + "ORDER BY c.seq", inspectionId, i.get("plan_id")));
    stock.lot((UUID) i.get("lot_id")).ifPresent(l -> i.put("lot_status", l.status()));
    return i;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> inspections(UUID companyId, String status, int page, int size) {
    access.require("quality:inspection:read");
    String st = status == null ? "" : status;
    return support.page("SELECT * FROM quality.inspection WHERE company_id = ? AND (? = '' OR status = ?) ORDER BY "
        + "created_at DESC, number DESC", "SELECT count(*) FROM quality.inspection WHERE company_id = ? AND (? = '' OR "
        + "status = ?)", List.of(companyId, st, st), page, size);
  }
}
