package dz.dnd.erp.budget.internal;

import dz.dnd.erp.budget.BudgetControl;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Budget versions and lines, approval with segregation of duties, budget control on commitments and
 * overrun requests, budget vs actual reporting.
 */
@Service
@Transactional
public class BudgetService implements BudgetControl {

  /** A budget amount for an account prefix and cost centre ({@code month} null = spread over 12 months). */
  public record LineCommand(String accountPrefix, String costCenter, Integer month, BigDecimal amount) {
  }

  private static final BigDecimal TWELVE = BigDecimal.valueOf(12);

  private final JdbcTemplate jdbc;
  private final Ledger ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final ControlRules rules;
  private final Parameters parameters;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  BudgetService(JdbcTemplate jdbc, Ledger ledger, AccessControl access, SegregationOfDuties sod, ControlRules rules,
      Parameters parameters, AuditTrail audit, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.rules = rules;
    this.parameters = parameters;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.require().username();
  }

  // ------------------------------------------------------------------ versions

  /** New version, empty or copied from another one with a percentage change (e.g. +5 % on last year). */
  public UUID createVersion(UUID companyId, int fiscalYear, String code, String label, UUID basedOn,
      BigDecimal percentChange) {
    access.require("budget:version:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO budget.budget_version (id, company_id, fiscal_year, code, label, based_on, prepared_by, "
        + "prepared_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, fiscalYear, code, label, basedOn, me(),
        Timestamp.from(Instant.now()));
    if (basedOn != null) {
      BigDecimal factor = BigDecimal.ONE.add((percentChange == null ? BigDecimal.ZERO : percentChange)
          .divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP));
      jdbc.update("INSERT INTO budget.budget_line (version_id, account_prefix, cost_center, month, amount) "
          + "SELECT ?, account_prefix, cost_center, month, round(amount * ?, 2) FROM budget.budget_line "
          + "WHERE version_id = ?", id, factor, basedOn);
    }
    audit.record("budget", "BudgetVersion", id.toString(), "CREATE", null, Map.of("year", fiscalYear, "code", code,
        "basedOn", String.valueOf(basedOn)), null, companyId);
    return id;
  }

  /** Saves lines of a draft version (upsert); an annual amount is spread evenly, the rest on December. */
  public void saveLines(UUID versionId, List<LineCommand> lines) {
    access.require("budget:version:update");
    Map<String, Object> v = lockVersion(versionId);
    if (!"DRAFT".equals(v.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "BUDGET_VERSION_NOT_DRAFT", v.get("code"));
    }
    for (LineCommand l : lines) {
      String cc = l.costCenter() == null ? "" : l.costCenter();
      if (l.month() != null) {
        upsert(versionId, l.accountPrefix(), cc, l.month(), l.amount());
        continue;
      }
      BigDecimal monthly = l.amount().divide(TWELVE, 2, RoundingMode.DOWN);
      for (int m = 1; m <= 12; m++) {
        upsert(versionId, l.accountPrefix(), cc, m, m == 12 ? l.amount().subtract(monthly.multiply(
            BigDecimal.valueOf(11))) : monthly);
      }
    }
    audit.record("budget", "BudgetVersion", versionId.toString(), "UPDATE_LINES", null, Map.of("lines", lines.size()),
        null, (UUID) v.get("company_id"));
  }

  private void upsert(UUID versionId, String prefix, String cc, int month, BigDecimal amount) {
    jdbc.update("INSERT INTO budget.budget_line (version_id, account_prefix, cost_center, month, amount) "
        + "VALUES (?, ?, ?, ?, ?) ON CONFLICT (version_id, account_prefix, cost_center, month) "
        + "DO UPDATE SET amount = EXCLUDED.amount", versionId, prefix, cc, month, amount);
  }

  public void submit(UUID versionId) {
    access.require("budget:version:update");
    Map<String, Object> v = lockVersion(versionId);
    if (!"DRAFT".equals(v.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "BUDGET_VERSION_NOT_DRAFT", v.get("code"));
    }
    jdbc.update("UPDATE budget.budget_version SET status = 'SUBMITTED', version = version + 1 WHERE id = ?",
        versionId);
    audit.record("budget", "BudgetVersion", versionId.toString(), "SUBMIT", Map.of("status", "DRAFT"),
        Map.of("status", "SUBMITTED"), null, (UUID) v.get("company_id"));
  }

  /** Approval by another user than the preparer; the version becomes the reference of the year. */
  public void approve(UUID versionId) {
    access.require("budget:version:validate");
    Map<String, Object> v = lockVersion(versionId);
    if (!"SUBMITTED".equals(v.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "BUDGET_VERSION_NOT_SUBMITTED", v.get("code"));
    }
    sod.assertDistinct("BUDGET_VALIDATION", (String) v.get("prepared_by"), me());
    jdbc.update("UPDATE budget.budget_version SET reference = FALSE, status = 'ARCHIVED', version = version + 1 "
        + "WHERE company_id = ? AND fiscal_year = ? AND reference", v.get("company_id"), v.get("fiscal_year"));
    jdbc.update("UPDATE budget.budget_version SET status = 'APPROVED', reference = TRUE, validated_by = ?, "
        + "validated_at = ?, version = version + 1 WHERE id = ?", me(), Timestamp.from(Instant.now()), versionId);
    audit.record("budget", "BudgetVersion", versionId.toString(), "APPROVE", Map.of("status", "SUBMITTED"),
        Map.of("status", "APPROVED", "reference", true), null, (UUID) v.get("company_id"));
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> versions(UUID companyId, int fiscalYear) {
    access.require("budget:version:read");
    return jdbc.queryForList("SELECT v.*, (SELECT coalesce(sum(amount), 0) FROM budget.budget_line l WHERE "
        + "l.version_id = v.id) AS total FROM budget.budget_version v WHERE company_id = ? AND fiscal_year = ? "
        + "ORDER BY prepared_at", companyId, fiscalYear);
  }

  // ------------------------------------------------------------------ control

  private record BudgetLine(String prefix, String costCenter, UUID versionId) {
  }

  /** Most specific reference line for the account: longest prefix, cost centre before the general line. */
  private BudgetLine line(UUID companyId, String account, String costCenter, int year) {
    List<Map<String, Object>> rows = jdbc.queryForList("""
        SELECT l.account_prefix, l.cost_center, v.id AS version_id
        FROM budget.budget_line l JOIN budget.budget_version v ON v.id = l.version_id
        WHERE v.company_id = ? AND v.fiscal_year = ? AND v.reference AND ? LIKE l.account_prefix || '%'
          AND l.cost_center IN (?, '')
        ORDER BY length(l.account_prefix) DESC, l.cost_center DESC LIMIT 1
        """, companyId, year, account, costCenter == null ? "" : costCenter);
    if (rows.isEmpty()) {
      return null;
    }
    Map<String, Object> r = rows.get(0);
    return new BudgetLine((String) r.get("account_prefix"), (String) r.get("cost_center"), (UUID) r.get("version_id"));
  }

  @Override
  @Transactional(readOnly = true)
  public Availability availability(UUID companyId, String account, String costCenter, LocalDate date) {
    BudgetLine line = line(companyId, account, costCenter, date.getYear());
    if (line == null) {
      return null;
    }
    int year = date.getYear();
    boolean ytd = "YTD".equals(parameters.string("budget.control.horizon", companyId, "YEAR"));
    int lastMonth = ytd ? date.getMonthValue() : 12;
    BigDecimal budget = jdbc.queryForObject("SELECT coalesce(sum(amount), 0) FROM budget.budget_line WHERE "
        + "version_id = ? AND account_prefix = ? AND cost_center = ? AND month <= ?", BigDecimal.class,
        line.versionId(), line.prefix(), line.costCenter(), lastMonth)
        .add(jdbc.queryForObject("SELECT coalesce(sum(amount), 0) FROM budget.budget_override WHERE company_id = ? "
            + "AND fiscal_year = ? AND account = ? AND cost_center = ? AND status = 'APPROVED'", BigDecimal.class,
            companyId, year, line.prefix(), line.costCenter()));
    LocalDate from = LocalDate.of(year, 1, 1);
    LocalDate to = ytd ? date.withDayOfMonth(date.lengthOfMonth()) : LocalDate.of(year, 12, 31);
    BigDecimal actual = line.costCenter().isEmpty() ? ledger.balance(companyId, line.prefix(), from, to)
        : ledger.analyticBalance(companyId, line.prefix(), "CC", line.costCenter(), from, to);
    BigDecimal committed = jdbc.queryForObject("""
        SELECT coalesce(sum(amount - consumed), 0) FROM budget.commitment WHERE company_id = ? AND status = 'OPEN'
          AND account LIKE ? || '%' AND (? = '' OR cost_center = ?) AND commitment_date BETWEEN ? AND ?
        """, BigDecimal.class, companyId, line.prefix(), line.costCenter(), line.costCenter(), from, to);
    return new Availability(line.prefix(), line.costCenter(), budget, actual, committed,
        budget.subtract(actual).subtract(committed));
  }

  @Override
  public CommitmentResult commit(CommitmentRequest r) {
    List<Map<String, Object>> existing = jdbc.queryForList("SELECT id FROM budget.commitment WHERE source_type = ? "
        + "AND source_id = ?", r.sourceType(), r.sourceId());
    if (!existing.isEmpty()) {
      return new CommitmentResult((UUID) existing.get(0).get("id"), false, null);
    }
    Availability before = availability(r.companyId(), r.account(), r.costCenter(), r.date());
    boolean exceeded = before == null
        ? parameters.bool("budget.control.require-line", r.companyId(), true)
        : before.available().compareTo(r.amount()) < 0;
    ControlRules.Outcome outcome = rules.enforce("BUDGET_EXCEEDED", r.companyId(), exceeded, r.account(),
        r.costCenter() == null ? "-" : r.costCenter(), r.amount().toPlainString(),
        before == null ? "0" : before.available().toPlainString());
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO budget.commitment (id, company_id, source_module, source_type, source_id, account, "
        + "cost_center, commitment_date, amount, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id,
        r.companyId(), r.sourceModule(), r.sourceType(), r.sourceId(), r.account(),
        r.costCenter() == null ? "" : r.costCenter(), r.date(), r.amount(), me(), Timestamp.from(Instant.now()));
    audit.record("budget", "Commitment", r.sourceType() + "/" + r.sourceId(), "COMMIT", null,
        Map.of("amount", r.amount().toPlainString(), "warning", outcome.warning()), null, r.companyId());
    return new CommitmentResult(id, outcome.warning(), before);
  }

  @Override
  public void consume(String sourceType, String sourceId, BigDecimal amount) {
    Map<String, Object> c = commitment(sourceType, sourceId);
    BigDecimal consumed = ((BigDecimal) c.get("consumed")).add(amount).min((BigDecimal) c.get("amount"));
    boolean closed = consumed.compareTo((BigDecimal) c.get("amount")) >= 0;
    jdbc.update("UPDATE budget.commitment SET consumed = ?, status = ? WHERE id = ?", consumed,
        closed ? "CLOSED" : "OPEN", c.get("id"));
    audit.record("budget", "Commitment", sourceType + "/" + sourceId, "CONSUME", null,
        Map.of("amount", amount.toPlainString()), null, (UUID) c.get("company_id"));
  }

  @Override
  public void cancel(String sourceType, String sourceId) {
    Map<String, Object> c = commitment(sourceType, sourceId);
    jdbc.update("UPDATE budget.commitment SET status = 'CANCELLED' WHERE id = ?", c.get("id"));
    audit.record("budget", "Commitment", sourceType + "/" + sourceId, "CANCEL", null, null, null,
        (UUID) c.get("company_id"));
  }

  private Map<String, Object> commitment(String sourceType, String sourceId) {
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM budget.commitment WHERE source_type = ? AND "
        + "source_id = ? FOR UPDATE", sourceType, sourceId);
    if (rows.isEmpty()) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Commitment", sourceType + "/" + sourceId);
    }
    return rows.get(0);
  }

  // ------------------------------------------------------------------ overruns

  public UUID requestOverride(UUID companyId, int fiscalYear, String accountPrefix, String costCenter,
      BigDecimal amount, String reason) {
    access.require("budget:override:create");
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO budget.budget_override (id, company_id, fiscal_year, account, cost_center, amount, "
        + "reason, "
        + "requested_by, requested_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, fiscalYear, accountPrefix,
        costCenter == null ? "" : costCenter, amount, reason, me(), Timestamp.from(Instant.now()));
    audit.record("budget", "BudgetOverride", id.toString(), "REQUEST", null, Map.of("amount", amount.toPlainString()),
        reason, companyId);
    return id;
  }

  public void decideOverride(UUID overrideId, boolean approved, String comment) {
    access.require("budget:override:validate");
    Map<String, Object> o = jdbc.queryForMap("SELECT * FROM budget.budget_override WHERE id = ? FOR UPDATE",
        overrideId);
    if (!"PENDING".equals(o.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "BUDGET_OVERRIDE_NOT_PENDING");
    }
    sod.assertDistinct("BUDGET_OVERRIDE", (String) o.get("requested_by"), me());
    jdbc.update("UPDATE budget.budget_override SET status = ?, decided_by = ?, decided_at = ? WHERE id = ?",
        approved ? "APPROVED" : "REJECTED", me(), Timestamp.from(Instant.now()), overrideId);
    audit.record("budget", "BudgetOverride", overrideId.toString(), approved ? "APPROVE" : "REJECT",
        Map.of("status", "PENDING"), Map.of("status", approved ? "APPROVED" : "REJECTED"), comment,
        (UUID) o.get("company_id"));
  }

  // ------------------------------------------------------------------ reporting

  /** Budget vs actual (and commitments) of the reference version, by line, cumulated to the month. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> budgetVsActual(UUID companyId, int fiscalYear, int toMonth) {
    access.require("budget:report:read");
    List<Map<String, Object>> out = new ArrayList<>();
    LocalDate from = LocalDate.of(fiscalYear, 1, 1);
    LocalDate to = LocalDate.of(fiscalYear, toMonth, 1).plusMonths(1).minusDays(1);
    for (Map<String, Object> l : jdbc.queryForList("""
        SELECT l.account_prefix, l.cost_center, sum(l.amount) FILTER (WHERE l.month <= ?) AS budget,
               sum(l.amount) AS annual
        FROM budget.budget_line l JOIN budget.budget_version v ON v.id = l.version_id
        WHERE v.company_id = ? AND v.fiscal_year = ? AND v.reference
        GROUP BY l.account_prefix, l.cost_center ORDER BY l.account_prefix, l.cost_center
        """, toMonth, companyId, fiscalYear)) {
      String prefix = (String) l.get("account_prefix");
      String cc = (String) l.get("cost_center");
      BigDecimal actual = cc.isEmpty() ? ledger.balance(companyId, prefix, from, to)
          : ledger.analyticBalance(companyId, prefix, "CC", cc, from, to);
      BigDecimal budget = (BigDecimal) l.get("budget");
      Map<String, Object> row = new LinkedHashMap<>(l);
      row.put("actual", actual);
      row.put("variance", budget.subtract(actual));
      row.put("consumption", budget.signum() == 0 ? null
          : actual.multiply(BigDecimal.valueOf(100)).divide(budget, 1, RoundingMode.HALF_UP));
      out.add(row);
    }
    return out;
  }

  private Map<String, Object> lockVersion(UUID id) {
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM budget.budget_version WHERE id = ? FOR UPDATE",
        id);
    if (rows.isEmpty()) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "BudgetVersion", id);
    }
    return rows.get(0);
  }
}
