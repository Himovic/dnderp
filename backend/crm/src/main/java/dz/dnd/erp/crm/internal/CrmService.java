package dz.dnd.erp.crm.internal;

import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.masterdata.PartnerOnboarding;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opportunities (SCE-012): creation, qualification (mandatory notes), pipeline stages with default probabilities
 * (parameter), planned activities, conversion into a customer proposed to master data (draft partner validated by
 * its data owner) and won/lost closing.
 */
@Service
@Transactional
public class CrmService {

  public record OpportunityCommand(String title, String prospectName, String contactName, String email, String phone,
      String source, BigDecimal amount, LocalDate expectedClose) {
  }

  public record ActivityCommand(String kind, String subject, Instant dueAt) {
  }

  public record Conversion(String code, String legalName, String legalForm, String rc, String nif, String nis,
      Integer paymentTermsDays, String priceGroup) {
  }

  static final List<String> STAGES = List.of("LEAD", "QUALIFIED", "PROPOSAL", "NEGOTIATION", "WON", "LOST");

  private final JdbcTemplate jdbc;
  private final PartnerOnboarding onboarding;
  private final PartnerDirectory partners;
  private final AccessControl access;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  CrmService(JdbcTemplate jdbc, PartnerOnboarding onboarding, PartnerDirectory partners, AccessControl access,
      Parameters parameters, NumberingService numbering, AuditTrail audit, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.onboarding = onboarding;
    this.partners = partners;
    this.access = access;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  private Map<String, Object> row(UUID id) {
    return jdbc.queryForList("SELECT * FROM crm.opportunity WHERE id = ? FOR UPDATE", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Opportunity", id));
  }

  public UUID create(UUID companyId, OpportunityCommand c) {
    access.require("crm:opportunity:create");
    if (c.title() == null || c.title().isBlank() || c.prospectName() == null || c.prospectName().isBlank()) {
      throw new BusinessException("CRM_OPPORTUNITY_INVALID");
    }
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "OPPORTUNITY", LocalDate.now());
    jdbc.update("INSERT INTO crm.opportunity (id, company_id, number, title, prospect_name, contact_name, email, "
        + "phone, "
        + "source, amount, probability, expected_close, owner, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
        + "?, ?, "
        + "?)", id, companyId, number, c.title().trim(), c.prospectName().trim(), c.contactName(), c.email(), c.phone(),
        c.source(), c.amount() == null ? BigDecimal.ZERO : c.amount(), probability(companyId, "LEAD"),
        c.expectedClose(), me(), Timestamp.from(Instant.now()));
    history(id, null, "LEAD", null);
    audit.record("crm", "Opportunity", number, "CREATE", null, Map.of("prospect", c.prospectName()), null, companyId);
    return id;
  }

  /** Default probability of a stage (parameter {@code crm.stage-probabilities}). */
  int probability(UUID companyId, String stage) {
    String map = parameters.string("crm.stage-probabilities", companyId,
        "LEAD:10,QUALIFIED:30,PROPOSAL:50,NEGOTIATION:75,WON:100,LOST:0");
    return Arrays.stream(map.split(",")).map(s -> s.trim().split(":")).filter(kv -> kv.length == 2
        && kv[0].equals(stage)).map(kv -> Integer.parseInt(kv[1])).findFirst().orElse(0);
  }

  private void history(UUID id, String from, String to, String comment) {
    jdbc.update("INSERT INTO crm.stage_history (id, opportunity_id, from_stage, to_stage, changed_by, changed_at, "
        + "comment) VALUES (?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), id, from, to, me(), Timestamp.from(Instant.now()),
        comment);
  }

  /** Moves the opportunity in the pipeline; qualification needs notes, closed opportunities do not move. */
  public Map<String, Object> moveTo(UUID id, String stage, String comment) {
    access.require("crm:opportunity:update");
    Map<String, Object> o = row(id);
    String from = (String) o.get("stage");
    if (!STAGES.contains(stage) || "WON".equals(stage)) {
      throw new BusinessException("CRM_STAGE_INVALID", stage);
    }
    if ("WON".equals(from) || "LOST".equals(from)) {
      throw new BusinessException(HttpStatus.CONFLICT, "CRM_OPPORTUNITY_CLOSED", o.get("number"));
    }
    if ("QUALIFIED".equals(stage) && (comment == null || comment.trim().length() < 10)) {
      throw new BusinessException("CRM_QUALIFICATION_REQUIRED");
    }
    if ("LOST".equals(stage) && (comment == null || comment.trim().length() < 10)) {
      throw new BusinessException("REASON_REQUIRED");
    }
    UUID company = (UUID) o.get("company_id");
    jdbc.update("UPDATE crm.opportunity SET stage = ?, probability = ?, qualification = CASE WHEN ? = 'QUALIFIED' THEN "
        + "? ELSE qualification END, lost_reason = CASE WHEN ? = 'LOST' THEN ? ELSE lost_reason END, closed_at = CASE "
        + "WHEN ? = 'LOST' THEN now() ELSE closed_at END, version = version + 1 WHERE id = ?", stage,
        probability(company, stage), stage, comment, stage, comment, stage, id);
    history(id, from, stage, comment);
    audit.record("crm", "Opportunity", (String) o.get("number"), "STAGE", Map.of("stage", from),
        Map.of("stage", stage), comment, company);
    return get(id);
  }

  public Map<String, Object> planActivity(UUID id, ActivityCommand c) {
    access.require("crm:activity:create");
    Map<String, Object> o = row(id);
    if (c.subject() == null || c.subject().isBlank() || c.dueAt() == null) {
      throw new BusinessException("CRM_ACTIVITY_INVALID");
    }
    jdbc.update("INSERT INTO crm.activity (id, opportunity_id, kind, subject, due_at, owner, created_at) VALUES (?, ?, "
        + "?, ?, ?, ?, ?)", UUID.randomUUID(), id, c.kind() == null ? "TASK" : c.kind(), c.subject(),
        Timestamp.from(c.dueAt()), me(), Timestamp.from(Instant.now()));
    audit.record("crm", "Opportunity", (String) o.get("number"), "ACTIVITY", null, Map.of("subject", c.subject()),
        null, (UUID) o.get("company_id"));
    return get(id);
  }

  public Map<String, Object> completeActivity(UUID activityId, String outcome) {
    access.require("crm:activity:update");
    Map<String, Object> a = jdbc.queryForList("SELECT * FROM crm.activity WHERE id = ?", activityId).stream()
        .findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Activity", activityId));
    jdbc.update("UPDATE crm.activity SET done_at = ?, outcome = ? WHERE id = ?", Timestamp.from(Instant.now()), outcome,
        activityId);
    return get((UUID) a.get("opportunity_id"));
  }

  /**
   * Conversion: the prospect becomes a customer proposed to master data (DRAFT, validated by the data owner, who is
   * another user — the partner cannot be used for orders before); the opportunity is won.
   */
  public Map<String, Object> convert(UUID id, Conversion c) {
    access.require("crm:opportunity:update");
    Map<String, Object> o = row(id);
    String stage = (String) o.get("stage");
    if (!List.of("PROPOSAL", "NEGOTIATION").contains(stage)) {
      throw new BusinessException(HttpStatus.CONFLICT, "CRM_CONVERSION_STAGE", o.get("number"), stage);
    }
    UUID company = (UUID) o.get("company_id");
    UUID partner = onboarding.propose(company, new PartnerOnboarding.Proposal(c.code(), c.legalName() == null
        ? (String) o.get("prospect_name") : c.legalName(), c.legalForm(), Set.of("CUSTOMER"), c.rc(), c.nif(), c.nis(),
        c.paymentTermsDays(), null, c.priceGroup(), me()));
    jdbc.update("UPDATE crm.opportunity SET stage = 'WON', probability = 100, partner_id = ?, closed_at = now(), "
        + "version = version + 1 WHERE id = ?", partner, id);
    history(id, stage, "WON", "Converti en client " + c.code());
    audit.record("crm", "Opportunity", (String) o.get("number"), "CONVERT", Map.of("stage", stage),
        Map.of("stage", "WON", "partner", c.code()), null, company);
    return get(id);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID id) {
    access.require("crm:opportunity:read");
    Map<String, Object> o = new LinkedHashMap<>(jdbc.queryForMap("SELECT * FROM crm.opportunity WHERE id = ?", id));
    if (o.get("partner_id") instanceof UUID p) {
      partners.find(p).ifPresent(v -> {
        o.put("partner_code", v.code());
        o.put("partner_status", v.status());
      });
    }
    o.put("activities", jdbc.queryForList("SELECT * FROM crm.activity WHERE opportunity_id = ? ORDER BY due_at", id));
    o.put("history", jdbc.queryForList("SELECT * FROM crm.stage_history WHERE opportunity_id = ? ORDER BY changed_at",
        id));
    return o;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String stage, boolean mine, int page, int size) {
    access.require("crm:opportunity:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    String st = stage == null ? "" : stage;
    String owner = mine ? me() : "";
    String where = " FROM crm.opportunity WHERE company_id = ? AND (? = '' OR stage = ?) AND (? = '' OR owner = ?)";
    Object[] args = {companyId, st, st, owner, owner};
    long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, args);
    Object[] paged = Arrays.copyOf(args, args.length + 2);
    paged[args.length] = s;
    paged[args.length + 1] = (long) p * s;
    return new PageResponse<>(jdbc.queryForList("SELECT *" + where + " ORDER BY expected_close NULLS LAST, created_at "
        + "DESC LIMIT ? OFFSET ?", paged), p, s, total, (int) ((total + s - 1) / s));
  }

  /** Pipeline per stage: count, amount and weighted amount (amount × probability). */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> pipeline(UUID companyId) {
    access.require("crm:opportunity:read");
    return jdbc.queryForList("SELECT stage, count(*) AS count, coalesce(sum(amount), 0) AS amount, "
        + "coalesce(sum(amount * probability / 100.0), 0) AS weighted FROM crm.opportunity WHERE company_id = ? "
        + "GROUP BY stage ORDER BY array_position(ARRAY['LEAD','QUALIFIED','PROPOSAL','NEGOTIATION','WON','LOST'], "
        + "stage::text)", companyId);
  }

  /** Activities of the current user still to do, overdue first. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> myActivities() {
    access.require("crm:activity:read");
    return jdbc.queryForList("SELECT a.*, o.number, o.title FROM crm.activity a JOIN crm.opportunity o ON o.id = "
        + "a.opportunity_id WHERE a.owner = ? AND a.done_at IS NULL ORDER BY a.due_at LIMIT 200", me());
  }
}
