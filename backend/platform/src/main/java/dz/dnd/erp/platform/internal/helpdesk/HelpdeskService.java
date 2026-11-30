package dz.dnd.erp.platform.internal.helpdesk;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.Errors;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Internal ERP support: P1-P4 tickets, parameterisable SLA, escalation and statistics. */
@Service
@Transactional
public class HelpdeskService {

  /** Global sequence owner for platform documents that belong to no company. */
  static final UUID GLOBAL = new UUID(0L, 0L);

  private final TicketRepository tickets;
  private final NumberingService numbering;
  private final Parameters parameters;
  private final Notifications notifications;
  private final AccessControl access;
  private final AuditTrail audit;
  private final Actors actors;
  private final JdbcTemplate jdbc;

  HelpdeskService(TicketRepository tickets, NumberingService numbering, Parameters parameters,
      Notifications notifications, AccessControl access, AuditTrail audit, Actors actors, JdbcTemplate jdbc) {
    this.tickets = tickets;
    this.numbering = numbering;
    this.parameters = parameters;
    this.notifications = notifications;
    this.access = access;
    this.audit = audit;
    this.actors = actors;
    this.jdbc = jdbc;
  }

  /** Any authenticated user may open a ticket. */
  public Ticket open(String title, String description, String priority, String category) {
    if (!List.of("P1", "P2", "P3", "P4").contains(priority)) {
      throw new BusinessException("HELPDESK_PRIORITY_INVALID", priority);
    }
    int hours = parameters.integer("helpdesk.sla." + priority + ".hours", null, 24);
    Ticket ticket = tickets.save(new Ticket(numbering.next(GLOBAL, "TICKET", LocalDate.now()), title, description,
        priority, category, actors.current(), Instant.now().plus(Duration.ofHours(hours))));
    audit.record("platform", "Ticket", ticket.getNumber(), "OPEN", null,
        Map.of("priority", priority, "title", title));
    if ("P1".equals(priority) || "P2".equals(priority)) {
      notifications.notifyRole(parameters.string("helpdesk.escalation.role", null, "ERP_ADMIN"), "HELPDESK",
          "Incident " + priority + " : " + title, description, "/helpdesk");
    }
    return ticket;
  }

  public Ticket assign(UUID id, String assignee) {
    access.require("platform:helpdesk:update");
    Ticket t = get(id);
    t.assign(assignee);
    notifications.notifyUser(assignee, "HELPDESK", "Ticket assigné " + t.getNumber(), t.getTitle(), "/helpdesk");
    return t;
  }

  public Ticket resolve(UUID id, String resolution) {
    access.require("platform:helpdesk:update");
    Ticket t = get(id);
    if (resolution == null || resolution.isBlank()) {
      throw new BusinessException("HELPDESK_RESOLUTION_REQUIRED");
    }
    t.resolve(resolution);
    audit.record("platform", "Ticket", t.getNumber(), "RESOLVE", null, Map.of("resolution", resolution));
    notifications.notifyUser(t.getRequester(), "HELPDESK", "Ticket résolu " + t.getNumber(), resolution,
        "/helpdesk");
    return t;
  }

  @Transactional(readOnly = true)
  public Page<Ticket> list(boolean all, Pageable pageable) {
    if (all) {
      access.require("platform:helpdesk:read");
      return tickets.findAllByOrderByCreatedAtDesc(pageable);
    }
    return tickets.findByRequesterOrderByCreatedAtDesc(actors.current(), pageable);
  }

  private Ticket get(UUID id) {
    return tickets.findById(id).orElseThrow(() -> Errors.notFound("Ticket", id));
  }

  @Scheduled(fixedDelayString = "${erp.helpdesk.sla-check-interval:PT10M}")
  @SchedulerLock(name = "helpdesk-sla", lockAtMostFor = "PT5M")
  public void scheduledSlaCheck() {
    escalateOverdue(Instant.now());
  }

  public int escalateOverdue(Instant now) {
    List<Ticket> overdue = tickets.findByEscalatedFalseAndSlaDueAtBeforeAndStatusIn(now,
        List.of("OPEN", "IN_PROGRESS"));
    String role = parameters.string("helpdesk.escalation.role", null, "ERP_ADMIN");
    for (Ticket t : overdue) {
      t.markEscalated();
      notifications.notifyRole(role, "HELPDESK", "SLA dépassé " + t.getNumber() + " (" + t.getPriority() + ")",
          t.getTitle(), "/helpdesk");
    }
    return overdue.size();
  }

  /** KPI "Support ERP": volumes by priority/status, SLA compliance, mean resolution time. */
  @Transactional(readOnly = true)
  public Map<String, Object> statistics(Instant from, Instant to) {
    access.require("platform:helpdesk:read");
    Map<String, Object> stats = new LinkedHashMap<>();
    stats.put("byPriority", jdbc.queryForList("SELECT priority, status, count(*) AS count FROM "
        + "platform.helpdesk_ticket WHERE created_at >= ? AND created_at < ? GROUP BY priority, status "
        + "ORDER BY priority, status", Timestamp.from(from), Timestamp.from(to)));
    stats.put("slaCompliancePct", jdbc.queryForObject("SELECT coalesce(round(100.0 * count(*) FILTER (WHERE "
        + "resolved_at IS NOT NULL AND resolved_at <= sla_due_at) / nullif(count(*) FILTER (WHERE resolved_at IS "
        + "NOT NULL), 0), 1), 100) FROM platform.helpdesk_ticket WHERE created_at >= ? AND created_at < ?",
        java.math.BigDecimal.class, Timestamp.from(from), Timestamp.from(to)));
    stats.put("meanResolutionHours", jdbc.queryForObject("SELECT round(avg(extract(epoch FROM (resolved_at - "
        + "created_at)) / 3600)::numeric, 1) FROM platform.helpdesk_ticket WHERE resolved_at IS NOT NULL "
        + "AND created_at >= ? AND created_at < ?", java.math.BigDecimal.class, Timestamp.from(from),
        Timestamp.from(to)));
    stats.put("openP1P2", jdbc.queryForObject("SELECT count(*) FROM platform.helpdesk_ticket WHERE priority IN "
        + "('P1','P2') AND status IN ('OPEN','IN_PROGRESS')", Long.class));
    return stats;
  }
}
