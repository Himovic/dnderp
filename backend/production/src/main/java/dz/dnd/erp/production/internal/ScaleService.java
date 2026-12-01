package dz.dnd.erp.production.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Connected scales (PCI 3 systematic weighing): a scale gateway records stable readings; a reading is used once by a
 * consumption or a declaration, which then takes its net weight. A scale whose calibration is overdue is refused
 * (also the Q2R PCI 0 instrument calibration control).
 */
@Service
@Transactional
public class ScaleService {

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final ControlRules rules;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  ScaleService(JdbcTemplate jdbc, AccessControl access, ControlRules rules, AuditTrail audit,
      CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.access = access;
    this.rules = rules;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  public UUID addScale(UUID companyId, String code, String name, UUID workcenterId, BigDecimal capacityKg,
      LocalDate calibratedOn, Integer calibrationDays) {
    access.require("production:scale:admin");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO production.scale (id, company_id, code, name, workcenter_id, capacity_kg, calibrated_on, "
        + "calibration_days, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, code, name,
        workcenterId, capacityKg, calibratedOn, calibrationDays == null ? 365 : calibrationDays, me(),
        Timestamp.from(Instant.now()));
    audit.record("production", "Scale", code, "CREATE", null, Map.of("capacityKg", capacityKg.toPlainString()), null,
        companyId);
    return id;
  }

  /** Calibration certificate recorded: restarts the calibration period. */
  public void calibrate(UUID scaleId, LocalDate on) {
    access.require("production:scale:validate");
    Map<String, Object> s = scale(scaleId);
    jdbc.update("UPDATE production.scale SET calibrated_on = ? WHERE id = ?", on, scaleId);
    audit.record("production", "Scale", (String) s.get("code"), "CALIBRATE", Map.of("calibratedOn",
        String.valueOf(s.get("calibrated_on"))), Map.of("calibratedOn", on.toString()), null,
        (UUID) s.get("company_id"));
  }

  /** Reading pushed by the scale gateway: stable, within capacity, scale calibrated. */
  public UUID record(UUID scaleId, BigDecimal grossKg, BigDecimal tareKg, boolean stable) {
    access.require("production:scale:create");
    Map<String, Object> s = scale(scaleId);
    checkCalibration(s);
    BigDecimal tare = tareKg == null ? BigDecimal.ZERO : tareKg;
    if (!stable || grossKg == null || grossKg.compareTo((BigDecimal) s.get("capacity_kg")) > 0
        || grossKg.subtract(tare).signum() <= 0) {
      throw new BusinessException("PRD_SCALE_READING_INVALID", s.get("code"));
    }
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO production.scale_reading (id, scale_id, gross_kg, tare_kg, net_kg, stable, read_at, "
        + "recorded_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, scaleId, grossKg, tare, grossKg.subtract(tare), stable,
        Timestamp.from(Instant.now()), me());
    return id;
  }

  private void checkCalibration(Map<String, Object> s) {
    LocalDate on = s.get("calibrated_on") == null ? null : ((java.sql.Date) s.get("calibrated_on")).toLocalDate();
    boolean overdue = on == null || on.plusDays(((Number) s.get("calibration_days")).longValue())
        .isBefore(LocalDate.now());
    rules.enforce("PRD_SCALE_CALIBRATION_OVERDUE", (UUID) s.get("company_id"), overdue, s.get("code"),
        String.valueOf(on));
  }

  /**
   * Uses a reading once for a document (consumption or declaration) of the company; returns its net weight. Without a
   * reading, rule {@code PRD_SCALE_READING_REQUIRED} decides whether a typed weight is accepted.
   */
  BigDecimal use(UUID companyId, UUID readingId, String reference) {
    if (readingId == null) {
      rules.enforce("PRD_SCALE_READING_REQUIRED", companyId, true, reference);
      return null;
    }
    Map<String, Object> r = jdbc.queryForList("SELECT r.*, s.company_id, s.code, s.calibrated_on, s.calibration_days "
        + "FROM production.scale_reading r JOIN production.scale s ON s.id = r.scale_id WHERE r.id = ? FOR UPDATE OF r",
        readingId).stream().findFirst().orElseThrow(() -> new BusinessException("PRD_SCALE_READING_UNKNOWN"));
    if (!companyId.equals(r.get("company_id"))) {
      throw new BusinessException("PRD_SCALE_READING_UNKNOWN");
    }
    if (r.get("used_by") != null) {
      throw new BusinessException(HttpStatus.CONFLICT, "PRD_SCALE_READING_USED", r.get("used_by"));
    }
    checkCalibration(r);
    jdbc.update("UPDATE production.scale_reading SET used_by = ?, used_at = ? WHERE id = ?", reference,
        Timestamp.from(Instant.now()), readingId);
    return (BigDecimal) r.get("net_kg");
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> scales(UUID companyId) {
    access.require("production:scale:read");
    return jdbc.queryForList("SELECT s.*, (s.calibrated_on + s.calibration_days) AS calibration_due FROM "
        + "production.scale s WHERE s.company_id = ? ORDER BY s.code", companyId);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> readings(UUID scaleId, boolean unusedOnly, int page, int size) {
    access.require("production:scale:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM production.scale_reading WHERE scale_id = ? AND (? = FALSE "
        + "OR used_by IS NULL)", Long.class, scaleId, unusedOnly);
    return new PageResponse<>(jdbc.queryForList("SELECT * FROM production.scale_reading WHERE scale_id = ? AND (? = "
        + "FALSE OR used_by IS NULL) ORDER BY read_at DESC LIMIT ? OFFSET ?", scaleId, unusedOnly, s, (long) p * s), p,
        s, total, (int) ((total + s - 1) / s));
  }

  private Map<String, Object> scale(UUID id) {
    return jdbc.queryForList("SELECT * FROM production.scale WHERE id = ?", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
  }
}
