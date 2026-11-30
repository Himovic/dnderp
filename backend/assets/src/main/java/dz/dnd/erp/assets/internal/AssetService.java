package dz.dnd.erp.assets.internal;

import dz.dnd.erp.finance.ClosingCheck;
import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fixed-asset register: creation and commissioning (with schedule), monthly depreciation postings,
 * transfers, disposals with catch-up depreciation, physical inventory campaigns.
 */
@Service
@Transactional
public class AssetService implements ClosingCheck {

  /** Creation command; method / life default to the category. */
  public record AssetCommand(String code, String label, String categoryCode, UUID siteId, String location,
      String costCenter, String barcode, LocalDate acquisitionDate, LocalDate inServiceDate, BigDecimal cost,
      BigDecimal residualValue, String method, Integer usefulLifeMonths, BigDecimal decliningCoefficient,
      UUID supplierId, String invoiceReference) {
  }

  private final JdbcTemplate jdbc;
  private final Ledger ledger;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final AuditTrail audit;
  private final CurrentUserProvider users;

  AssetService(JdbcTemplate jdbc, Ledger ledger, AccessControl access, SegregationOfDuties sod, AuditTrail audit,
      CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.ledger = ledger;
    this.access = access;
    this.sod = sod;
    this.audit = audit;
    this.users = users;
  }

  private String me() {
    return users.require().username();
  }

  // ------------------------------------------------------------------ register

  public UUID create(UUID companyId, AssetCommand c) {
    access.require("assets:asset:create");
    Map<String, Object> category = category(c.categoryCode());
    String method = c.method() != null ? c.method() : (String) category.get("method");
    int life = c.usefulLifeMonths() != null ? c.usefulLifeMonths() : (Integer) category.get("useful_life_months");
    BigDecimal coefficient = c.decliningCoefficient() != null ? c.decliningCoefficient()
        : (BigDecimal) category.get("declining_coefficient");
    if ("DECLINING".equals(method) && coefficient == null) {
      throw new BusinessException("ASSET_COEFFICIENT_REQUIRED", c.code());
    }
    if (c.inServiceDate().isBefore(c.acquisitionDate())) {
      throw new BusinessException("ASSET_DATES_INVALID");
    }
    UUID id = UUID.randomUUID();
    jdbc.update("""
        INSERT INTO assets.asset (id, company_id, code, label, category_code, site_id, location_label, cost_center,
          barcode, acquisition_date, in_service_date, acquisition_cost, residual_value, method, useful_life_months,
          declining_coefficient, supplier_id, invoice_reference, created_by, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, id, companyId, c.code(), c.label(), c.categoryCode(), c.siteId(), c.location(), c.costCenter(),
        c.barcode(), c.acquisitionDate(), c.inServiceDate(), c.cost(),
        c.residualValue() == null ? BigDecimal.ZERO : c.residualValue(), method, life, coefficient, c.supplierId(),
        c.invoiceReference(), me(), Timestamp.from(Instant.now()));
    audit.record("assets", "Asset", id.toString(), "CREATE", null, Map.of("code", c.code(), "cost",
        c.cost().toPlainString(), "method", method, "life", life), null, companyId);
    return id;
  }

  /**
   * Commissioning by another user than the creator: the schedule is computed and, when {@code vat} is
   * given, the acquisition is posted against the supplier (otherwise it comes from the purchase invoice).
   */
  public Map<String, Object> activate(UUID assetId, BigDecimal vat) {
    access.require("assets:asset:validate");
    Map<String, Object> a = lock(assetId);
    if (!"DRAFT".equals(a.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "ASSET_STATUS_INVALID", a.get("status"));
    }
    sod.assertDistinct("ASSET_VALIDATION", (String) a.get("created_by"), me());
    if (a.get("cost_center") == null && !"NONE".equals(a.get("method"))) {
      throw new BusinessException("ASSET_COST_CENTER_REQUIRED", a.get("code"));
    }
    UUID company = (UUID) a.get("company_id");
    Map<String, Object> category = category((String) a.get("category_code"));
    if (vat != null) {
      if (a.get("supplier_id") == null) {
        throw new BusinessException("ASSET_SUPPLIER_REQUIRED", a.get("code"));
      }
      BigDecimal cost = (BigDecimal) a.get("acquisition_cost");
      ledger.post(new Ledger.PostingRequest(company, "ASSET_ACQUISITION", date(a, "acquisition_date"),
          (String) a.get("invoice_reference"), "Acquisition " + a.get("code"), (UUID) a.get("supplier_id"),
          date(a, "acquisition_date").plusDays(30), Map.of("net", cost, "vat", vat, "gross", cost.add(vat)),
          Map.of("assetAccount", (String) category.get("asset_account")), Map.of(), "assets", "Asset",
          assetId.toString()));
    }
    List<DepreciationSchedule.Line> schedule = DepreciationSchedule.compute((String) a.get("method"),
        (BigDecimal) a.get("acquisition_cost"), (BigDecimal) a.get("residual_value"),
        (Integer) a.get("useful_life_months"), (BigDecimal) a.get("declining_coefficient"),
        date(a, "in_service_date"));
    for (DepreciationSchedule.Line l : schedule) {
      jdbc.update("INSERT INTO assets.depreciation_line (asset_id, period_end, amount, accumulated, net_book_value) "
          + "VALUES (?, ?, ?, ?, ?)", assetId, l.periodEnd(), l.amount(), l.accumulated(), l.netBookValue());
    }
    jdbc.update("UPDATE assets.asset SET status = 'ACTIVE', validated_by = ?, validated_at = ?, version = version + 1 "
        + "WHERE id = ?", me(), Timestamp.from(Instant.now()), assetId);
    audit.record("assets", "Asset", assetId.toString(), "ACTIVATE", Map.of("status", "DRAFT"),
        Map.of("status", "ACTIVE", "scheduleLines", schedule.size()), null, company);
    return asset(assetId);
  }

  /** Posts every pending depreciation line up to the date (one entry per asset; idempotent). */
  public int runDepreciation(UUID companyId, LocalDate periodEnd) {
    access.require("assets:depreciation:create");
    int posted = 0;
    for (Map<String, Object> a : jdbc.queryForList("""
        SELECT DISTINCT a.id FROM assets.asset a JOIN assets.depreciation_line l ON l.asset_id = a.id
        WHERE a.company_id = ? AND a.status = 'ACTIVE' AND l.entry_number IS NULL AND l.period_end <= ?
        """, companyId, periodEnd)) {
      if (postPending((UUID) a.get("id"), periodEnd) != null) {
        posted++;
      }
    }
    return posted;
  }

  private String postPending(UUID assetId, LocalDate upTo) {
    Map<String, Object> a = jdbc.queryForMap("SELECT * FROM assets.asset WHERE id = ?", assetId);
    BigDecimal amount = jdbc.queryForObject("SELECT coalesce(sum(amount), 0) FROM assets.depreciation_line WHERE "
        + "asset_id = ? AND entry_number IS NULL AND period_end <= ?", BigDecimal.class, assetId, upTo);
    if (amount.signum() == 0) {
      return null;
    }
    LocalDate last = jdbc.queryForObject("SELECT max(period_end) FROM assets.depreciation_line WHERE asset_id = ? "
        + "AND entry_number IS NULL AND period_end <= ?", LocalDate.class, assetId, upTo);
    Map<String, Object> category = category((String) a.get("category_code"));
    Ledger.PostedEntry entry = ledger.post(new Ledger.PostingRequest((UUID) a.get("company_id"), "DEPRECIATION",
        last.isAfter(upTo) ? upTo : last, (String) a.get("code"), "Dotation " + a.get("code") + " " + a.get("label"),
        null, null, Map.of("amount", amount), Map.of("depreciationAccount",
            (String) category.get("depreciation_account")), Map.of("CC", (String) a.get("cost_center")), "assets",
        "Depreciation", assetId + "/" + last));
    jdbc.update("UPDATE assets.depreciation_line SET entry_number = ? WHERE asset_id = ? AND entry_number IS NULL "
        + "AND period_end <= ?", entry.number(), assetId, upTo);
    return entry.number();
  }

  // ------------------------------------------------------------------ transfers and disposals

  public void transfer(UUID assetId, UUID toSite, String toLocation, String costCenter, LocalDate date) {
    access.require("assets:asset:update");
    Map<String, Object> a = lock(assetId);
    if (!"ACTIVE".equals(a.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "ASSET_STATUS_INVALID", a.get("status"));
    }
    jdbc.update("INSERT INTO assets.asset_movement (id, asset_id, moved_at, from_site, to_site, from_location, "
        + "to_location, cost_center, moved_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), assetId, date,
        a.get("site_id"), toSite, a.get("location_label"), toLocation, costCenter, me());
    jdbc.update("UPDATE assets.asset SET site_id = ?, location_label = ?, cost_center = coalesce(?, cost_center), "
        + "version = version + 1 WHERE id = ?", toSite, toLocation, costCenter, assetId);
    audit.record("assets", "Asset", assetId.toString(), "TRANSFER", Map.of("location",
        String.valueOf(a.get("location_label"))), Map.of("location", String.valueOf(toLocation)), null,
        (UUID) a.get("company_id"));
  }

  public void requestDisposal(UUID assetId, LocalDate date, BigDecimal proceeds, UUID buyerId, String reason) {
    access.require("assets:disposal:create");
    if (reason == null || reason.isBlank()) {
      throw new BusinessException("REASON_REQUIRED");
    }
    if (proceeds != null && proceeds.signum() > 0 && buyerId == null) {
      throw new BusinessException("ASSET_BUYER_REQUIRED");
    }
    Map<String, Object> a = lock(assetId);
    if (!"ACTIVE".equals(a.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "ASSET_STATUS_INVALID", a.get("status"));
    }
    jdbc.update("UPDATE assets.asset SET disposal_date = ?, disposal_proceeds = ?, disposal_buyer_id = ?, "
        + "disposal_reason = ?, disposal_requested_by = ?, version = version + 1 WHERE id = ?", date, proceeds,
        buyerId, reason, me(), assetId);
    audit.record("assets", "Asset", assetId.toString(), "DISPOSAL_REQUEST", null, Map.of("date", date.toString(),
        "proceeds", String.valueOf(proceeds)), reason, (UUID) a.get("company_id"));
  }

  /**
   * Validation of a disposal by another user: depreciation up to the disposal date (prorata of the
   * month), future lines removed, then derecognition (gross value, accumulated depreciation, net book
   * value as a loss) and the sale proceeds.
   */
  public Map<String, Object> validateDisposal(UUID assetId) {
    access.require("assets:disposal:validate");
    Map<String, Object> a = lock(assetId);
    if (a.get("disposal_requested_by") == null || !"ACTIVE".equals(a.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "ASSET_NO_DISPOSAL_REQUEST", a.get("code"));
    }
    sod.assertDistinct("ASSET_DISPOSAL", (String) a.get("disposal_requested_by"), me());
    UUID company = (UUID) a.get("company_id");
    LocalDate date = date(a, "disposal_date");
    LocalDate monthEnd = date.withDayOfMonth(date.lengthOfMonth());
    jdbc.update("DELETE FROM assets.depreciation_line WHERE asset_id = ? AND period_end > ? AND entry_number IS NULL",
        assetId, monthEnd);
    jdbc.update("""
        UPDATE assets.depreciation_line SET amount = round(amount * ? / ?, 2) WHERE asset_id = ? AND period_end = ?
          AND entry_number IS NULL AND period_end >= ?
        """, BigDecimal.valueOf(ChronoUnit.DAYS.between(date.withDayOfMonth(1), date) + 1),
        BigDecimal.valueOf(date.lengthOfMonth()), assetId, monthEnd, date(a, "in_service_date"));
    postPending(assetId, monthEnd);
    BigDecimal cost = (BigDecimal) a.get("acquisition_cost");
    BigDecimal accumulated = jdbc.queryForObject("SELECT coalesce(sum(amount), 0) FROM assets.depreciation_line "
        + "WHERE asset_id = ?", BigDecimal.class, assetId);
    BigDecimal nbv = cost.subtract(accumulated);
    Map<String, Object> category = category((String) a.get("category_code"));
    String cc = a.get("cost_center") == null ? null : (String) a.get("cost_center");
    ledger.post(new Ledger.PostingRequest(company, "ASSET_DISPOSAL", date, (String) a.get("code"),
        "Sortie " + a.get("code"), null, null, Map.of("cost", cost, "accumulated", accumulated, "netBookValue", nbv),
        Map.of("assetAccount", (String) category.get("asset_account"), "depreciationAccount",
            (String) category.get("depreciation_account")), cc == null ? Map.of() : Map.of("CC", cc), "assets",
        "AssetDisposal", assetId.toString()));
    BigDecimal proceeds = (BigDecimal) a.get("disposal_proceeds");
    if (proceeds != null && proceeds.signum() > 0) {
      ledger.post(new Ledger.PostingRequest(company, "ASSET_SALE", date, (String) a.get("code"),
          "Cession " + a.get("code"), (UUID) a.get("disposal_buyer_id"), date.plusDays(30),
          Map.of("proceeds", proceeds), Map.of(), cc == null ? Map.of() : Map.of("CC", cc), "assets", "AssetSale",
          assetId.toString()));
    }
    jdbc.update("UPDATE assets.asset SET status = 'DISPOSED', version = version + 1 WHERE id = ?", assetId);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("accumulated", accumulated);
    result.put("netBookValue", nbv);
    result.put("proceeds", proceeds);
    result.put("gainOrLoss", (proceeds == null ? BigDecimal.ZERO : proceeds).subtract(nbv));
    audit.record("assets", "Asset", assetId.toString(), "DISPOSE", Map.of("status", "ACTIVE"),
        Map.of("status", "DISPOSED", "nbv", nbv.toPlainString()), (String) a.get("disposal_reason"), company);
    return result;
  }

  // ------------------------------------------------------------------ physical inventory

  public UUID openCampaign(UUID companyId, String label, UUID siteId) {
    access.require("assets:inventory:create");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO assets.inventory_campaign (id, company_id, label, site_id, opened_by, opened_at) "
        + "VALUES (?, ?, ?, ?, ?, ?)", id, companyId, label, siteId, me(), Timestamp.from(Instant.now()));
    audit.record("assets", "InventoryCampaign", id.toString(), "OPEN", null, Map.of("label", label), null, companyId);
    return id;
  }

  /** Scan of a label (barcode or asset code) during a campaign; returns the asset found. */
  public Map<String, Object> scan(UUID campaignId, String codeOrBarcode, String location) {
    access.require("assets:inventory:update");
    Map<String, Object> campaign = jdbc.queryForMap("SELECT * FROM assets.inventory_campaign WHERE id = ?",
        campaignId);
    if (!"OPEN".equals(campaign.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "ASSET_CAMPAIGN_CLOSED");
    }
    List<Map<String, Object>> found = jdbc.queryForList("SELECT id, code, label, location_label FROM assets.asset "
        + "WHERE company_id = ? AND (barcode = ? OR code = ?) AND status = 'ACTIVE'", campaign.get("company_id"),
        codeOrBarcode, codeOrBarcode);
    if (found.isEmpty()) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "ASSET_UNKNOWN_LABEL", codeOrBarcode);
    }
    jdbc.update("INSERT INTO assets.inventory_count (campaign_id, asset_id, location_label, scanned_by, scanned_at) "
        + "VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING", campaignId, found.get(0).get("id"), location, me(),
        Timestamp.from(Instant.now()));
    return found.get(0);
  }

  /** Closes the campaign: assets not found and assets found at another location. */
  public Map<String, Object> closeCampaign(UUID campaignId) {
    access.require("assets:inventory:validate");
    Map<String, Object> campaign = jdbc.queryForMap("SELECT * FROM assets.inventory_campaign WHERE id = ? FOR UPDATE",
        campaignId);
    List<Map<String, Object>> missing = jdbc.queryForList("""
        SELECT a.id, a.code, a.label, a.location_label FROM assets.asset a
        WHERE a.company_id = ? AND a.status = 'ACTIVE' AND (CAST(? AS UUID) IS NULL OR a.site_id = ?)
          AND NOT EXISTS (SELECT 1 FROM assets.inventory_count c WHERE c.campaign_id = ? AND c.asset_id = a.id)
        ORDER BY a.code
        """, campaign.get("company_id"), campaign.get("site_id"), campaign.get("site_id"), campaignId);
    List<Map<String, Object>> moved = jdbc.queryForList("""
        SELECT a.code, a.location_label AS expected, c.location_label AS found FROM assets.inventory_count c
        JOIN assets.asset a ON a.id = c.asset_id WHERE c.campaign_id = ? AND c.location_label IS NOT NULL
          AND c.location_label IS DISTINCT FROM a.location_label ORDER BY a.code
        """, campaignId);
    jdbc.update("UPDATE assets.inventory_campaign SET status = 'CLOSED', closed_by = ?, closed_at = ? WHERE id = ?",
        me(), Timestamp.from(Instant.now()), campaignId);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("counted", jdbc.queryForObject("SELECT count(*) FROM assets.inventory_count WHERE campaign_id = ?",
        Long.class, campaignId));
    result.put("missing", missing);
    result.put("moved", moved);
    audit.record("assets", "InventoryCampaign", campaignId.toString(), "CLOSE", null,
        Map.of("missing", missing.size(), "moved", moved.size()), null, (UUID) campaign.get("company_id"));
    return result;
  }

  // ------------------------------------------------------------------ queries

  @Transactional(readOnly = true)
  public Map<String, Object> asset(UUID assetId) {
    access.require("assets:asset:read");
    Map<String, Object> a = new LinkedHashMap<>(jdbc.queryForMap("SELECT * FROM assets.asset WHERE id = ?", assetId));
    a.put("schedule", jdbc.queryForList("SELECT period_end, amount, accumulated, net_book_value, entry_number FROM "
        + "assets.depreciation_line WHERE asset_id = ? ORDER BY period_end", assetId));
    return a;
  }

  /** Register at a date: gross value, accumulated depreciation and net book value per asset. */
  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> register(UUID companyId, LocalDate asOf, int page, int size) {
    access.require("assets:asset:read");
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) FROM assets.asset WHERE company_id = ?", Long.class, companyId);
    List<Map<String, Object>> rows = jdbc.queryForList("""
        SELECT a.id, a.code, a.label, a.category_code, a.status, a.in_service_date, a.acquisition_cost,
               coalesce(sum(l.amount) FILTER (WHERE l.period_end <= ?), 0) AS accumulated,
               a.acquisition_cost - coalesce(sum(l.amount) FILTER (WHERE l.period_end <= ?), 0) AS net_book_value
        FROM assets.asset a LEFT JOIN assets.depreciation_line l ON l.asset_id = a.id
        WHERE a.company_id = ? GROUP BY a.id ORDER BY a.code LIMIT ? OFFSET ?
        """, asOf, asOf, companyId, s, (long) p * s);
    return new PageResponse<>(rows, p, s, total, (int) ((total + s - 1) / s));
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> categories() {
    access.require("assets:config:read");
    return jdbc.queryForList("SELECT * FROM assets.asset_category ORDER BY code");
  }

  public void saveCategory(String code, String label, String assetAccount, String depreciationAccount, String method,
      int lifeMonths, BigDecimal coefficient) {
    access.require("assets:config:admin");
    jdbc.update("""
        INSERT INTO assets.asset_category (code, label_fr, asset_account, depreciation_account, method,
          useful_life_months, declining_coefficient) VALUES (?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT (code) DO UPDATE SET label_fr = EXCLUDED.label_fr, asset_account = EXCLUDED.asset_account,
          depreciation_account = EXCLUDED.depreciation_account, method = EXCLUDED.method,
          useful_life_months = EXCLUDED.useful_life_months, declining_coefficient = EXCLUDED.declining_coefficient
        """, code, label, assetAccount, depreciationAccount, method, lifeMonths, coefficient);
    audit.record("assets", "AssetCategory", code, "SAVE", null, Map.of("method", method, "life", lifeMonths));
  }

  /** Closing control: every depreciation of the period is posted. */
  @Override
  @Transactional(readOnly = true)
  public Result check(UUID companyId, LocalDate from, LocalDate to) {
    Long pending = jdbc.queryForObject("""
        SELECT count(*) FROM assets.depreciation_line l JOIN assets.asset a ON a.id = l.asset_id
        WHERE a.company_id = ? AND a.status = 'ACTIVE' AND l.entry_number IS NULL AND l.period_end <= ?
        """, Long.class, companyId, to);
    return new Result("ASSETS_DEPRECIATION_POSTED", pending == 0, true,
        pending + " dotation(s) aux amortissements non comptabilisée(s)");
  }

  private Map<String, Object> lock(UUID assetId) {
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM assets.asset WHERE id = ? FOR UPDATE", assetId);
    if (rows.isEmpty()) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Asset", assetId);
    }
    return rows.get(0);
  }

  private Map<String, Object> category(String code) {
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM assets.asset_category WHERE code = ?", code);
    if (rows.isEmpty() || !Boolean.TRUE.equals(rows.get(0).get("active"))) {
      throw new BusinessException("ASSET_CATEGORY_UNKNOWN", code);
    }
    return rows.get(0);
  }

  private static LocalDate date(Map<String, Object> row, String column) {
    return ((java.sql.Date) row.get(column)).toLocalDate();
  }
}
