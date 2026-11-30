package dz.dnd.erp.purchasing.internal;

import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.purchasing.PurchaseOrders;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implementation of the purchasing read API published to other modules. */
@Service
@Transactional(readOnly = true)
class PurchaseOrderDirectory implements PurchaseOrders {

  private final JdbcTemplate jdbc;
  private final OrderService orders;

  PurchaseOrderDirectory(JdbcTemplate jdbc, OrderService orders) {
    this.jdbc = jdbc;
    this.orders = orders;
  }

  @Override
  public Optional<OrderView> find(UUID orderId) {
    return jdbc.queryForList("SELECT o.*, r.cost_center FROM purchasing.purchase_order o JOIN purchasing.requisition r "
        + "ON r.id = o.requisition_id WHERE o.id = ?", orderId).stream().findFirst().map(this::view);
  }

  private OrderView view(Map<String, Object> o) {
    List<OrderLineView> lines = jdbc.queryForList("SELECT * FROM purchasing.po_line WHERE po_id = ? ORDER BY line_no",
        o.get("id")).stream().map(l -> {
          boolean bySecondary = "SECONDARY".equals(l.get("price_basis"));
          BigDecimal received = bySecondary ? (BigDecimal) l.get("received_secondary")
              : (BigDecimal) l.get("received_primary");
          return new OrderLineView((UUID) l.get("id"), (Integer) l.get("line_no"), (UUID) l.get("item_id"),
              (String) l.get("description"), (BigDecimal) l.get("qty_primary"), (BigDecimal) l.get("qty_secondary"),
              (BigDecimal) l.get("unit_price"), (String) l.get("price_basis"), (BigDecimal) l.get("received_primary"),
              (BigDecimal) l.get("received_secondary"),
              received.multiply((BigDecimal) l.get("unit_price")).setScale(2, RoundingMode.HALF_UP),
              (String) l.get("receipt_account"));
        }).toList();
    return new OrderView((UUID) o.get("id"), (UUID) o.get("company_id"), (String) o.get("number"),
        (UUID) o.get("supplier_id"), (String) o.get("currency"), PurchasingSupport.date(o, "order_date"),
        PurchasingSupport.date(o, "expected_date"), (String) o.get("status"), (BigDecimal) o.get("total_net"),
        (String) o.get("cost_center"), o.get("supplier_confirmed_at") != null, lines);
  }

  @Override
  public List<OrderView> ordersOfSupplier(UUID companyId, UUID supplierId, int page, int size) {
    int s = Math.min(Math.max(size, 1), 500);
    return jdbc.queryForList("SELECT o.*, r.cost_center FROM purchasing.purchase_order o JOIN purchasing.requisition r "
        + "ON r.id = o.requisition_id WHERE o.company_id = ? AND o.supplier_id = ? AND o.status <> 'CANCELLED' "
        + "ORDER BY o.created_at DESC LIMIT ? OFFSET ?", companyId, supplierId, s, (long) Math.max(page, 0) * s)
        .stream().map(this::view).toList();
  }

  @Override
  public long countOrdersOfSupplier(UUID companyId, UUID supplierId) {
    return jdbc.queryForObject("SELECT count(*) FROM purchasing.purchase_order WHERE company_id = ? AND "
        + "supplier_id = ? AND status <> 'CANCELLED'", Long.class, companyId, supplierId);
  }

  @Override
  public List<InvoiceView> invoicesOfSupplier(UUID companyId, UUID supplierId, int page, int size) {
    int s = Math.min(Math.max(size, 1), 500);
    return jdbc.queryForList("SELECT * FROM purchasing.supplier_invoice WHERE company_id = ? AND supplier_id = ? "
        + "AND status <> 'CANCELLED' ORDER BY invoice_date DESC LIMIT ? OFFSET ?", companyId, supplierId, s,
        (long) Math.max(page, 0) * s).stream().map(i -> new InvoiceView((UUID) i.get("id"), (String) i.get("number"),
            (String) i.get("kind"), (String) i.get("supplier_number"), (UUID) i.get("po_id"),
            PurchasingSupport.date(i, "invoice_date"), PurchasingSupport.date(i, "due_date"),
            (BigDecimal) i.get("gross"), (String) i.get("status"), (String) i.get("match_status"))).toList();
  }

  @Override
  @Transactional
  public void confirmBySupplier(UUID orderId, UUID supplierId) {
    OrderView order = find(orderId).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND",
        "PurchaseOrder", orderId));
    if (!order.supplierId().equals(supplierId)) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "PurchaseOrder", orderId);
    }
    orders.confirm(orderId);
  }
}
