package dz.dnd.erp.tax.internal;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.tax.TaxEngine;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Dated tax tables, computations and the monthly G50 preparatory statement. */
@Service
@Transactional
public class TaxService implements TaxEngine {

  private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

  private final JdbcTemplate jdbc;
  private final Ledger ledger;
  private final AccessControl access;
  private final AuditTrail audit;
  private final CurrentUserProvider users;
  private final ObjectMapper json = new ObjectMapper();

  TaxService(JdbcTemplate jdbc, Ledger ledger, AccessControl access, AuditTrail audit, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.ledger = ledger;
    this.access = access;
    this.audit = audit;
    this.users = users;
  }

  private Map<String, Object> rateRow(String code, LocalDate date) {
    List<Map<String, Object>> rows = jdbc.queryForList("""
        SELECT r.rate, r.brackets::text AS brackets, r.minimum, r.maximum, r.marginal, d.active
        FROM tax.tax_rate r JOIN tax.tax_definition d ON d.code = r.tax_code
        WHERE r.tax_code = ? AND r.valid_from <= ? ORDER BY r.valid_from DESC LIMIT 1
        """, code, date);
    if (rows.isEmpty()) {
      throw new BusinessException("TAX_RATE_MISSING", code, date);
    }
    if (!Boolean.TRUE.equals(rows.get(0).get("active"))) {
      throw new BusinessException("TAX_INACTIVE", code);
    }
    return rows.get(0);
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal rate(String taxCode, LocalDate date) {
    Object rate = rateRow(taxCode, date).get("rate");
    if (rate == null) {
      throw new BusinessException("TAX_NOT_FLAT", taxCode);
    }
    return (BigDecimal) rate;
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal compute(String taxCode, BigDecimal base, LocalDate date) {
    Map<String, Object> row = rateRow(taxCode, date);
    BigDecimal tax;
    if (row.get("brackets") == null) {
      tax = base.multiply((BigDecimal) row.get("rate")).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    } else {
      List<Map<String, BigDecimal>> brackets = parse((String) row.get("brackets"));
      tax = Boolean.TRUE.equals(row.get("marginal")) ? marginal(brackets, base) : flatBracket(brackets, base);
    }
    if (row.get("minimum") != null && tax.signum() > 0) {
      tax = tax.max((BigDecimal) row.get("minimum"));
    }
    if (row.get("maximum") != null) {
      tax = tax.min((BigDecimal) row.get("maximum"));
    }
    return tax.setScale(2, RoundingMode.HALF_UP);
  }

  /** Progressive tax: each slice taxed at its own rate (e.g. IRG). */
  static BigDecimal marginal(List<Map<String, BigDecimal>> brackets, BigDecimal base) {
    BigDecimal tax = BigDecimal.ZERO;
    for (Map<String, BigDecimal> b : brackets) {
      BigDecimal from = b.get("from");
      BigDecimal to = b.get("to");
      if (base.compareTo(from) <= 0) {
        break;
      }
      BigDecimal top = to == null ? base : base.min(to);
      tax = tax.add(top.subtract(from).multiply(b.get("rate")).divide(HUNDRED, 4, RoundingMode.HALF_UP));
    }
    return tax.setScale(2, RoundingMode.HALF_UP);
  }

  /** Bracket rate applied to the whole base (e.g. stamp duty). */
  static BigDecimal flatBracket(List<Map<String, BigDecimal>> brackets, BigDecimal base) {
    for (Map<String, BigDecimal> b : brackets) {
      BigDecimal to = b.get("to");
      if (base.compareTo(b.get("from")) > 0 && (to == null || base.compareTo(to) <= 0)) {
        return base.multiply(b.get("rate")).divide(HUNDRED, 2, RoundingMode.HALF_UP);
      }
    }
    return BigDecimal.ZERO;
  }

  private List<Map<String, BigDecimal>> parse(String brackets) {
    try {
      return json.readValue(brackets, new TypeReference<List<Map<String, BigDecimal>>>() { });
    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  @Override
  @Transactional(readOnly = true)
  public VatSplit vatOnNet(String vatCode, BigDecimal net, LocalDate date) {
    BigDecimal rate = rate(vatCode, date);
    BigDecimal vat = net.multiply(rate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    return new VatSplit(vatCode, rate, net.setScale(2, RoundingMode.HALF_UP), vat, net.add(vat).setScale(2,
        RoundingMode.HALF_UP));
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal cashStampDuty(BigDecimal amount, LocalDate date) {
    return compute("STAMP_CASH", amount, date);
  }

  // ---------------------------------------------------------------- administration

  /** Adds or removes (deactivates) a tax without code change. */
  public void defineTax(String code, String kind, String labelFr, String labelAr, String account, boolean active,
      String note) {
    access.require("tax:config:admin");
    jdbc.update("""
        INSERT INTO tax.tax_definition (code, kind, label_fr, label_ar, account_number, active, note)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT (code) DO UPDATE SET kind = EXCLUDED.kind, label_fr = EXCLUDED.label_fr,
          label_ar = EXCLUDED.label_ar, account_number = EXCLUDED.account_number, active = EXCLUDED.active,
          note = EXCLUDED.note, updated_at = now()
        """, code, kind, labelFr, labelAr, account, active, note);
    audit.record("tax", "TaxDefinition", code, "SAVE", null, Map.of("kind", kind, "active", active));
  }

  /** New dated rate or bracket table (history kept). */
  public void addRate(String code, LocalDate validFrom, BigDecimal rate, String bracketsJson, BigDecimal minimum,
      BigDecimal maximum, boolean marginal, String legalReference) {
    access.require("tax:config:admin");
    jdbc.update("INSERT INTO tax.tax_rate (id, tax_code, valid_from, rate, brackets, minimum, maximum, marginal, "
        + "legal_reference, created_by) VALUES (?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?)", UUID.randomUUID(), code,
        validFrom, rate, bracketsJson, minimum, maximum, marginal, legalReference, users.require().username());
    audit.record("tax", "TaxRate", code + "@" + validFrom, "CREATE", null,
        Map.of("rate", String.valueOf(rate), "legal", String.valueOf(legalReference)));
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> definitions() {
    access.require("tax:config:read");
    return jdbc.queryForList("SELECT d.*, (SELECT json_agg(json_build_object('validFrom', r.valid_from, 'rate', "
        + "r.rate, 'brackets', r.brackets) ORDER BY r.valid_from) FROM tax.tax_rate r WHERE r.tax_code = d.code)::text "
        + "AS rates FROM tax.tax_definition d ORDER BY d.code");
  }

  // ---------------------------------------------------------------- G50

  /**
   * G50 preparatory statement for a month: VAT collected and deductible, VAT payable, stamp duty and
   * IRG withheld, from the ledger movements. Stored as a draft declaration.
   */
  public Map<String, Object> prepareG50(UUID companyId, LocalDate monthStart) {
    access.require("tax:declaration:create");
    LocalDate end = monthStart.plusMonths(1).minusDays(1);
    BigDecimal collected = credit(companyId, "4457", monthStart, end);
    BigDecimal deductible = ledger.balance(companyId, "4456", monthStart, end);
    BigDecimal stamp = credit(companyId, "447", monthStart, end);
    BigDecimal irg = credit(companyId, "442", monthStart, end);
    BigDecimal payable = collected.subtract(deductible);
    Map<String, Object> content = new LinkedHashMap<>();
    content.put("vatCollected", collected);
    content.put("vatDeductible", deductible);
    content.put("vatPayable", payable.max(BigDecimal.ZERO));
    content.put("vatCredit", payable.signum() < 0 ? payable.negate() : BigDecimal.ZERO);
    content.put("stampDuty", stamp);
    content.put("irgWithheld", irg);
    content.put("total", payable.max(BigDecimal.ZERO).add(stamp).add(irg));
    try {
      jdbc.update("""
          INSERT INTO tax.tax_declaration (id, company_id, form, period_from, period_to, status, content, created_by,
                                           created_at)
          VALUES (?, ?, 'G50', ?, ?, 'DRAFT', ?::jsonb, ?, ?)
          ON CONFLICT (company_id, form, period_from) DO UPDATE SET content = EXCLUDED.content
          """, UUID.randomUUID(), companyId, monthStart, end, json.writeValueAsString(content),
          users.require().username(), Timestamp.from(Instant.now()));
    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
    audit.record("tax", "G50", companyId + "/" + monthStart, "PREPARE", null, content, null, companyId);
    return content;
  }

  /** Books the VAT settlement of the month (4457 / 4456 / 4455). */
  public Ledger.PostedEntry settleVat(UUID companyId, LocalDate monthStart) {
    access.require("tax:declaration:validate");
    Map<String, Object> g50 = prepareG50(companyId, monthStart);
    BigDecimal collected = (BigDecimal) g50.get("vatCollected");
    BigDecimal deductible = (BigDecimal) g50.get("vatDeductible");
    if (collected.compareTo(deductible) < 0) {
      throw new BusinessException(HttpStatus.CONFLICT, "TAX_VAT_CREDIT_NOT_SETTLED");
    }
    LocalDate end = monthStart.plusMonths(1).minusDays(1);
    return ledger.post(new Ledger.PostingRequest(companyId, "VAT_SETTLEMENT", end, "G50 " + monthStart,
        "Liquidation TVA " + monthStart, null, null, Map.of("collected", collected, "deductible", deductible,
            "payable", collected.subtract(deductible)), Map.of(), Map.of(), "tax", "G50",
        companyId + "/" + monthStart));
  }

  private BigDecimal credit(UUID companyId, String prefix, LocalDate from, LocalDate to) {
    return ledger.balance(companyId, prefix, from, to).negate();
  }
}
