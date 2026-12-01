package dz.dnd.erp.sales.internal;

import dz.dnd.erp.sales.CustomerAccounts;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class CustomerAccountsService implements CustomerAccounts {

  private final JdbcTemplate jdbc;
  private final PricingService pricing;
  private final dz.dnd.erp.masterdata.ItemCatalog items;

  CustomerAccountsService(JdbcTemplate jdbc, PricingService pricing, dz.dnd.erp.masterdata.ItemCatalog items) {
    this.jdbc = jdbc;
    this.pricing = pricing;
    this.items = items;
  }

  @Override
  public List<CatalogueItem> catalogue(UUID companyId, UUID customerId) {
    java.time.LocalDate today = java.time.LocalDate.now();
    List<CatalogueItem> out = new java.util.ArrayList<>();
    for (UUID itemId : jdbc.queryForList("SELECT DISTINCT p.item_id FROM sales.price p JOIN sales.price_list pl ON "
        + "pl.id = p.price_list_id WHERE pl.company_id = ? AND pl.status = 'ACTIVE' AND pl.valid_from <= ? AND "
        + "(pl.valid_to IS NULL OR pl.valid_to >= ?) AND (pl.customer_id IS NULL OR pl.customer_id = ?)", UUID.class,
        companyId, today, today, customerId)) {
      pricing.resolve(companyId, customerId, itemId, today).ifPresent(p -> items.find(itemId).ifPresent(i ->
          out.add(new CatalogueItem(itemId, i.code(), i.nameFr(), i.stockUom(), p.unitPrice(), p.priceBasis()))));
    }
    out.sort(java.util.Comparator.comparing(CatalogueItem::code));
    return out;
  }

  @Override
  public List<OrderSummary> ordersOf(UUID companyId, UUID customerId, int page, int size) {
    int s = Math.min(Math.max(size, 1), 500);
    return jdbc.query("SELECT id, number, order_date, status, customer_reference, total_gross FROM sales.sales_order "
        + "WHERE company_id = ? AND customer_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?", (rs, i) ->
          new OrderSummary(rs.getObject("id", UUID.class), rs.getString("number"),
              rs.getObject("order_date", java.time.LocalDate.class), rs.getString("status"),
              rs.getString("customer_reference"), rs.getBigDecimal("total_gross")), companyId, customerId, s,
          (long) Math.max(page, 0) * s);
  }

  @Override
  public long countOrdersOf(UUID companyId, UUID customerId) {
    return jdbc.queryForObject("SELECT count(*) FROM sales.sales_order WHERE company_id = ? AND customer_id = ?",
        Long.class, companyId, customerId);
  }

  @Override
  public Optional<UUID> customerOfOrder(UUID orderId) {
    return jdbc.queryForList("SELECT customer_id FROM sales.sales_order WHERE id = ?", UUID.class, orderId).stream()
        .findFirst();
  }

  @Override
  public List<InvoiceSummary> invoicesOf(UUID companyId, UUID customerId) {
    return jdbc.query("SELECT id, number, invoice_date, due_date, gross, gross - credited - paid AS open, status FROM "
        + "sales.invoice WHERE company_id = ? AND customer_id = ? ORDER BY invoice_date DESC", (rs, i) ->
          new InvoiceSummary(rs.getObject("id", UUID.class), rs.getString("number"),
              rs.getObject("invoice_date", java.time.LocalDate.class),
              rs.getObject("due_date", java.time.LocalDate.class),
              rs.getBigDecimal("gross"), rs.getBigDecimal("open") == null ? BigDecimal.ZERO : rs.getBigDecimal("open"),
              rs.getString("status")), companyId, customerId);
  }
}
