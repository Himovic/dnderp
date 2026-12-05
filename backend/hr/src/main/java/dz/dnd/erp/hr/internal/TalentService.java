package dz.dnd.erp.hr.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Skills, authorisations, training and appraisals: skills required by positions and gaps of employees (SCE-035);
 * authorisations with expiry alerts (RH-130); training needs, sessions, attendance and hot / cold evaluations, the
 * provider's payment validated only with the attendance sheet and within the annual budget, by another user than the
 * organiser (SCE-034, PCI 3); appraisals calibrated by HR, raise envelope validated outside the evaluators (PCI 4).
 */
@Service
@Transactional
public class TalentService {

  private final JdbcTemplate jdbc;
  private final HrSupport support;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final DocumentStore documents;

  TalentService(JdbcTemplate jdbc, HrSupport support, AccessControl access, SegregationOfDuties sod, ControlRules rules,
      Parameters parameters, NumberingService numbering, AuditTrail audit, Notifications notifications,
      DocumentStore documents) {
    this.jdbc = jdbc;
    this.support = support;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.notifications = notifications;
    this.documents = documents;
  }

  // ------------------------------------------------------------------ skills and authorisations

  public UUID addSkill(UUID companyId, String code, String name, String kind, Integer validityMonths) {
    access.require("hr:skill:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO hr.skill (id, company_id, code, name, kind, validity_months) VALUES (?, ?, ?, ?, ?, "
        + "?)", id,
        companyId, code, name, kind == null ? "SKILL" : kind, validityMonths);
    return id;
  }

  public void requireSkill(UUID positionId, UUID skillId, int level) {
    access.require("hr:skill:update");
    jdbc.update("INSERT INTO hr.position_skill (position_id, skill_id, required_level) VALUES (?, ?, ?) ON CONFLICT "
        + "(position_id, skill_id) DO UPDATE SET required_level = EXCLUDED.required_level", positionId, skillId, level);
  }

  /** Skill or authorisation held by an employee; an authorisation expires after its validity. */
  public void assess(UUID employeeId, UUID skillId, int level, LocalDate obtainedOn) {
    access.require("hr:skill:update");
    Map<String, Object> s = support.row("skill", skillId);
    LocalDate on = obtainedOn == null ? LocalDate.now() : obtainedOn;
    LocalDate expires = s.get("validity_months") == null ? null : on.plusMonths(((Number) s.get("validity_months"))
        .longValue());
    jdbc.update("INSERT INTO hr.employee_skill (employee_id, skill_id, level, obtained_on, expires_on) VALUES (?, "
        + "?, ?, "
        + "?, ?) ON CONFLICT (employee_id, skill_id) DO UPDATE SET level = EXCLUDED.level, obtained_on = "
        + "EXCLUDED.obtained_on, expires_on = EXCLUDED.expires_on", employeeId, skillId, level, on, expires);
    audit.record("hr", "EmployeeSkill", employeeId + "/" + s.get("code"), "ASSESS", null, Map.of("level", level,
        "expires", String.valueOf(expires)), null, (UUID) s.get("company_id"));
  }

  /** Gaps between the skills required by the position and those held (expired authorisations count as missing). */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> gaps(UUID employeeId) {
    access.require("hr:skill:read");
    return jdbc.queryForList("SELECT s.id AS skill_id, s.code, s.name, s.kind, ps.required_level, coalesce(CASE WHEN "
        + "es.expires_on IS NOT NULL AND es.expires_on < current_date THEN 0 ELSE es.level END, 0) AS level, "
        + "es.expires_on, (ps.required_level - coalesce(CASE WHEN es.expires_on IS NOT NULL AND es.expires_on < "
        + "current_date THEN 0 ELSE es.level END, 0)) AS gap FROM hr.employee e JOIN hr.position_skill ps ON "
        + "ps.position_id = e.position_id JOIN hr.skill s ON s.id = ps.skill_id LEFT JOIN hr.employee_skill es ON "
        + "es.employee_id = e.id AND es.skill_id = s.id WHERE e.id = ? ORDER BY gap DESC, s.code", employeeId);
  }

  /** Authorisations expiring within the horizon (or expired) of active employees. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> expiringAuthorizations(UUID companyId, Integer days) {
    access.require("hr:skill:read");
    return expiring(companyId, days == null ? 60 : days);
  }

  private List<Map<String, Object>> expiring(UUID companyId, int days) {
    return jdbc.queryForList("SELECT e.id AS employee_id, e.matricule, e.first_name, e.last_name, s.code, s.name, "
        + "es.expires_on FROM hr.employee_skill es JOIN hr.employee e ON e.id = es.employee_id JOIN hr.skill s ON "
        + "s.id = es.skill_id WHERE e.company_id = ? AND e.status = 'ACTIVE' AND es.expires_on IS NOT NULL AND "
        + "es.expires_on <= current_date + ? ORDER BY es.expires_on", companyId, days);
  }

  @Scheduled(cron = "${erp.hr.authorization-check-cron:0 0 6 * * MON}")
  public void alertExpiringAuthorizations() {
    for (UUID company : jdbc.queryForList("SELECT DISTINCT company_id FROM hr.employee WHERE status = 'ACTIVE'",
        UUID.class)) {
      List<Map<String, Object>> list = expiring(company, parameters.integer("hr.authorization-alert-days", company,
          60));
      if (!list.isEmpty()) {
        notifications.notifyRole("HR_MANAGER", "HR", list.size() + " habilitation(s) à renouveler",
            list.stream().limit(20).map(r -> r.get("matricule") + " " + r.get("code") + " " + r.get("expires_on"))
                .reduce((a, b) -> a + ", " + b).orElse(""), "/hr/skills");
      }
    }
  }

  // ------------------------------------------------------------------ training (SCE-034, PCI 3)

  public UUID addNeed(UUID employeeId, UUID skillId, String reason) {
    access.require("hr:training:create");
    HrSupport.requireText(reason, 10, "REASON_REQUIRED");
    Map<String, Object> e = support.row("employee", employeeId);
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO hr.training_need (id, company_id, employee_id, skill_id, reason, created_by, created_at) "
        + "VALUES (?, ?, ?, ?, ?, ?, now())", id, e.get("company_id"), employeeId, skillId, reason, support.me());
    return id;
  }

  public UUID planSession(UUID companyId, String title, UUID skillId, UUID providerId, LocalDate start, LocalDate end,
      BigDecimal hours, BigDecimal cost, List<UUID> needs) {
    access.require("hr:training:create");
    UUID id = UUID.randomUUID();
    String number = numbering.next(companyId, "HR_TRAINING", LocalDate.now());
    jdbc.update("INSERT INTO hr.training_session (id, company_id, number, title, skill_id, provider_id, start_date, "
        + "end_date, hours, cost, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
        + "now())", id, companyId,
        number, title, skillId, providerId, start, end, hours, cost, support.me());
    for (UUID need : needs == null ? List.<UUID>of() : needs) {
      Map<String, Object> n = support.row("training_need", need);
      jdbc.update("INSERT INTO hr.training_enrolment (session_id, employee_id, need_id) VALUES (?, ?, ?) ON "
          + "CONFLICT DO "
          + "NOTHING", id, n.get("employee_id"), need);
      jdbc.update("UPDATE hr.training_need SET status = 'PLANNED' WHERE id = ?", need);
    }
    audit.record("hr", "TrainingSession", number, "PLAN", null, Map.of("cost", cost.toPlainString(), "trainees",
        needs == null ? 0 : needs.size()), title, companyId);
    return id;
  }

  public void enrol(UUID sessionId, UUID employeeId) {
    access.require("hr:training:update");
    jdbc.update("INSERT INTO hr.training_enrolment (session_id, employee_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
        sessionId, employeeId);
  }

  /** Attendance and hot evaluation; the session is done once every trainee is marked. */
  public Map<String, Object> attendance(UUID sessionId, UUID employeeId, boolean attended, Integer hotScore) {
    access.require("hr:training:update");
    Map<String, Object> s = support.lock("training_session", sessionId);
    HrSupport.requireStatus(s, "PLANNED", "DONE");
    jdbc.update("UPDATE hr.training_enrolment SET attended = ?, hot_score = ? WHERE session_id = ? AND employee_id = ?",
        attended, hotScore, sessionId, employeeId);
    Long unmarked = jdbc.queryForObject("SELECT count(*) FROM hr.training_enrolment WHERE session_id = ? AND attended "
        + "IS NULL", Long.class, sessionId);
    if (unmarked == 0) {
      jdbc.update("UPDATE hr.training_session SET status = 'DONE', completed_by = ? WHERE id = ? AND status = "
          + "'PLANNED'",
          support.me(), sessionId);
      jdbc.update("UPDATE hr.training_need SET status = 'DONE' WHERE id IN (SELECT need_id FROM hr.training_enrolment "
          + "WHERE session_id = ? AND attended)", sessionId);
      if (s.get("skill_id") != null) {
        for (UUID trainee : jdbc.queryForList("SELECT employee_id FROM hr.training_enrolment WHERE session_id = ? AND "
            + "attended", UUID.class, sessionId)) {
          int level = jdbc.queryForList("SELECT ps.required_level FROM hr.employee e JOIN hr.position_skill ps ON "
              + "ps.position_id = e.position_id WHERE e.id = ? AND ps.skill_id = ?", Integer.class, trainee,
              s.get("skill_id")).stream().findFirst().orElse(1);
          jdbc.update("INSERT INTO hr.employee_skill (employee_id, skill_id, level, obtained_on, expires_on) SELECT ?, "
              + "id, ?, current_date, CASE WHEN validity_months IS NULL THEN NULL ELSE current_date + make_interval("
              + "months => validity_months) END FROM hr.skill WHERE id = ? ON CONFLICT (employee_id, skill_id) DO "
              + "UPDATE "
              + "SET level = greatest(hr.employee_skill.level, EXCLUDED.level), obtained_on = EXCLUDED.obtained_on, "
              + "expires_on = EXCLUDED.expires_on", trainee, level, s.get("skill_id"));
        }
      }
    }
    return session(sessionId);
  }

  /** Cold evaluation (a few months after the session). */
  public Map<String, Object> coldEvaluation(UUID sessionId, UUID employeeId, int score) {
    access.require("hr:training:update");
    jdbc.update("UPDATE hr.training_enrolment SET cold_score = ? WHERE session_id = ? AND employee_id = ? AND attended",
        score, sessionId, employeeId);
    return session(sessionId);
  }

  /**
   * Payment of the training provider (PCI 3): signed attendance sheet attached, every trainee marked, within the annual
   * training budget, validated by another user than the organiser.
   */
  public Map<String, Object> validatePayment(UUID sessionId) {
    access.require("hr:training:validate");
    Map<String, Object> s = support.lock("training_session", sessionId);
    HrSupport.requireStatus(s, "DONE");
    sod.assertDistinct("HR_TRAINING_PAYMENT", (String) s.get("created_by"), support.me());
    UUID company = (UUID) s.get("company_id");
    rules.enforce("HR_ATTENDANCE_REQUIRED", company, !documents.hasDocument("TrainingSession", sessionId.toString(),
        "ATTENDANCE_SHEET"), s.get("number"));
    BigDecimal budget = new BigDecimal(parameters.string("hr.training-budget", company, "0"));
    BigDecimal spent = jdbc.queryForObject("SELECT coalesce(sum(cost), 0) FROM hr.training_session WHERE company_id "
        + "= ? "
        + "AND status = 'PAID' AND extract(year FROM start_date) = ?", BigDecimal.class, company,
        ((java.sql.Date) s.get("start_date")).toLocalDate().getYear());
    BigDecimal after = spent.add((BigDecimal) s.get("cost"));
    rules.enforce("HR_TRAINING_BUDGET", company, budget.signum() > 0 && after.compareTo(budget) > 0, s.get("number"),
        after.toPlainString(), budget.toPlainString());
    jdbc.update("UPDATE hr.training_session SET status = 'PAID', payment_validated_by = ?, payment_validated_at = "
        + "now() "
        + "WHERE id = ?", support.me(), sessionId);
    audit.record("hr", "TrainingSession", (String) s.get("number"), "PAYMENT", Map.of("status", "DONE"),
        Map.of("status", "PAID", "cost", String.valueOf(s.get("cost"))), null, company);
    return session(sessionId);
  }

  public Map<String, Object> attachToSession(UUID sessionId, String docType, String title, String filename,
      String contentType, byte[] content) {
    access.require("hr:training:update");
    Map<String, Object> s = support.row("training_session", sessionId);
    documents.attach((UUID) s.get("company_id"), "TrainingSession", sessionId.toString(), docType, title, filename,
        contentType, content);
    return session(sessionId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> session(UUID sessionId) {
    access.require("hr:training:read");
    Map<String, Object> s = new LinkedHashMap<>(support.row("training_session", sessionId));
    s.put("trainees", jdbc.queryForList("SELECT t.*, e.matricule, e.first_name, e.last_name FROM "
        + "hr.training_enrolment t JOIN hr.employee e ON e.id = t.employee_id WHERE t.session_id = ? ORDER BY "
        + "e.last_name", sessionId));
    s.put("documents", documents.list("TrainingSession", sessionId.toString()));
    return s;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> training(UUID companyId) {
    access.require("hr:training:read");
    Map<String, Object> t = new LinkedHashMap<>();
    t.put("needs", jdbc.queryForList("SELECT n.*, e.matricule, e.first_name, e.last_name, s.code AS skill_code FROM "
        + "hr.training_need n JOIN hr.employee e ON e.id = n.employee_id LEFT JOIN hr.skill s ON s.id = n.skill_id "
        + "WHERE n.company_id = ? AND n.status <> 'DONE' ORDER BY n.created_at", companyId));
    t.put("sessions", jdbc.queryForList("SELECT * FROM hr.training_session WHERE company_id = ? ORDER BY start_date "
        + "DESC", companyId));
    return t;
  }

  // ------------------------------------------------------------------ appraisals (PCI 4)

  public UUID openCampaign(UUID companyId, int year) {
    access.require("hr:evaluation:admin");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO hr.evaluation_campaign (id, company_id, year, created_by, created_at) VALUES (?, ?, ?, ?, "
        + "now())", id, companyId, year, support.me());
    return id;
  }

  /** Appraisal by the manager of the employee's unit (or HR): score 1-5 and proposed monthly raise. */
  public Map<String, Object> evaluate(UUID campaignId, UUID employeeId, int score, String comment,
      BigDecimal proposedRaise) {
    Map<String, Object> c = support.row("evaluation_campaign", campaignId);
    HrSupport.requireStatus(c, "OPEN");
    Map<String, Object> e = support.row("employee", employeeId);
    String manager = jdbc.queryForObject("SELECT manager_username FROM hr.org_unit WHERE id = ?", String.class,
        e.get("org_unit_id"));
    if (!support.me().equals(manager)) {
      access.require("hr:evaluation:create");
    }
    jdbc.update("INSERT INTO hr.evaluation (id, campaign_id, employee_id, evaluator, score, comment, proposed_raise, "
        + "evaluated_at) VALUES (?, ?, ?, ?, ?, ?, ?, now()) ON CONFLICT (campaign_id, employee_id) DO UPDATE SET "
        + "score "
        + "= EXCLUDED.score, comment = EXCLUDED.comment, proposed_raise = EXCLUDED.proposed_raise, evaluator = "
        + "EXCLUDED.evaluator, calibrated_score = NULL", UUID.randomUUID(), campaignId, employeeId, support.me(), score,
        comment, proposedRaise == null ? BigDecimal.ZERO : proposedRaise);
    return campaign(campaignId);
  }

  /** Calibration review by HR (PCI 4): the final score of each appraisal. */
  public Map<String, Object> calibrate(UUID campaignId, Map<UUID, Integer> scores) {
    access.require("hr:evaluation:validate");
    Map<String, Object> c = support.lock("evaluation_campaign", campaignId);
    HrSupport.requireStatus(c, "OPEN");
    scores.forEach((employee, score) -> jdbc.update("UPDATE hr.evaluation SET calibrated_score = ? WHERE campaign_id = "
        + "? AND employee_id = ?", score, campaignId, employee));
    Long pending = jdbc.queryForObject("SELECT count(*) FROM hr.evaluation WHERE campaign_id = ? AND calibrated_score "
        + "IS NULL", Long.class, campaignId);
    rules.enforce("HR_CALIBRATION_REQUIRED", (UUID) c.get("company_id"), pending > 0, c.get("year"), pending);
    jdbc.update("UPDATE hr.evaluation_campaign SET status = 'CALIBRATED', calibrated_by = ? WHERE id = ?", support.me(),
        campaignId);
    return campaign(campaignId);
  }

  /**
   * Raise envelope validated by HR / Direction outside the evaluators (PCI 4); the proposed raises must fit in it; the
   * raises are then applied with their career history.
   */
  public Map<String, Object> validateEnvelope(UUID campaignId, BigDecimal envelope) {
    access.require("hr:evaluation:admin");
    Map<String, Object> c = support.lock("evaluation_campaign", campaignId);
    HrSupport.requireStatus(c, "CALIBRATED");
    for (String evaluator : jdbc.queryForList("SELECT DISTINCT evaluator FROM hr.evaluation WHERE campaign_id = ?",
        String.class, campaignId)) {
      sod.assertDistinct("HR_EVALUATION", evaluator, support.me());
    }
    UUID company = (UUID) c.get("company_id");
    BigDecimal total = jdbc.queryForObject("SELECT coalesce(sum(proposed_raise), 0) FROM hr.evaluation WHERE "
        + "campaign_id = ?", BigDecimal.class, campaignId);
    rules.enforce("HR_RAISE_ENVELOPE", company, total.compareTo(envelope) > 0, c.get("year"), total.toPlainString(),
        envelope.toPlainString());
    for (Map<String, Object> ev : jdbc.queryForList("SELECT * FROM hr.evaluation WHERE campaign_id = ? AND "
        + "proposed_raise > 0", campaignId)) {
      Map<String, Object> e = support.row("employee", (UUID) ev.get("employee_id"));
      BigDecimal before = (BigDecimal) e.get("base_salary");
      BigDecimal after = before.add((BigDecimal) ev.get("proposed_raise"));
      jdbc.update("UPDATE hr.employee SET base_salary = ?, version = version + 1 WHERE id = ?", after, e.get("id"));
      jdbc.update("INSERT INTO hr.employee_event (id, employee_id, kind, effective_date, before_value, after_value, "
          + "comment, recorded_by, recorded_at) VALUES (?, ?, 'SALARY_CHANGE', ?, ?, ?, ?, ?, "
          + "now())", UUID.randomUUID(),
          e.get("id"), LocalDate.now(), before.toPlainString(), after.toPlainString(), "Campagne " + c.get("year"),
          support.me());
    }
    jdbc.update("UPDATE hr.evaluation_campaign SET status = 'CLOSED', raise_envelope = ?, envelope_validated_by = ? "
        + "WHERE id = ?", envelope, support.me(), campaignId);
    audit.record("hr", "EvaluationCampaign", String.valueOf(c.get("year")), "ENVELOPE", null, Map.of("envelope",
        envelope.toPlainString(), "raises", total.toPlainString()), null, company);
    return campaign(campaignId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> campaign(UUID campaignId) {
    Map<String, Object> c = new LinkedHashMap<>(support.row("evaluation_campaign", campaignId));
    c.put("evaluations", jdbc.queryForList("SELECT v.*, e.matricule, e.first_name, e.last_name FROM hr.evaluation v "
        + "JOIN hr.employee e ON e.id = v.employee_id WHERE v.campaign_id = ? ORDER BY e.last_name", campaignId));
    c.put("distribution", jdbc.queryForList("SELECT coalesce(calibrated_score, score) AS score, count(*) AS n FROM "
        + "hr.evaluation WHERE campaign_id = ? GROUP BY 1 ORDER BY 1", campaignId));
    return c;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> campaigns(UUID companyId) {
    access.require("hr:evaluation:read");
    return jdbc.queryForList("SELECT * FROM hr.evaluation_campaign WHERE company_id = ? ORDER BY year DESC", companyId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> getCampaign(UUID campaignId) {
    access.require("hr:evaluation:read");
    return campaign(campaignId);
  }
}
