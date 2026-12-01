package dz.dnd.erp.sales.internal;

import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Prices (O2C PCI 0): dated price lists per customer, price group or default, activated by another user than the
 * one who prepared them; discount grid (maximum discount without approval) and promotions.
 */
@Service
@Transactional
public class PricingService {

  public record PriceLine(UUID itemId, BigDecimal unitPrice, String priceBasis) {
  }

  public record PriceListCommand(String code, String name, String priceGroup, UUID customerId, LocalDate validFrom,
      LocalDate validTo, List<PriceLine> prices) {
  }

  /** Resolved price of an item for a customer. */
  public record Price(UUID priceListId, String priceListCode, BigDecimal unitPrice, String priceBasis) {
  }

  private final JdbcTemplate jdbc;
  private final SalesSupport support;
  private final ItemCatalog items;
  private final PartnerDirectory partners;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final AuditTrail audit;

  PricingService(JdbcTemplate jdbc, SalesSupport support, ItemCatalog items, PartnerDirectory partners,
      AccessControl access, SegregationOfDuties sod, AuditTrail audit) {
    this.jdbc = jdbc;
    this.support = support;
    this.items = items;
    this.partners = partners;
    this.access = access;
    this.sod = sod;
    this.audit = audit;
  }

  public UUID createPriceList(UUID companyId, PriceListCommand c) {
    access.require("sales:pricelist:create");
    if (c.validFrom() == null || c.code() == null || c.code().isBlank()) {
      throw new BusinessException("SAL_PRICELIST_INVALID");
    }
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO sales.price_list (id, company_id, code, name, price_group, customer_id, valid_from, "
        + "valid_to, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, c.code().trim(),
        c.name(), blank(c.priceGroup()), c.customerId(), c.validFrom(), c.validTo(), support.me(),
        Timestamp.from(Instant.now()));
    savePrices(id, c.prices());
    audit.record("sales", "PriceList", c.code(), "CREATE", null, Map.of("prices", c.prices().size()), null, companyId);
    return id;
  }

  public void updatePrices(UUID priceListId, List<PriceLine> prices) {
    access.require("sales:pricelist:update");
    Map<String, Object> pl = support.row("price_list", priceListId, true);
    if (!"DRAFT".equals(pl.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "SAL_PRICELIST_NOT_DRAFT", pl.get("code"));
    }
    jdbc.update("DELETE FROM sales.price WHERE price_list_id = ?", priceListId);
    savePrices(priceListId, prices);
  }

  private void savePrices(UUID priceListId, List<PriceLine> prices) {
    for (PriceLine p : prices) {
      items.requireUsable(p.itemId());
      jdbc.update("INSERT INTO sales.price (price_list_id, item_id, unit_price, price_basis) VALUES (?, ?, ?, ?)",
          priceListId, p.itemId(), p.unitPrice(), p.priceBasis() == null ? "PRIMARY" : p.priceBasis());
    }
  }

  /** Activation by another user than the author (separation price setting / order entry). */
  public void activate(UUID priceListId) {
    access.require("sales:pricelist:validate");
    Map<String, Object> pl = support.row("price_list", priceListId, true);
    if (!"DRAFT".equals(pl.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "SAL_PRICELIST_NOT_DRAFT", pl.get("code"));
    }
    sod.assertDistinct("O2C_PRICELIST_APPROVAL", (String) pl.get("created_by"), support.me());
    jdbc.update("UPDATE sales.price_list SET status = 'ACTIVE', approved_by = ?, approved_at = ?, "
        + "version = version + 1 WHERE id = ?", support.me(), Timestamp.from(Instant.now()), priceListId);
    audit.record("sales", "PriceList", (String) pl.get("code"), "ACTIVATE", Map.of("status", "DRAFT"),
        Map.of("status", "ACTIVE"), null, (UUID) pl.get("company_id"));
  }

  /** Customer list first, then the customer's price group, then the default list (no group, no customer). */
  @Transactional(readOnly = true)
  public Optional<Price> resolve(UUID companyId, UUID customerId, UUID itemId, LocalDate date) {
    String group = partners.find(customerId).map(PartnerDirectory.PartnerView::priceGroup).orElse(null);
    return jdbc.queryForList("""
        SELECT pl.id, pl.code, p.unit_price, p.price_basis FROM sales.price_list pl
        JOIN sales.price p ON p.price_list_id = pl.id
        WHERE pl.company_id = ? AND pl.status = 'ACTIVE' AND p.item_id = ? AND pl.valid_from <= ?
          AND (pl.valid_to IS NULL OR pl.valid_to >= ?)
          AND (pl.customer_id = ? OR (pl.customer_id IS NULL AND (pl.price_group = ? OR pl.price_group IS NULL)))
        ORDER BY CASE WHEN pl.customer_id IS NOT NULL THEN 0 WHEN pl.price_group IS NOT NULL THEN 1 ELSE 2 END,
                 pl.valid_from DESC
        LIMIT 1
        """, companyId, itemId, date, date, customerId, group).stream().findFirst()
        .map(r -> new Price((UUID) r.get("id"), (String) r.get("code"), (BigDecimal) r.get("unit_price"),
            (String) r.get("price_basis")));
  }

  /** Maximum discount of the grid for the customer's price group and the item (most specific rule). */
  @Transactional(readOnly = true)
  public BigDecimal maxDiscount(UUID companyId, UUID customerId, UUID itemId, LocalDate date) {
    String group = partners.find(customerId).map(PartnerDirectory.PartnerView::priceGroup).orElse(null);
    return jdbc.queryForList("""
        SELECT max_pct FROM sales.discount_rule WHERE company_id = ? AND valid_from <= ?
          AND (valid_to IS NULL OR valid_to >= ?) AND (item_id IS NULL OR item_id = ?)
          AND (price_group IS NULL OR price_group = ?)
        ORDER BY (item_id IS NOT NULL)::int + (price_group IS NOT NULL)::int DESC LIMIT 1
        """, BigDecimal.class, companyId, date, date, itemId, group).stream().findFirst().orElse(BigDecimal.ZERO);
  }

  @Transactional(readOnly = true)
  public Optional<Map<String, Object>> promotion(UUID companyId, UUID itemId, LocalDate date) {
    return jdbc.queryForList("SELECT * FROM sales.promotion WHERE company_id = ? AND item_id = ? AND valid_from <= ? "
        + "AND valid_to >= ? ORDER BY pct DESC LIMIT 1", companyId, itemId, date, date).stream().findFirst();
  }

  public UUID addDiscountRule(UUID companyId, String priceGroup, UUID itemId, BigDecimal maxPct, LocalDate validFrom,
      LocalDate validTo) {
    access.require("sales:pricelist:update");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO sales.discount_rule (id, company_id, price_group, item_id, max_pct, valid_from, valid_to, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, blank(priceGroup), itemId,
        maxPct, validFrom == null ? LocalDate.now() : validFrom, validTo, support.me(), Timestamp.from(Instant.now()));
    audit.record("sales", "DiscountRule", id.toString(), "CREATE", null, Map.of("max", maxPct.toPlainString()), null,
        companyId);
    return id;
  }

  public UUID addPromotion(UUID companyId, String code, String label, UUID itemId, BigDecimal pct, LocalDate from,
      LocalDate to) {
    access.require("sales:pricelist:update");
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO sales.promotion (id, company_id, code, label, item_id, pct, valid_from, valid_to, "
        + "created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, companyId, code, label, itemId, pct,
        from, to, support.me(), Timestamp.from(Instant.now()));
    audit.record("sales", "Promotion", code, "CREATE", null, Map.of("pct", pct.toPlainString()), null, companyId);
    return id;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> priceLists(UUID companyId, int page, int size) {
    access.require("sales:pricelist:read");
    return support.page("SELECT pl.*, (SELECT count(*) FROM sales.price p WHERE p.price_list_id = pl.id) AS prices",
        "FROM sales.price_list pl WHERE pl.company_id = ?", "ORDER BY pl.valid_from DESC, pl.code",
        new Object[] {companyId}, page, size);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> priceList(UUID id) {
    access.require("sales:pricelist:read");
    Map<String, Object> pl = new LinkedHashMap<>(support.row("price_list", id, false));
    List<Map<String, Object>> prices = new java.util.ArrayList<>();
    for (Map<String, Object> p : jdbc.queryForList("SELECT * FROM sales.price WHERE price_list_id = ?", id)) {
      Map<String, Object> m = new LinkedHashMap<>(p);
      items.find((UUID) p.get("item_id")).ifPresent(i -> {
        m.put("item_code", i.code());
        m.put("item_name", i.nameFr());
      });
      prices.add(m);
    }
    pl.put("prices", prices);
    return pl;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> grid(UUID companyId) {
    access.require("sales:pricelist:read");
    return Map.of("discounts", jdbc.queryForList("SELECT * FROM sales.discount_rule WHERE company_id = ? ORDER BY "
        + "valid_from DESC", companyId), "promotions", jdbc.queryForList("SELECT * FROM sales.promotion WHERE "
        + "company_id = ? ORDER BY valid_from DESC", companyId));
  }

  private static String blank(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }
}
