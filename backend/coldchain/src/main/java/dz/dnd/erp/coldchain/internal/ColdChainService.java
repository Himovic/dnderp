package dz.dnd.erp.coldchain.internal;

import dz.dnd.erp.inventory.LotQuality;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.quality.NonConformities;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cold chain monitoring: a reading outside the sensor range opens an excursion; beyond the tolerated duration
 * ({@code coldchain.excursion-tolerance-minutes}) it is confirmed — quality alerted, a non-conformity opened and, when
 * rule {@code COLD_EXCURSION_AUTO_BLOCK} is BLOCK, every lot stored in the covered locations blocked. A short
 * excursion back in range before the tolerance closes by itself. Confirmed excursions are acknowledged by quality
 * with a motivated decision once ended. Silent sensors are alerted. Daily register (min / max / average).
 */
@Service
@Transactional
public class ColdChainService {

  private static final Set<String> KINDS = Set.of("ROOM", "DOCK", "VEHICLE", "DISPLAY");

  public record SensorCommand(String code, String name, String kind, BigDecimal minTemp, BigDecimal maxTemp,
      Integer intervalMinutes, List<String> locationCodes) {
  }

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final CurrentUserProvider users;
  private final LogisticsDirectory logistics;
  private final StockService stock;
  private final LotQuality lots;
  private final NonConformities nonconformities;

  ColdChainService(JdbcTemplate jdbc, AccessControl access, ControlRules rules, Parameters parameters,
      NumberingService numbering, AuditTrail audit, Notifications notifications, CurrentUserProvider users,
      LogisticsDirectory logistics, StockService stock, LotQuality lots, NonConformities nonconformities) {
    this.jdbc = jdbc;
    this.access = access;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.notifications = notifications;
    this.users = users;
    this.logistics = logistics;
    this.stock = stock;
    this.lots = lots;
    this.nonconformities = nonconformities;
  }

  private String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  private Map<String, Object> row(String table, UUID id) {
    return jdbc.queryForList("SELECT * FROM coldchain." + table + " WHERE id = ?", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", table, id));
  }

  // ------------------------------------------------------------------ sensors

  public UUID addSensor(UUID companyId, SensorCommand c) {
    access.require("coldchain:sensor:create");
    if (!KINDS.contains(c.kind())) {
      throw new BusinessException("COLD_SENSOR_KIND_INVALID", c.kind());
    }
    if (c.minTemp() == null && c.maxTemp() == null) {
      throw new BusinessException("COLD_RANGE_REQUIRED", c.code());
    }
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO coldchain.sensor (id, company_id, code, name, kind, min_temp, max_temp, interval_minutes, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, c.code(), c.name(), c.kind(),
        c.minTemp(), c.maxTemp(), c.intervalMinutes() == null ? 15 : c.intervalMinutes(), me(),
        Timestamp.from(Instant.now()));
    for (String code : c.locationCodes() == null ? List.<String>of() : c.locationCodes()) {
      LogisticsDirectory.LocationView l = logistics.locationByCode(companyId, code.trim())
          .orElseThrow(() -> new BusinessException("COLD_LOCATION_UNKNOWN", code));
      jdbc.update("INSERT INTO coldchain.sensor_location (sensor_id, location_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
          id, l.id());
    }
    audit.record("coldchain", "Sensor", c.code(), "CREATE", null, Map.of("range", c.minTemp() + " .. " + c.maxTemp(),
        "locations", String.valueOf(c.locationCodes())), null, companyId);
    return id;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> sensors(UUID companyId) {
    access.require("coldchain:sensor:read");
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> s : jdbc.queryForList("SELECT s.*, EXISTS (SELECT 1 FROM coldchain.excursion e WHERE "
        + "e.sensor_id = s.id AND e.status IN ('OPEN', 'CONFIRMED')) AS alarm, (s.last_read_at IS NULL OR "
        + "s.last_read_at < now() - make_interval(mins => s.interval_minutes * 3)) AS offline FROM coldchain.sensor s "
        + "WHERE s.company_id = ? ORDER BY s.code", companyId)) {
      Map<String, Object> m = new LinkedHashMap<>(s);
      m.put("locations", jdbc.queryForList("SELECT location_id FROM coldchain.sensor_location WHERE sensor_id = ?",
          UUID.class, s.get("id")).stream().map(l -> logistics.location(l).map(LogisticsDirectory.LocationView::code)
          .orElse("?")).toList());
      m.put("state", Boolean.TRUE.equals(s.get("alarm")) ? "ALARM" : Boolean.TRUE.equals(s.get("offline"))
          ? "OFFLINE" : "OK");
      out.add(m);
    }
    return out;
  }

  // ------------------------------------------------------------------ readings and excursions

  /** Reading of a sensor (gateway or manual round); {@code readAt} defaults to now. */
  public Map<String, Object> record(UUID sensorId, BigDecimal value, Instant readAt) {
    access.require("coldchain:reading:create");
    Map<String, Object> s = jdbc.queryForList("SELECT * FROM coldchain.sensor WHERE id = ? FOR UPDATE", sensorId)
        .stream().findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "sensor",
            sensorId));
    if (value == null) {
      throw new BusinessException("COLD_VALUE_REQUIRED");
    }
    Instant at = readAt == null ? Instant.now() : readAt;
    BigDecimal min = (BigDecimal) s.get("min_temp");
    BigDecimal max = (BigDecimal) s.get("max_temp");
    boolean inRange = (min == null || value.compareTo(min) >= 0) && (max == null || value.compareTo(max) <= 0);
    jdbc.update("INSERT INTO coldchain.reading (id, sensor_id, value, read_at, in_range, recorded_by) VALUES (?, ?, ?, "
        + "?, ?, ?)", UUID.randomUUID(), sensorId, value, Timestamp.from(at), inRange, me());
    jdbc.update("UPDATE coldchain.sensor SET last_value = ?, last_read_at = ?, offline_alert_at = NULL WHERE id = ? "
        + "AND "
        + "(last_read_at IS NULL OR last_read_at <= ?)", value, Timestamp.from(at), sensorId, Timestamp.from(at));
    UUID company = (UUID) s.get("company_id");
    Map<String, Object> open = jdbc.queryForList("SELECT * FROM coldchain.excursion WHERE sensor_id = ? AND ended_at "
        + "IS NULL FOR UPDATE", sensorId).stream().findFirst().orElse(null);
    if (!inRange) {
      if (open == null) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO coldchain.excursion (id, company_id, number, sensor_id, started_at, peak_value) "
            + "VALUES "
            + "(?, ?, ?, ?, ?, ?)", id, company, numbering.next(company, "COLD_EXCURSION", LocalDate.now()), sensorId,
            Timestamp.from(at), value);
        open = row("excursion", id);
      } else {
        BigDecimal peak = (BigDecimal) open.get("peak_value");
        boolean worse = max != null && value.compareTo(max) > 0 ? value.compareTo(peak) > 0 : value.compareTo(peak) < 0;
        if (worse) {
          jdbc.update("UPDATE coldchain.excursion SET peak_value = ? WHERE id = ?", value, open.get("id"));
        }
      }
      Instant started = ((Timestamp) open.get("started_at")).toInstant();
      int tolerance = parameters.integer("coldchain.excursion-tolerance-minutes", company, 30);
      if ("OPEN".equals(open.get("status")) && Duration.between(started, at).toMinutes() >= tolerance) {
        confirm(s, row("excursion", (UUID) open.get("id")), value);
      }
    } else if (open != null) {
      jdbc.update("UPDATE coldchain.excursion SET ended_at = ?, status = CASE WHEN status = 'OPEN' THEN 'SHORT' ELSE "
          + "status END WHERE id = ?", Timestamp.from(at), open.get("id"));
    }
    return view(sensorId);
  }

  /** Confirmed excursion: alert, non-conformity and, when the rule is BLOCK, blocking of the stored lots. */
  private void confirm(Map<String, Object> s, Map<String, Object> e, BigDecimal value) {
    UUID company = (UUID) s.get("company_id");
    String title = "Rupture de la chaîne du froid — " + s.get("code") + " (" + value.toPlainString() + " °C)";
    boolean autoBlock = rules.rule("COLD_EXCURSION_AUTO_BLOCK", company)
        .map(r -> r.mode() == ControlRules.Mode.BLOCK).orElse(true);
    Set<String> blocked = new LinkedHashSet<>();
    if (autoBlock) {
      for (UUID location : jdbc.queryForList("SELECT location_id FROM coldchain.sensor_location WHERE sensor_id = ?",
          UUID.class, s.get("id"))) {
        for (StockService.StockLine l : stock.stockAt(location)) {
          if ("AVAILABLE".equals(l.lotStatus()) || "QUARANTINE".equals(l.lotStatus())) {
            if (!blocked.contains(l.lotNumber())) {
              lots.block(l.lotId(), "Excursion " + e.get("number") + " : " + title);
            }
          }
          if (!"NC".equals(l.lotStatus())) {
            blocked.add(l.lotNumber());
            jdbc.update("INSERT INTO coldchain.excursion_lot (excursion_id, lot_id, lot_number, location_id) VALUES "
                + "(?, "
                + "?, ?, ?) ON CONFLICT DO NOTHING", e.get("id"), l.lotId(), l.lotNumber(), location);
          }
        }
      }
    }
    UUID nc = nonconformities.raise(company, "COLDCHAIN", (String) e.get("number"), null, title, "Capteur " + s.get(
        "name") + ", plage [" + s.get("min_temp") + " ; " + s.get("max_temp") + "], début " + e.get("started_at")
        + (blocked.isEmpty() ? "" : " — lots bloqués : " + String.join(", ", blocked)), "MAJOR");
    jdbc.update("UPDATE coldchain.excursion SET status = 'CONFIRMED', confirmed_at = now(), nonconformity_id = ?, "
        + "lots_blocked = ? WHERE id = ?", nc, blocked.size(), e.get("id"));
    audit.record("coldchain", "Excursion", (String) e.get("number"), "CONFIRM", null, Map.of("sensor", s.get("code"),
        "lotsBlocked", blocked.size()), title, company);
    notifications.notifyRole("QUALITY_MANAGER", "COLDCHAIN", title, blocked.size() + " lot(s) bloqué(s)",
        "/coldchain/excursions/" + e.get("id"));
  }

  /**
   * Acknowledgement by quality (not by logistics), once the excursion has ended: decision on the product and
   * motivation. Blocked lots are then released through the normal double validation, or handled in the NC.
   */
  public Map<String, Object> acknowledge(UUID excursionId, String decision, String comment) {
    access.require("coldchain:excursion:validate");
    if (comment == null || comment.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    if (!"PRODUCT_SAFE".equals(decision) && !"PRODUCT_AT_RISK".equals(decision)) {
      throw new BusinessException("COLD_DECISION_INVALID", decision);
    }
    Map<String, Object> e = jdbc.queryForList("SELECT * FROM coldchain.excursion WHERE id = ? FOR UPDATE",
        excursionId).stream().findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND",
            "excursion", excursionId));
    if (!"CONFIRMED".equals(e.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "COLD_STATUS_INVALID", e.get("number"), e.get("status"));
    }
    if (e.get("ended_at") == null) {
      throw new BusinessException("COLD_EXCURSION_STILL_OPEN", e.get("number"));
    }
    jdbc.update("UPDATE coldchain.excursion SET status = 'ACKNOWLEDGED', decision = ?, comment = ?, acknowledged_by = "
        + "?, acknowledged_at = now() WHERE id = ?", decision, comment, me(), excursionId);
    audit.record("coldchain", "Excursion", (String) e.get("number"), "ACKNOWLEDGE", Map.of("status", "CONFIRMED"),
        Map.of("status", "ACKNOWLEDGED", "decision", decision), comment, (UUID) e.get("company_id"));
    return excursion(excursionId);
  }

  // ------------------------------------------------------------------ monitoring

  /** Scheduled: sensors silent for 3 intervals are alerted once. */
  @Scheduled(cron = "${erp.coldchain.offline-check-cron:0 */10 * * * *}")
  public void alertSilentSensors() {
    for (Map<String, Object> s : jdbc.queryForList("UPDATE coldchain.sensor SET offline_alert_at = now() WHERE active "
        + "AND offline_alert_at IS NULL AND (last_read_at IS NULL OR last_read_at < now() - make_interval(mins => "
        + "interval_minutes * 3)) RETURNING code, name")) {
      notifications.notifyRole("QUALITY_MANAGER", "COLDCHAIN", "Capteur muet : " + s.get("code"),
          (String) s.get("name"), "/coldchain");
    }
  }

  @Transactional(readOnly = true)
  public Map<String, Object> sensor(UUID sensorId) {
    access.require("coldchain:sensor:read");
    return view(sensorId);
  }

  private Map<String, Object> view(UUID sensorId) {
    Map<String, Object> s = new LinkedHashMap<>(row("sensor", sensorId));
    s.put("open_excursion", jdbc.queryForList("SELECT * FROM coldchain.excursion WHERE sensor_id = ? AND status IN "
        + "('OPEN', 'CONFIRMED') ORDER BY started_at DESC LIMIT 1", sensorId).stream().findFirst().orElse(null));
    return s;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> excursion(UUID excursionId) {
    access.require("coldchain:excursion:read");
    Map<String, Object> e = new LinkedHashMap<>(row("excursion", excursionId));
    Map<String, Object> s = row("sensor", (UUID) e.get("sensor_id"));
    e.put("sensor_code", s.get("code"));
    e.put("sensor_name", s.get("name"));
    e.put("lots", jdbc.queryForList("SELECT lot_id, lot_number, location_id FROM coldchain.excursion_lot WHERE "
        + "excursion_id = ? ORDER BY lot_number", excursionId).stream().map(l -> {
          Map<String, Object> m = new LinkedHashMap<>(l);
          stock.lot((UUID) l.get("lot_id")).ifPresent(v -> m.put("lot_status", v.status()));
          logistics.location((UUID) l.get("location_id")).ifPresent(v -> m.put("location_code", v.code()));
          return m;
        }).toList());
    return e;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> excursions(UUID companyId, String status, int page, int size) {
    access.require("coldchain:excursion:read");
    int sz = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    String st = status == null ? "" : status;
    long total = jdbc.queryForObject("SELECT count(*) FROM coldchain.excursion WHERE company_id = ? AND (? = '' OR "
        + "status = ?)", Long.class, companyId, st, st);
    return new PageResponse<>(jdbc.queryForList("SELECT e.*, s.code AS sensor_code, s.name AS sensor_name FROM "
        + "coldchain.excursion e JOIN coldchain.sensor s ON s.id = e.sensor_id WHERE e.company_id = ? AND (? = '' OR "
        + "e.status = ?) ORDER BY e.started_at DESC LIMIT ? OFFSET ?", companyId, st, st, sz, (long) p * sz), p, sz,
        total, (int) ((total + sz - 1) / sz));
  }

  /** Daily register of a sensor (HACCP evidence): min, max, average, readings and readings out of range. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> daily(UUID sensorId, LocalDate from, LocalDate to) {
    access.require("coldchain:reading:read");
    LocalDate f = from == null ? LocalDate.now().minusDays(7) : from;
    LocalDate t = (to == null ? LocalDate.now() : to).plusDays(1);
    ZoneId zone = ZoneId.systemDefault();
    return jdbc.queryForList("SELECT CAST(read_at AT TIME ZONE ? AS DATE) AS day, min(value) AS min, max(value) AS "
        + "max, "
        + "round(avg(value), 2) AS avg, count(*) AS readings, count(*) FILTER (WHERE NOT in_range) AS out_of_range "
        + "FROM "
        + "coldchain.reading WHERE sensor_id = ? AND read_at >= ? AND read_at < ? GROUP BY 1 ORDER BY 1", zone.getId(),
        sensorId, Timestamp.from(f.atStartOfDay(zone).toInstant()), Timestamp.from(t.atStartOfDay(zone).toInstant()));
  }
}
