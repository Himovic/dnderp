package dz.dnd.erp.finance.internal.report;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Financial reports with drill-down to the entry: trial balances (general and auxiliary), general
 * ledger, journals, aged balance, SCF balance sheet and income statement, cash-flow summary.
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

  /** Trial balance line. */
  public record BalanceLine(String account, String label, BigDecimal debit, BigDecimal credit, BigDecimal balance) {
  }

  /** General ledger line (with running balance and entry id for drill-down). */
  public record LedgerLine(UUID entryId, String entryNumber, LocalDate date, String journal, String description,
      UUID partnerId, BigDecimal debit, BigDecimal credit, BigDecimal runningBalance, String lettering) {
  }

  /** Aged balance line per partner. */
  public record AgedLine(UUID partnerId, String partnerName, Map<String, BigDecimal> buckets, BigDecimal total) {
  }

  /** Statement line (balance sheet / income statement). */
  public record StatementLine(String code, String label, BigDecimal amount, boolean total) {
  }

  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final Parameters parameters;
  private final dz.dnd.erp.masterdata.PartnerDirectory partners;

  ReportService(JdbcTemplate jdbc, AccessControl access, Parameters parameters,
      dz.dnd.erp.masterdata.PartnerDirectory partners) {
    this.jdbc = jdbc;
    this.access = access;
    this.parameters = parameters;
    this.partners = partners;
  }

  public List<BalanceLine> trialBalance(UUID companyId, LocalDate from, LocalDate to, String prefix) {
    access.require("finance:report:read");
    return jdbc.query("""
        SELECT a.number, a.label_fr, coalesce(sum(l.debit), 0) AS d, coalesce(sum(l.credit), 0) AS c
        FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
          JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND e.entry_date BETWEEN ? AND ? AND a.number LIKE ?
        GROUP BY a.number, a.label_fr ORDER BY a.number
        """, (rs, i) -> new BalanceLine(rs.getString(1), rs.getString(2), rs.getBigDecimal(3), rs.getBigDecimal(4),
            rs.getBigDecimal(3).subtract(rs.getBigDecimal(4))), companyId, from, to,
        (prefix == null ? "" : prefix) + "%");
  }

  /** Auxiliary balance: per partner on CUSTOMER / SUPPLIER / EMPLOYEE accounts. */
  public List<BalanceLine> auxiliaryBalance(UUID companyId, String auxiliary, LocalDate to) {
    access.require("finance:report:read");
    return jdbc.query("""
        SELECT l.partner_id, coalesce(sum(l.debit), 0) AS d, coalesce(sum(l.credit), 0) AS c
        FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
          JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND a.auxiliary = ? AND e.entry_date <= ?
        GROUP BY l.partner_id
        """, (rs, i) -> {
          UUID partner = rs.getObject(1, UUID.class);
          var view = partner == null ? null : partners.find(partner).orElse(null);
          return new BalanceLine(view == null ? "?" : view.code(), view == null ? "?" : view.legalName(),
              rs.getBigDecimal(2), rs.getBigDecimal(3), rs.getBigDecimal(2).subtract(rs.getBigDecimal(3)));
        }, companyId, auxiliary, to).stream().sorted(java.util.Comparator.comparing(BalanceLine::account)).toList();
  }

  public List<LedgerLine> generalLedger(UUID companyId, String account, LocalDate from, LocalDate to) {
    access.require("finance:report:read");
    BigDecimal opening = jdbc.queryForObject("""
        SELECT coalesce(sum(l.debit - l.credit), 0) FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
          JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND a.number = ? AND e.entry_date < ?
        """, BigDecimal.class, companyId, account, from);
    BigDecimal[] running = {opening};
    List<LedgerLine> out = new ArrayList<>();
    out.add(new LedgerLine(null, null, from, null, "Solde d'ouverture", null, BigDecimal.ZERO, BigDecimal.ZERO,
        opening, null));
    jdbc.query("""
        SELECT e.id, e.number, e.entry_date, j.code, coalesce(l.description, e.description) AS d, l.partner_id,
               l.debit, l.credit, l.lettering_code
        FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
          JOIN finance.account a ON a.id = l.account_id JOIN finance.journal j ON j.id = e.journal_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND a.number = ? AND e.entry_date BETWEEN ? AND ?
        ORDER BY e.entry_date, e.number, l.line_no
        """, rs -> {
          running[0] = running[0].add(rs.getBigDecimal("debit")).subtract(rs.getBigDecimal("credit"));
          out.add(new LedgerLine(rs.getObject("id", UUID.class), rs.getString("number"),
              rs.getObject("entry_date", LocalDate.class), rs.getString("code"), rs.getString("d"),
              rs.getObject("partner_id", UUID.class), rs.getBigDecimal("debit"), rs.getBigDecimal("credit"),
              running[0], rs.getString("lettering_code")));
        }, companyId, account, from, to);
    return out;
  }

  public List<Map<String, Object>> journal(UUID companyId, String journalCode, LocalDate from, LocalDate to) {
    access.require("finance:report:read");
    return jdbc.queryForList("""
        SELECT e.id AS entry_id, e.number, e.entry_date, e.reference, e.description, a.number AS account,
               l.debit, l.credit
        FROM finance.entry e JOIN finance.journal j ON j.id = e.journal_id
          JOIN finance.entry_line l ON l.entry_id = e.id JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND j.code = ? AND e.status = 'VALIDATED' AND e.entry_date BETWEEN ? AND ?
        ORDER BY e.number, l.line_no
        """, companyId, journalCode, from, to);
  }

  /** Aged balance of open items by due date; buckets are parameterised (finance.aging.buckets). */
  public List<AgedLine> agedBalance(UUID companyId, String auxiliary, LocalDate asOf) {
    access.require("finance:report:read");
    int[] limits = Arrays.stream(parameters.string("finance.aging.buckets", companyId, "30,60,90,120").split(","))
        .map(String::trim).mapToInt(Integer::parseInt).toArray();
    Map<UUID, AgedLine> lines = new LinkedHashMap<>();
    jdbc.query("""
        SELECT l.partner_id, coalesce(l.due_date, e.entry_date) AS due, l.debit - l.credit AS amount
        FROM finance.entry_line l JOIN finance.entry e ON e.id = l.entry_id
          JOIN finance.account a ON a.id = l.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND a.auxiliary = ?
          AND (l.lettering_code IS NULL OR l.lettered_at >= ?) AND e.entry_date <= ?
        ORDER BY l.partner_id
        """, rs -> {
          UUID partner = rs.getObject("partner_id", UUID.class);
          long overdue = ChronoUnit.DAYS.between(rs.getObject("due", LocalDate.class), asOf);
          String bucket = bucket(overdue, limits);
          AgedLine line = lines.computeIfAbsent(partner, p -> {
            Map<String, BigDecimal> b = new LinkedHashMap<>();
            b.put("NOT_DUE", BigDecimal.ZERO);
            int previous = 0;
            for (int limit : limits) {
              b.put(previous + "-" + limit, BigDecimal.ZERO);
              previous = limit;
            }
            b.put(">" + previous, BigDecimal.ZERO);
            String name = p == null ? "?" : partners.find(p).map(v -> v.legalName()).orElse("?");
            return new AgedLine(p, name, b, BigDecimal.ZERO);
          });
          BigDecimal amount = rs.getBigDecimal("amount");
          line.buckets().merge(bucket, amount, BigDecimal::add);
          lines.put(partner, new AgedLine(partner, line.partnerName(), line.buckets(), line.total().add(amount)));
        }, companyId, auxiliary, java.sql.Timestamp.from(asOf.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant()), asOf);
    // items lettered after the date are still open at that date: the aged balance of a past date is reproducible
    return new ArrayList<>(lines.values());
  }

  static String bucket(long overdueDays, int[] limits) {
    if (overdueDays <= 0) {
      return "NOT_DUE";
    }
    int previous = 0;
    for (int limit : limits) {
      if (overdueDays <= limit) {
        return previous + "-" + limit;
      }
      previous = limit;
    }
    return ">" + previous;
  }

  /** SCF statements from the parameterised layout (report_line). */
  public List<StatementLine> statement(UUID companyId, String report, LocalDate from, LocalDate to) {
    access.require("finance:report:read");
    boolean balanceSheet = report.startsWith("BALANCE");
    LocalDate start = balanceSheet ? LocalDate.of(1900, 1, 1) : from;
    List<StatementLine> out = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    for (Map<String, Object> line : jdbc.queryForList("SELECT code, label, account_prefixes, sign, is_total "
        + "FROM finance.report_line WHERE report = ? ORDER BY line_order", report)) {
      if (Boolean.TRUE.equals(line.get("is_total"))) {
        out.add(new StatementLine((String) line.get("code"), (String) line.get("label"), total, true));
        continue;
      }
      BigDecimal amount = BigDecimal.ZERO;
      for (String prefix : ((String) line.get("account_prefixes")).split(",")) {
        if (!prefix.isBlank()) {
          amount = amount.add(jdbc.queryForObject("""
              SELECT coalesce(sum(l.debit - l.credit), 0) FROM finance.entry_line l
                JOIN finance.entry e ON e.id = l.entry_id JOIN finance.account a ON a.id = l.account_id
              WHERE e.company_id = ? AND e.status = 'VALIDATED' AND a.number LIKE ? AND e.entry_date BETWEEN ? AND ?
              """, BigDecimal.class, companyId, prefix.trim() + "%", start, to));
        }
      }
      amount = amount.multiply(BigDecimal.valueOf(((Number) line.get("sign")).intValue()));
      total = total.add(amount);
      out.add(new StatementLine((String) line.get("code"), (String) line.get("label"), amount, false));
    }
    return out;
  }

  /** Cash-flow summary: movements of treasury accounts (class 5) by counterpart class. */
  public List<Map<String, Object>> cashFlow(UUID companyId, LocalDate from, LocalDate to) {
    access.require("finance:report:read");
    return jdbc.queryForList("""
        SELECT left(oa.number, 1) AS counterpart_class, sum(cl.debit - cl.credit) AS cash_movement
        FROM finance.entry_line cl JOIN finance.account ca ON ca.id = cl.account_id
          JOIN finance.entry e ON e.id = cl.entry_id
          JOIN finance.entry_line ol ON ol.entry_id = e.id AND ol.id <> cl.id
          JOIN finance.account oa ON oa.id = ol.account_id
        WHERE e.company_id = ? AND e.status = 'VALIDATED' AND ca.account_class = 5 AND oa.account_class <> 5
          AND e.entry_date BETWEEN ? AND ?
        GROUP BY left(oa.number, 1) ORDER BY 1
        """, companyId, from, to);
  }
}
