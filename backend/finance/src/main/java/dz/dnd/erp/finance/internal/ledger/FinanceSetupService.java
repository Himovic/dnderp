package dz.dnd.erp.finance.internal.ledger;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Finance set-up: charts from templates, accounts, journals, fiscal years, analytics, rates, schemes. */
@Service
@Transactional
public class FinanceSetupService {

  static final String[][] DEFAULT_JOURNALS = {
    {"ACH", "Achats", "PURCHASE"}, {"VTE", "Ventes", "SALE"}, {"BQ", "Banque", "BANK"}, {"CAI", "Caisse", "CASH"},
    {"OD", "Opérations diverses", "GENERAL"}, {"AN", "À-nouveaux", "OPENING"}, {"PAIE", "Paie", "PAYROLL"},
    {"STK", "Stocks", "STOCK"}, {"IMMO", "Immobilisations", "ASSET"}, {"CLOT", "Clôture", "CLOSING"}};

  private final ChartRepository charts;
  private final AccountRepository accounts;
  private final JournalRepository journals;
  private final FiscalYearRepository years;
  private final PeriodRepository periods;
  private final AnalyticAxisRepository axes;
  private final AnalyticValueRepository values;
  private final AllocationKeyRepository keys;
  private final PostingSchemeRepository schemes;
  private final JdbcTemplate jdbc;
  private final AccessControl access;
  private final AuditTrail audit;

  FinanceSetupService(ChartRepository charts, AccountRepository accounts, JournalRepository journals,
      FiscalYearRepository years, PeriodRepository periods, AnalyticAxisRepository axes, AnalyticValueRepository values,
      AllocationKeyRepository keys, PostingSchemeRepository schemes, JdbcTemplate jdbc, AccessControl access,
      AuditTrail audit) {
    this.charts = charts;
    this.accounts = accounts;
    this.journals = journals;
    this.years = years;
    this.periods = periods;
    this.axes = axes;
    this.values = values;
    this.keys = keys;
    this.schemes = schemes;
    this.jdbc = jdbc;
    this.access = access;
    this.audit = audit;
  }

  /**
   * Initialises a company: SCF chart (classes 6/7 analytic), default journals, the fiscal year of the
   * given year with 12 monthly periods and a cost-centre axis required on classes 6 and 7.
   */
  public Chart initialiseCompany(UUID companyId, int year) {
    access.require("finance:config:admin");
    if (charts.findFirstByCompanyIdAndDefaultChartTrue(companyId).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "FIN_ALREADY_INITIALISED");
    }
    Chart chart = instantiateChart(companyId, "SCF", "Plan comptable SCF", true);
    for (String[] j : DEFAULT_JOURNALS) {
      journals.save(new Journal(companyId, j[0], j[1], j[2]));
    }
    openYear(companyId, year, 1);
    axes.save(new AnalyticAxis(companyId, "CC", "Centres de coût", "6,7"));
    audit.record("finance", "Company", companyId.toString(), "INITIALISE", null, Map.of("chart", "SCF",
        "year", year), null, companyId);
    return chart;
  }

  public Chart instantiateChart(UUID companyId, String template, String label, boolean isDefault) {
    access.require("finance:config:admin");
    Chart chart = charts.save(new Chart(companyId, template, label, isDefault));
    jdbc.query("SELECT number, label_fr, label_ar FROM finance.chart_template_account WHERE template = ? "
        + "ORDER BY number", rs -> {
          Account a = new Account(companyId, chart.getId(), rs.getString("number"), rs.getString("label_fr"),
              rs.getString("label_ar"));
          a.setAnalyticRequired(a.getAccountClass() == 6 || a.getAccountClass() == 7);
          accounts.save(a);
        }, template);
    return chart;
  }

  public Account createAccount(UUID companyId, String number, String labelFr, String labelAr) {
    access.require("finance:account:create");
    Chart chart = charts.findFirstByCompanyIdAndDefaultChartTrue(companyId)
        .orElseThrow(() -> new BusinessException("FIN_CHART_MISSING", companyId));
    if (number == null || !number.matches("[1-9][0-9]{1,19}")) {
      throw new BusinessException("FIN_ACCOUNT_NUMBER_INVALID", number);
    }
    if (accounts.findByChartIdAndNumber(chart.getId(), number).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", number);
    }
    Account a = new Account(companyId, chart.getId(), number, labelFr, labelAr);
    a.setAnalyticRequired(a.getAccountClass() == 6 || a.getAccountClass() == 7);
    accounts.save(a);
    audit.record("finance", "Account", number, "CREATE", null, Map.of("label", labelFr), null, companyId);
    return a;
  }

  public FiscalYear openFiscalYear(UUID companyId, int year, int startMonth) {
    access.require("finance:closing:admin");
    return openYear(companyId, year, startMonth);
  }

  private FiscalYear openYear(UUID companyId, int year, int startMonth) {
    String code = startMonth == 1 ? String.valueOf(year) : year + "-" + (year + 1);
    if (years.findByCompanyIdAndCode(companyId, code).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", code);
    }
    YearMonth first = YearMonth.of(year, startMonth);
    FiscalYear fy = years.save(new FiscalYear(companyId, code, first.atDay(1), first.plusMonths(11).atEndOfMonth()));
    for (int i = 0; i < 12; i++) {
      YearMonth m = first.plusMonths(i);
      periods.save(new Period(companyId, fy.getId(), i + 1, m.atDay(1), m.atEndOfMonth()));
    }
    audit.record("finance", "FiscalYear", code, "OPEN", null, Map.of("start", fy.getStartDate().toString()), null,
        companyId);
    return fy;
  }

  public Journal configureJournal(UUID companyId, String code, String label, String type, boolean attachmentRequired,
      BigDecimal threshold) {
    access.require("finance:config:admin");
    java.util.Optional<Journal> existing = journals.findByCompanyIdAndCode(companyId, code);
    Map<String, Object> before = existing.map(FinanceSetupService::journalState).orElse(null);
    Journal j = existing.orElseGet(() -> journals.save(new Journal(companyId, code, label, type)));
    j.configure(label, attachmentRequired, threshold, true, true);
    audit.record("finance", "Journal", companyId + "/" + code, before == null ? "CREATE" : "CONFIGURE", before,
        journalState(j), null, companyId);
    return j;
  }

  private static Map<String, Object> journalState(Journal j) {
    Map<String, Object> m = new java.util.LinkedHashMap<>();
    m.put("label", j.getLabel());
    m.put("type", j.getJournalType());
    m.put("attachmentRequired", j.isAttachmentRequired());
    m.put("threshold", String.valueOf(j.getAttachmentThreshold()));
    m.put("active", j.isActive());
    return m;
  }

  public AnalyticAxis createAxis(UUID companyId, String code, String label, String requiredForClasses) {
    access.require("finance:analytic:create");
    if (axes.findByCompanyIdAndCode(companyId, code).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", code);
    }
    AnalyticAxis axis = axes.save(new AnalyticAxis(companyId, code, label, requiredForClasses));
    audit.record("finance", "AnalyticAxis", companyId + "/" + code, "CREATE", null, Map.of("label", label,
        "requiredForClasses", String.valueOf(requiredForClasses)), null, companyId);
    return axis;
  }

  public AnalyticValue addAnalyticValue(UUID companyId, String axisCode, String code, String label, String parent) {
    access.require("finance:analytic:create");
    AnalyticAxis axis = axes.findByCompanyIdAndCode(companyId, axisCode)
        .orElseThrow(() -> new BusinessException("FIN_ANALYTIC_AXIS_UNKNOWN", axisCode));
    if (values.findByAxisIdAndCode(axis.getId(), code).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", code);
    }
    AnalyticValue value = values.save(new AnalyticValue(axis.getId(), code, label, parent));
    audit.record("finance", "AnalyticValue", companyId + "/" + axisCode + "/" + code, "CREATE", null,
        Map.of("label", label, "parent", String.valueOf(parent)), null, companyId);
    return value;
  }

  @Transactional(readOnly = true)
  public List<AnalyticValue> analyticValues(UUID companyId, String axisCode) {
    access.require("finance:analytic:read");
    return axes.findByCompanyIdAndCode(companyId, axisCode).map(a -> values.findByAxisIdOrderByCode(a.getId()))
        .orElse(List.of());
  }

  public AllocationKey saveAllocationKey(UUID companyId, String code, String axisCode,
      Map<String, BigDecimal> distribution) {
    access.require("finance:analytic:create");
    BigDecimal total = distribution.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    if (total.compareTo(BigDecimal.valueOf(100)) != 0) {
      throw new BusinessException("FIN_ALLOCATION_NOT_100", total.toPlainString());
    }
    AllocationKey key = keys.save(new AllocationKey(companyId, code, axisCode, distribution));
    audit.record("finance", "AllocationKey", companyId + "/" + code, "SAVE", null, Map.of("axis", axisCode,
        "distribution", new java.util.TreeMap<>(distribution)), null, companyId);
    return key;
  }

  /** Maps a company account to the group chart (consolidation). */
  public void mapGroupAccount(UUID companyId, String number, String groupAccount) {
    access.require("finance:account:admin");
    int n = jdbc.update("UPDATE finance.account SET group_account = ? WHERE number = ? AND company_id = ?",
        groupAccount, number, companyId);
    if (n == 0) {
      throw new BusinessException("FIN_ACCOUNT_UNKNOWN", number);
    }
    audit.record("finance", "Account", companyId + "/" + number, "MAP_GROUP", null, Map.of("group", groupAccount),
        null, companyId);
  }

  public void setExchangeRate(String currency, LocalDate date, String type, BigDecimal rate) {
    access.require("finance:config:admin");
    jdbc.update("INSERT INTO finance.exchange_rate (id, currency, rate_date, rate_type, rate_to_dzd) VALUES "
        + "(?, ?, ?, ?, ?) ON CONFLICT (currency, rate_date, rate_type)"
        + " DO UPDATE SET rate_to_dzd = EXCLUDED.rate_to_dzd",
        UUID.randomUUID(), currency, date, type, rate);
    audit.record("finance", "ExchangeRate", currency + "@" + date + "/" + type, "SET", null,
        Map.of("rate", rate.toPlainString()));
  }

  public PostingScheme saveScheme(UUID companyId, String eventType, String journalCode, String description,
      List<Map<String, Object>> rules) {
    access.require("finance:config:admin");
    PostingScheme scheme = schemes.findByEventType(eventType).stream()
        .filter(s -> java.util.Objects.equals(s.getCompanyId(), companyId)).findFirst()
        .orElseGet(() -> schemes.save(new PostingScheme(companyId, eventType, journalCode, description, rules)));
    scheme.update(journalCode, description, rules);
    audit.record("finance", "PostingScheme", eventType, "SAVE", null, Map.of("rules", rules.size()), null, companyId);
    return scheme;
  }

  @Transactional(readOnly = true)
  public List<Account> accounts(UUID companyId) {
    access.require("finance:account:read");
    return accounts.findByCompanyIdOrderByNumber(companyId);
  }

  @Transactional(readOnly = true)
  public List<Journal> journals(UUID companyId) {
    access.require("finance:journal:read");
    return journals.findByCompanyIdOrderByCode(companyId);
  }

  @Transactional(readOnly = true)
  public List<Period> periods(UUID companyId) {
    access.require("finance:closing:read");
    return periods.findByCompanyIdOrderByStartDate(companyId);
  }

  @Transactional(readOnly = true)
  public List<PostingScheme> schemes() {
    access.require("finance:config:read");
    return schemes.findAllByOrderByEventType();
  }
}
