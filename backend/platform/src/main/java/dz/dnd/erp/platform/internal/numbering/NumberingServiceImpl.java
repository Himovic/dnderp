package dz.dnd.erp.platform.internal.numbering;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.OrganizationDirectory;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Number allocation with a row lock held until the end of the caller's transaction: two concurrent
 * documents get consecutive numbers and a rolled-back document releases its number (no gap).
 */
@Service
public class NumberingServiceImpl implements NumberingService {

  private static final Pattern SEQ = Pattern.compile("\\{SEQ(?::(\\d+))?}");
  static final String DEFAULT_PATTERN = "{TYPE}-{YYYY}-{SEQ:6}";

  private final JdbcTemplate jdbc;
  private final NumberingFormatRepository formats;
  private final OrganizationDirectory organization;
  private final AccessControl access;
  private final AuditTrail audit;
  private final TransactionTemplate requiresNew;

  NumberingServiceImpl(JdbcTemplate jdbc, NumberingFormatRepository formats, OrganizationDirectory organization,
      AccessControl access, AuditTrail audit, org.springframework.transaction.PlatformTransactionManager tx) {
    this.jdbc = jdbc;
    this.formats = formats;
    this.organization = organization;
    this.access = access;
    this.audit = audit;
    this.requiresNew = new TransactionTemplate(tx);
    this.requiresNew.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRED)
  public String next(UUID companyId, String documentType, LocalDate documentDate, String siteCode) {
    NumberingFormat format = formats.findByCompanyIdAndDocumentType(companyId, documentType).orElse(null);
    String pattern = format == null ? DEFAULT_PATTERN : format.getPattern();
    String reset = format == null ? "YEARLY" : format.getResetPolicy();
    boolean perSite = format != null && format.isPerSite();
    boolean gapless = format == null || format.isGapless();
    LocalDate date = documentDate == null ? LocalDate.now() : documentDate;
    int fiscalYear = fiscalYear(companyId, date);
    String period = switch (reset) {
      case "MONTHLY" -> String.format("%04d%02d", date.getYear(), date.getMonthValue());
      case "NEVER" -> "ALL";
      default -> Integer.toString(fiscalYear);
    };
    String site = perSite ? requireSite(siteCode) : "-";
    long value = gapless ? allocate(companyId, documentType, period, site)
        : requiresNew.execute(s -> allocate(companyId, documentType, period, site));
    return format(pattern, documentType, fiscalYear, date, site, value);
  }

  private static String requireSite(String siteCode) {
    if (siteCode == null || siteCode.isBlank()) {
      throw new BusinessException("NUMBERING_SITE_REQUIRED");
    }
    return siteCode;
  }

  private int fiscalYear(UUID companyId, LocalDate date) {
    int start = organization.company(companyId).map(OrganizationDirectory.CompanyInfo::fiscalYearStartMonth)
        .orElse(1);
    return start == 1 || date.getMonthValue() >= start ? date.getYear() : date.getYear() - 1;
  }

  private long allocate(UUID companyId, String documentType, String period, String site) {
    jdbc.update("INSERT INTO platform.number_sequence (id, company_id, document_type, period_key, site_code,"
        + " next_value)"
        + " VALUES (?, ?, ?, ?, ?, 1) ON CONFLICT (company_id, document_type, period_key, site_code) DO NOTHING",
        UUID.randomUUID(), companyId, documentType, period, site);
    Long value = jdbc.queryForObject("UPDATE platform.number_sequence SET next_value = next_value + 1"
        + " WHERE company_id = ? AND document_type = ? AND period_key = ? AND site_code = ? RETURNING next_value - 1",
        Long.class, companyId, documentType, period, site);
    return value == null ? 1 : value;
  }

  static String format(String pattern, String type, int fiscalYear, LocalDate date, String site, long value) {
    String out = pattern.replace("{YYYY}", String.format("%04d", fiscalYear))
        .replace("{YY}", String.format("%02d", fiscalYear % 100))
        .replace("{MM}", String.format("%02d", date.getMonthValue()))
        .replace("{SITE}", site)
        .replace("{TYPE}", type);
    Matcher m = SEQ.matcher(out);
    StringBuilder sb = new StringBuilder();
    while (m.find()) {
      int width = m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
      m.appendReplacement(sb, String.format("%0" + width + "d", value));
    }
    m.appendTail(sb);
    return sb.toString();
  }

  // ---- administration ----

  @Transactional(readOnly = true)
  public List<NumberingFormat> list(UUID companyId) {
    access.require("platform:numbering:read");
    return formats.findByCompanyIdOrderByDocumentType(companyId);
  }

  @Transactional
  public NumberingFormat save(UUID companyId, String documentType, String pattern, String resetPolicy,
      boolean perSite, boolean gapless) {
    access.require("platform:numbering:admin");
    if (pattern == null || !SEQ.matcher(pattern).find()) {
      throw new BusinessException("NUMBERING_PATTERN_INVALID", pattern);
    }
    NumberingFormat format = formats.findByCompanyIdAndDocumentType(companyId, documentType).orElse(null);
    if (format == null) {
      format = formats.save(new NumberingFormat(companyId, documentType, pattern, resetPolicy, perSite, gapless));
      audit.record("platform", "NumberingFormat", documentType, "CREATE", null, Map.of("pattern", pattern),
          null, companyId);
    } else {
      Map<String, Object> before = Map.of("pattern", format.getPattern(), "reset", format.getResetPolicy(),
          "perSite", format.isPerSite(), "gapless", format.isGapless());
      format.update(pattern, resetPolicy, perSite, gapless);
      audit.record("platform", "NumberingFormat", documentType, "UPDATE", before,
          Map.of("pattern", pattern, "reset", resetPolicy, "perSite", perSite, "gapless", gapless), null, companyId);
    }
    return format;
  }
}
