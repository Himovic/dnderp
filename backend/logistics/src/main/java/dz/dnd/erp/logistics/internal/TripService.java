package dz.dnd.erp.logistics.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.sales.SalesDeliveries;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Delivery trips: delivery notes grouped on a vehicle and a driver, delivered stop by stop with the proof of
 * delivery (O2C PCI 4) recorded on the sales delivery note; refrigerated vehicles log their temperature and a trip
 * with an excursion cannot be closed without a quality acknowledgement (rule LOG_TEMPERATURE_EXCURSION).
 */
@Service
@Transactional
public class TripService {

  public record VehicleCommand(String code, String plate, BigDecimal capacityKg, Boolean refrigerated,
      BigDecimal tempMin, BigDecimal tempMax, BigDecimal costPerKm) {
  }

  public record DriverCommand(String code, String name, String license, String phone, String username) {
  }

  public record TripCommand(LocalDate date, UUID vehicleId, UUID driverId, List<UUID> deliveryIds) {
  }

  private final JdbcTemplate jdbc;
  private final SalesDeliveries deliveries;
  private final AccessControl access;
  private final ControlRules rules;
  private final NumberingService numbering;
  private final Notifications notifications;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  TripService(JdbcTemplate jdbc, SalesDeliveries deliveries, AccessControl access, ControlRules rules,
      NumberingService numbering, Notifications notifications, AuditTrail audit, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.deliveries = deliveries;
    this.access = access;
    this.rules = rules;
    this.numbering = numbering;
    this.notifications = notifications;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  private Map<String, Object> trip(UUID id) {
    return jdbc.queryForList("SELECT * FROM logistics.trip WHERE id = ? FOR UPDATE", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Trip", id));
  }

  // ------------------------------------------------------------------ fleet

  public UUID addVehicle(UUID companyId, VehicleCommand c) {
    access.require("logistics:config:admin");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO logistics.vehicle (id, company_id, code, plate, capacity_kg, refrigerated, temp_min, "
        + "temp_max, cost_per_km) VALUES (?, ?, ?, ?, ?, ?, ?, ?, "
        + "?)", id, companyId, c.code(), c.plate(), c.capacityKg(),
        c.refrigerated() == null || c.refrigerated(), c.tempMin(), c.tempMax(), c.costPerKm() == null ? BigDecimal.ZERO
            : c.costPerKm());
    audit.record("logistics", "Vehicle", c.code(), "CREATE", null, Map.of("plate", c.plate()), null, companyId);
    return id;
  }

  public UUID addDriver(UUID companyId, DriverCommand c) {
    access.require("logistics:config:admin");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO logistics.driver (id, company_id, code, name, license, phone, username) VALUES (?, ?, "
        + "?, ?, "
        + "?, ?, ?)", id, companyId, c.code(), c.name(), c.license(), c.phone(), c.username());
    audit.record("logistics", "Driver", c.code(), "CREATE", null, Map.of("name", c.name()), null, companyId);
    return id;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> fleet(UUID companyId) {
    access.require("logistics:trip:read");
    return Map.of("vehicles", jdbc.queryForList("SELECT * FROM logistics.vehicle WHERE company_id = ? AND active ORDER "
        + "BY code", companyId), "drivers", jdbc.queryForList("SELECT * FROM logistics.driver WHERE company_id = ? AND "
        + "active ORDER BY name", companyId));
  }

  /** Delivery notes shipped and not yet on a trip. */
  @Transactional(readOnly = true)
  public List<SalesDeliveries.DeliveryView> toRoute(UUID companyId) {
    access.require("logistics:trip:read");
    List<UUID> planned = jdbc.queryForList("SELECT delivery_id FROM logistics.trip_stop", UUID.class);
    return deliveries.deliveriesToRoute(companyId).stream().filter(d -> !planned.contains(d.id())).toList();
  }

  // ------------------------------------------------------------------ trips

  public UUID plan(UUID companyId, TripCommand c) {
    access.require("logistics:trip:create");
    if (c.deliveryIds() == null || c.deliveryIds().isEmpty()) {
      throw new BusinessException("INV_LINES_REQUIRED");
    }
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "TRIP", c.date() == null ? LocalDate.now() : c.date());
    jdbc.update("INSERT INTO logistics.trip (id, company_id, number, trip_date, vehicle_id, driver_id, created_by, "
        + "created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, number, c.date() == null ? LocalDate.now()
            : c.date(), c.vehicleId(), c.driverId(), me(), Timestamp.from(Instant.now()));
    int seq = 1;
    for (UUID deliveryId : c.deliveryIds()) {
      SalesDeliveries.DeliveryView d = deliveries.delivery(deliveryId).filter(v -> v.companyId().equals(companyId))
          .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Delivery", deliveryId));
      if (!"SHIPPED".equals(d.status())) {
        throw new BusinessException("LOG_DELIVERY_NOT_SHIPPED", d.number());
      }
      jdbc.update("INSERT INTO logistics.trip_stop (id, trip_id, seq, delivery_id, delivery_number, customer_name, "
          + "address) VALUES (?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), id, seq++, deliveryId, d.number(),
          d.customerName(), d.deliveryAddress());
    }
    audit.record("logistics", "Trip", number, "PLAN", null, Map.of("stops", c.deliveryIds().size()), null, companyId);
    return id;
  }

  public Map<String, Object> depart(UUID tripId) {
    access.require("logistics:trip:update");
    Map<String, Object> t = trip(tripId);
    if (!"PLANNED".equals(t.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "LOG_TRIP_STATUS_INVALID", t.get("number"), t.get("status"));
    }
    jdbc.update("UPDATE logistics.trip SET status = 'IN_PROGRESS', departed_at = ?, version = version + 1 WHERE id = ?",
        Timestamp.from(Instant.now()), tripId);
    audit.record("logistics", "Trip", (String) t.get("number"), "DEPART", Map.of("status", "PLANNED"),
        Map.of("status", "IN_PROGRESS"), null, (UUID) t.get("company_id"));
    return get(tripId);
  }

  /** Proof of delivery at a stop (driver): recorded on the sales delivery note with the scan of the signed BL. */
  public Map<String, Object> deliverStop(UUID stopId, String signedBy, String remarks, String filename,
      String contentType, byte[] scan) {
    access.require("logistics:delivery:update");
    Map<String, Object> s = jdbc.queryForList("SELECT * FROM logistics.trip_stop WHERE id = ? FOR UPDATE", stopId)
        .stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Stop", stopId));
    Map<String, Object> t = trip((UUID) s.get("trip_id"));
    if (!"IN_PROGRESS".equals(t.get("status")) || !"PENDING".equals(s.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "LOG_TRIP_STATUS_INVALID", t.get("number"), t.get("status"));
    }
    deliveries.confirmDelivery((UUID) s.get("delivery_id"), signedBy, remarks, filename, contentType, scan);
    jdbc.update("UPDATE logistics.trip_stop SET status = 'DELIVERED', done_at = ?, remarks = ? WHERE id = ?",
        Timestamp.from(Instant.now()), remarks, stopId);
    return get((UUID) s.get("trip_id"));
  }

  public Map<String, Object> failStop(UUID stopId, String reason) {
    access.require("logistics:delivery:update");
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Map<String, Object> s = jdbc.queryForMap("SELECT * FROM logistics.trip_stop WHERE id = ?", stopId);
    jdbc.update("UPDATE logistics.trip_stop SET status = 'FAILED', done_at = ?, remarks = ? WHERE id = ? AND status = "
        + "'PENDING'", Timestamp.from(Instant.now()), reason, stopId);
    return get((UUID) s.get("trip_id"));
  }

  /** Temperature reading of a refrigerated vehicle; an excursion alerts quality. */
  public Map<String, Object> recordTemperature(UUID tripId, BigDecimal temperature) {
    access.require("logistics:trip:update");
    Map<String, Object> t = trip(tripId);
    Map<String, Object> v = jdbc.queryForMap("SELECT * FROM logistics.vehicle WHERE id = ?", t.get("vehicle_id"));
    BigDecimal min = (BigDecimal) v.get("temp_min");
    BigDecimal max = (BigDecimal) v.get("temp_max");
    boolean out = Boolean.TRUE.equals(v.get("refrigerated")) && (min != null && temperature.compareTo(min) < 0
        || max != null && temperature.compareTo(max) > 0);
    jdbc.update("INSERT INTO logistics.temperature_reading (id, trip_id, read_at, temperature, out_of_range, "
        + "recorded_by) VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(), tripId, Timestamp.from(Instant.now()),
        temperature, out, me());
    if (out) {
      notifications.notifyRole("QUALITY_MANAGER", "LOGISTICS", "Rupture de la chaîne du froid : " + t.get("number"),
          v.get("code") + " : " + temperature.toPlainString() + " °C (plage " + min + " / " + max + ")",
          "/logistics/trips/" + tripId);
    }
    return get(tripId);
  }

  /** Quality acknowledgement of a temperature excursion (required to close the trip). */
  public Map<String, Object> acknowledgeExcursion(UUID tripId, String reason) {
    access.require("logistics:trip:validate");
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Map<String, Object> t = trip(tripId);
    jdbc.update("UPDATE logistics.trip SET excursion_ack_by = ?, excursion_ack_reason = ? WHERE id = ?", me(), reason,
        tripId);
    audit.record("logistics", "Trip", (String) t.get("number"), "EXCURSION_ACK", null, Map.of("by", me()), reason,
        (UUID) t.get("company_id"));
    return get(tripId);
  }

  /** Return of the vehicle: every stop delivered or failed, kilometres and cost; excursions acknowledged. */
  public Map<String, Object> close(UUID tripId, BigDecimal km) {
    access.require("logistics:trip:update");
    Map<String, Object> t = trip(tripId);
    if (!"IN_PROGRESS".equals(t.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "LOG_TRIP_STATUS_INVALID", t.get("number"), t.get("status"));
    }
    Long pending = jdbc.queryForObject("SELECT count(*) FROM logistics.trip_stop WHERE trip_id = ? AND status = "
        + "'PENDING'", Long.class, tripId);
    if (pending > 0) {
      throw new BusinessException("LOG_STOPS_PENDING", pending);
    }
    Long excursions = jdbc.queryForObject("SELECT count(*) FROM logistics.temperature_reading WHERE trip_id = ? AND "
        + "out_of_range", Long.class, tripId);
    UUID company = (UUID) t.get("company_id");
    rules.enforce("LOG_TEMPERATURE_EXCURSION", company, excursions > 0 && t.get("excursion_ack_by") == null,
        t.get("number"), excursions);
    BigDecimal rate = jdbc.queryForObject("SELECT cost_per_km FROM logistics.vehicle WHERE id = ?", BigDecimal.class,
        t.get("vehicle_id"));
    BigDecimal cost = km == null ? BigDecimal.ZERO : km.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    jdbc.update("UPDATE logistics.trip SET status = 'CLOSED', returned_at = ?, km = ?, cost = ?, version = version + 1 "
        + "WHERE id = ?", Timestamp.from(Instant.now()), km, cost, tripId);
    audit.record("logistics", "Trip", (String) t.get("number"), "CLOSE", Map.of("status", "IN_PROGRESS"),
        Map.of("status", "CLOSED", "cost", cost.toPlainString()), null, company);
    return get(tripId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID tripId) {
    access.require("logistics:trip:read");
    Map<String, Object> t = new LinkedHashMap<>(jdbc.queryForMap("SELECT * FROM logistics.trip WHERE id = ?", tripId));
    t.put("vehicle", jdbc.queryForMap("SELECT * FROM logistics.vehicle WHERE id = ?", t.get("vehicle_id")));
    t.put("driver", jdbc.queryForMap("SELECT * FROM logistics.driver WHERE id = ?", t.get("driver_id")));
    t.put("stops", jdbc.queryForList("SELECT * FROM logistics.trip_stop WHERE trip_id = ? ORDER BY seq", tripId));
    t.put("temperatures", jdbc.queryForList("SELECT * FROM logistics.temperature_reading WHERE trip_id = ? ORDER BY "
        + "read_at", tripId));
    return t;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, int page, int size) {
    access.require("logistics:trip:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM logistics.trip WHERE company_id = ?", Long.class, companyId);
    Object[] args = Arrays.asList(companyId, s, (long) p * s).toArray();
    return new PageResponse<>(jdbc.queryForList("SELECT t.*, v.code AS vehicle_code, d.name AS driver_name, (SELECT "
        + "count(*) FROM logistics.trip_stop st WHERE st.trip_id = t.id) AS stops FROM logistics.trip t JOIN "
        + "logistics.vehicle v ON v.id = t.vehicle_id JOIN logistics.driver d ON d.id = t.driver_id WHERE t.company_id "
        + "= ? ORDER BY t.trip_date DESC, t.number DESC LIMIT ? OFFSET ?", args), p, s, total,
        (int) ((total + s - 1) / s));
  }
}
