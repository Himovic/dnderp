package dz.dnd.erp.consolidation.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consolidation from the members' ledgers (accounts mapped to the group chart): conversion (closing
 * rate for balance-sheet classes 1-5, average rate for income classes 6-7, difference on the
 * translation account), full or proportional integration, minority interests, intercompany
 * eliminations on the parameterised account prefixes with a mismatch control. Each run is stored.
 */
@Service
@Transactional
public class ConsolidationService {

  /** One consolidated line. */
  public record Line(String groupAccount, UUID companyId, String kind, BigDecimal amountLocal, BigDecimal rate,
      BigDecimal amountGroup) {
  }

  private static final LocalDate ORIGIN = LocalDate.of(1900, 1, 1);
  private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

  private final JdbcTemplate jdbc;
  private final Ledger ledger;
  private final AccessControl access;
  private final ControlRules rules;
  private final Parameters parameters;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  ConsolidationService(JdbcTemplate jdbc, Ledger ledger, AccessControl access, ControlRules rules,
      Parameters parameters, AuditTrail audit, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.ledger = ledger;
    this.access = access;
    this.rules = rules;
    this.parameters = parameters;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.require().username();
  }

  // ------------------------------------------------------------------ perimeter

  public UUID createPerimeter(String code, String label, String currency) {
    access.require("consolidation:perimeter:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO consolidation.perimeter (id, code, label, presentation_currency, created_by, created_at) "
        + "VALUES (?, ?, ?, ?, ?, ?)", id, code, label, currency == null ? "EUR" : currency, me(),
        Timestamp.from(Instant.now()));
    audit.record("consolidation", "Perimeter", code, "CREATE", null, Map.of("currency", String.valueOf(currency)));
    return id;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> perimeters() {
    access.require("consolidation:perimeter:read");
    return jdbc.queryForList("SELECT p.id, p.code, p.label, p.presentation_currency, (SELECT count(*) FROM "
        + "consolidation.perimeter_member m WHERE m.perimeter_id = p.id) AS members FROM consolidation.perimeter p "
        + "ORDER BY p.code");
  }

  public void saveMember(UUID perimeterId, UUID companyId, String method, BigDecimal ownershipPct, String currency) {
    access.require("consolidation:perimeter:update");
    jdbc.update("""
        INSERT INTO consolidation.perimeter_member (perimeter_id, company_id, method, ownership_pct,
          functional_currency) VALUES (?, ?, ?, ?, ?)
        ON CONFLICT (perimeter_id, company_id) DO UPDATE SET method = EXCLUDED.method,
          ownership_pct = EXCLUDED.ownership_pct, functional_currency = EXCLUDED.functional_currency
        """, perimeterId, companyId, method, ownershipPct, currency == null ? "DZD" : currency);
    audit.record("consolidation", "PerimeterMember", perimeterId + "/" + companyId, "SAVE", null,
        Map.of("method", method, "ownership", ownershipPct.toPlainString()), null, companyId);
  }

  public void mapIntercompanyPartner(UUID perimeterId, UUID companyId, UUID partnerId, UUID counterpartCompanyId) {
    access.require("consolidation:perimeter:update");
    jdbc.update("INSERT INTO consolidation.ic_partner (perimeter_id, company_id, partner_id, counterpart_company_id) "
        + "VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING", perimeterId, companyId, partnerId, counterpartCompanyId);
  }

  public void addEliminationRule(UUID perimeterId, String accountPrefix, String label) {
    access.require("consolidation:perimeter:update");
    jdbc.update("INSERT INTO consolidation.elimination_rule (perimeter_id, account_prefix, label) VALUES (?, ?, ?) "
        + "ON CONFLICT (perimeter_id, account_prefix) DO UPDATE SET label = EXCLUDED.label", perimeterId,
        accountPrefix, label);
  }

  // ------------------------------------------------------------------ run

  /** Runs a consolidation for the period and stores it. */
  public Map<String, Object> run(UUID perimeterId, LocalDate from, LocalDate to) {
    access.require("consolidation:run:create");
    Map<String, Object> perimeter = jdbc.queryForList("SELECT * FROM consolidation.perimeter WHERE id = ?",
        perimeterId).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Perimeter", perimeterId));
    String currency = (String) perimeter.get("presentation_currency");
    List<String> prefixes = jdbc.queryForList("SELECT account_prefix FROM consolidation.elimination_rule WHERE "
        + "perimeter_id = ?", String.class, perimeterId);
    String translationAccount = parameters.string("consolidation.translation-account", null, "CTA");
    String minorityAccount = parameters.string("consolidation.minority-account", null, "MINORITY");
    String minorityOffset = parameters.string("consolidation.minority-offset-account", null, "MINORITY_SHARE");

    List<Line> lines = new ArrayList<>();
    BigDecimal icTotal = BigDecimal.ZERO;
    for (Map<String, Object> m : jdbc.queryForList("SELECT * FROM consolidation.perimeter_member WHERE "
        + "perimeter_id = ? AND method <> 'EXCLUDED' ORDER BY company_id", perimeterId)) {
      UUID company = (UUID) m.get("company_id");
      String local = (String) m.get("functional_currency");
      BigDecimal share = "PROPORTIONAL".equals(m.get("method"))
          ? ((BigDecimal) m.get("ownership_pct")).divide(HUNDRED, 6, RoundingMode.HALF_UP) : BigDecimal.ONE;
      BigDecimal closing = rate(local, currency, to, "CLOSING");
      BigDecimal average = rate(local, currency, to, "AVERAGE");

      BigDecimal companyTotal = BigDecimal.ZERO;
      BigDecimal equityAndResult = BigDecimal.ZERO;
      for (Ledger.AccountBalance b : balances(company, from, to)) {
        BigDecimal amount = b.balance().multiply(share).setScale(2, RoundingMode.HALF_UP);
        BigDecimal r = b.accountClass() >= 6 ? average : closing;
        BigDecimal converted = amount.multiply(r).setScale(2, RoundingMode.HALF_UP);
        lines.add(new Line(b.groupAccount(), company, "AGGREGATED", amount, r, converted));
        companyTotal = companyTotal.add(converted);
        if (b.accountClass() == 1 || b.accountClass() >= 6) {
          equityAndResult = equityAndResult.add(converted);
        }
      }
      if (companyTotal.signum() != 0) {
        lines.add(new Line(translationAccount, company, "TRANSLATION", BigDecimal.ZERO, null, companyTotal.negate()));
      }
      BigDecimal ownership = ((BigDecimal) m.get("ownership_pct")).divide(HUNDRED, 6, RoundingMode.HALF_UP);
      if ("FULL".equals(m.get("method")) && ownership.compareTo(BigDecimal.ONE) < 0) {
        BigDecimal minority = equityAndResult.multiply(BigDecimal.ONE.subtract(ownership))
            .setScale(2, RoundingMode.HALF_UP);
        lines.add(new Line(minorityAccount, company, "MINORITY", BigDecimal.ZERO, null, minority));
        lines.add(new Line(minorityOffset, company, "MINORITY", BigDecimal.ZERO, null, minority.negate()));
      }

      Set<UUID> icPartners = new HashSet<>(jdbc.queryForList("SELECT partner_id FROM consolidation.ic_partner WHERE "
          + "perimeter_id = ? AND company_id = ?", UUID.class, perimeterId, company));
      for (Ledger.AccountBalance b : intercompany(company, icPartners, from, to)) {
        if (prefixes.stream().noneMatch(b.account()::startsWith)) {
          continue;
        }
        BigDecimal amount = b.balance().multiply(share).setScale(2, RoundingMode.HALF_UP);
        BigDecimal r = b.accountClass() >= 6 ? average : closing;
        BigDecimal converted = amount.multiply(r).setScale(2, RoundingMode.HALF_UP);
        lines.add(new Line(b.groupAccount(), company, "ELIMINATION", amount.negate(), r, converted.negate()));
        icTotal = icTotal.add(converted);
      }
    }
    // Reciprocal intercompany balances cancel out; what remains is a mismatch to investigate.
    if (icTotal.signum() != 0) {
      lines.add(new Line(translationAccount, null, "ELIMINATION", BigDecimal.ZERO, null, icTotal));
    }
    ControlRules.Outcome icControl = rules.enforceMax("CONSO_IC_MISMATCH", null, icTotal.abs(),
        icTotal.toPlainString());

    BigDecimal total = lines.stream().map(Line::amountGroup).reduce(BigDecimal.ZERO, BigDecimal::add);
    UUID runId = UUID.randomUUID();
    jdbc.update("INSERT INTO consolidation.consolidation_run (id, perimeter_id, period_from, period_to, currency, "
        + "ic_mismatch, balanced, run_by, run_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", runId, perimeterId, from, to,
        currency, icTotal, total.signum() == 0, me(), Timestamp.from(Instant.now()));
    for (Line l : lines) {
      jdbc.update("INSERT INTO consolidation.consolidation_line (run_id, group_account, company_id, kind, "
          + "amount_local, rate, amount_group) VALUES (?, ?, ?, ?, ?, ?, ?)", runId, l.groupAccount(), l.companyId(),
          l.kind(), l.amountLocal(), l.rate(), l.amountGroup());
    }
    audit.record("consolidation", "ConsolidationRun", runId.toString(), "RUN", null,
        Map.of("perimeter", perimeter.get("code"), "to", to.toString(), "lines", lines.size(),
            "icMismatch", icTotal.toPlainString()));
    Map<String, Object> result = summary(runId);
    result.put("icWarning", icControl.warning());
    return result;
  }

  private List<Ledger.AccountBalance> balances(UUID company, LocalDate from, LocalDate to) {
    List<Ledger.AccountBalance> out = new ArrayList<>();
    ledger.accountBalances(company, ORIGIN, to).stream().filter(b -> b.accountClass() <= 5).forEach(out::add);
    ledger.accountBalances(company, from, to).stream().filter(b -> b.accountClass() >= 6 && b.accountClass() <= 7)
        .forEach(out::add);
    return out;
  }

  private List<Ledger.AccountBalance> intercompany(UUID company, Set<UUID> partners, LocalDate from, LocalDate to) {
    List<Ledger.AccountBalance> out = new ArrayList<>();
    ledger.intercompanyBalances(company, partners, ORIGIN, to).stream().filter(b -> b.accountClass() <= 5)
        .forEach(out::add);
    ledger.intercompanyBalances(company, partners, from, to).stream()
        .filter(b -> b.accountClass() >= 6 && b.accountClass() <= 7).forEach(out::add);
    return out;
  }

  /** Conversion factor from the functional to the presentation currency (both through DZD rates). */
  private BigDecimal rate(String from, String to, LocalDate date, String type) {
    if (from.equals(to)) {
      return BigDecimal.ONE;
    }
    return ledger.exchangeRate(from, date, type).divide(ledger.exchangeRate(to, date, type), 8, RoundingMode.HALF_UP);
  }

  // ------------------------------------------------------------------ results

  /** Consolidated trial balance by group account with the breakdown by kind. */
  @Transactional(readOnly = true)
  public Map<String, Object> summary(UUID runId) {
    access.require("consolidation:run:read");
    Map<String, Object> run = new LinkedHashMap<>(jdbc.queryForMap("SELECT * FROM consolidation.consolidation_run "
        + "WHERE id = ?", runId));
    TreeMap<String, Map<String, BigDecimal>> byAccount = new TreeMap<>();
    jdbc.query("SELECT group_account, kind, sum(amount_group) FROM consolidation.consolidation_line WHERE run_id = ? "
        + "GROUP BY group_account, kind", rs -> {
          Map<String, BigDecimal> row = byAccount.computeIfAbsent(rs.getString(1), k -> new LinkedHashMap<>(Map.of(
              "AGGREGATED", BigDecimal.ZERO, "ELIMINATION", BigDecimal.ZERO, "TRANSLATION", BigDecimal.ZERO,
              "MINORITY", BigDecimal.ZERO, "TOTAL", BigDecimal.ZERO)));
          row.merge(rs.getString(2), rs.getBigDecimal(3), BigDecimal::add);
          row.merge("TOTAL", rs.getBigDecimal(3), BigDecimal::add);
        }, runId);
    run.put("accounts", byAccount);
    return run;
  }

  /** CSV export of a run (group account; aggregated; eliminations; translation; minority; total). */
  @Transactional(readOnly = true)
  public byte[] export(UUID runId) {
    @SuppressWarnings("unchecked")
    Map<String, Map<String, BigDecimal>> accounts = (Map<String, Map<String, BigDecimal>>) summary(runId)
        .get("accounts");
    StringBuilder csv = new StringBuilder("compte_groupe;agrege;eliminations;conversion;minoritaires;total\n");
    accounts.forEach((account, v) -> csv.append(account).append(';').append(v.get("AGGREGATED")).append(';')
        .append(v.get("ELIMINATION")).append(';').append(v.get("TRANSLATION")).append(';').append(v.get("MINORITY"))
        .append(';').append(v.get("TOTAL")).append('\n'));
    return csv.toString().getBytes(StandardCharsets.UTF_8);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> runs(UUID perimeterId) {
    access.require("consolidation:run:read");
    return jdbc.queryForList("SELECT * FROM consolidation.consolidation_run WHERE perimeter_id = ? "
        + "ORDER BY run_at DESC",
        perimeterId);
  }
}
