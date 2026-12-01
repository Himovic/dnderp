package dz.dnd.erp.sales.internal;

import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.sales.SalesDeliveries;
import dz.dnd.erp.sales.SalesEvents;
import dz.dnd.erp.warehouse.WarehouseEvents;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Delivery notes (BL): created from the warehouse shipment of a sales order; the proof of delivery (POD — BL
 * signed by the customer, scanned) is mandatory before invoicing (O2C PCI 4).
 */
@Service("salesDeliveryService")
@Transactional
public class DeliveryService implements SalesDeliveries {

  private final JdbcTemplate jdbc;
  private final SalesSupport support;
  private final ItemCatalog items;
  private final PartnerDirectory partners;
  private final AccessControl access;
  private final DocumentStore documents;
  private final Parameters parameters;
  private final NumberingService numbering;
  private final AuditTrail audit;
  private final ApplicationEventPublisher events;

  DeliveryService(JdbcTemplate jdbc, SalesSupport support, ItemCatalog items, PartnerDirectory partners,
      AccessControl access, DocumentStore documents, Parameters parameters, NumberingService numbering,
      AuditTrail audit, ApplicationEventPublisher events) {
    this.jdbc = jdbc;
    this.support = support;
    this.items = items;
    this.partners = partners;
    this.access = access;
    this.documents = documents;
    this.parameters = parameters;
    this.numbering = numbering;
    this.audit = audit;
    this.events = events;
  }

  @EventListener
  void on(WarehouseEvents.Shipped e) {
    if (!OrderService.SOURCE.equals(e.sourceType())) {
      return;
    }
    UUID orderId = UUID.fromString(e.sourceId());
    Map<String, Object> o = support.row("sales_order", orderId, true);
    UUID id = UUID.randomUUID();
    String number = numbering.next(e.companyId(), "DELIVERY_NOTE", LocalDate.now());
    BigDecimal cost = e.lines().stream().map(WarehouseEvents.ShippedLine::value).reduce(BigDecimal.ZERO,
        BigDecimal::add);
    jdbc.update("INSERT INTO sales.delivery (id, company_id, number, order_id, customer_id, pick_list_id, shipped_at, "
        + "cost_value) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, e.companyId(), number, orderId, o.get("customer_id"),
        e.pickListId(), Timestamp.from(Instant.now()), cost);
    for (WarehouseEvents.ShippedLine s : e.lines()) {
      BigDecimal remaining = s.qtyPrimary();
      BigDecimal weight = s.qtySecondary();
      for (Map<String, Object> l : jdbc.queryForList("SELECT * FROM sales.order_line WHERE order_id = ? AND item_id "
          + "= ? "
          + "AND delivered_primary < qty_primary ORDER BY line_no FOR UPDATE", orderId, s.itemId())) {
        if (remaining.signum() <= 0) {
          break;
        }
        BigDecimal open = ((BigDecimal) l.get("qty_primary")).subtract((BigDecimal) l.get("delivered_primary"));
        BigDecimal take = open.min(remaining);
        BigDecimal w = weight == null || s.qtyPrimary().signum() == 0 ? null : take.compareTo(remaining) == 0 ? weight
            : weight.multiply(take).divide(s.qtyPrimary(), 3, java.math.RoundingMode.HALF_UP);
        jdbc.update("INSERT INTO sales.delivery_line (id, delivery_id, order_line_id, item_id, lot_id, lot_number, "
            + "qty_primary, qty_secondary, accepted_primary) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), id,
            l.get("id"), s.itemId(), s.lotId(), s.lotNumber(), take, w, take);
        jdbc.update("UPDATE sales.order_line SET delivered_primary = delivered_primary + ?, delivered_secondary = "
            + "delivered_secondary + ? WHERE id = ?", take, w == null ? BigDecimal.ZERO : w, l.get("id"));
        remaining = remaining.subtract(take);
        if (w != null) {
          weight = weight.subtract(w);
        }
      }
    }
    Long open = jdbc.queryForObject("SELECT count(*) FROM sales.order_line WHERE order_id = ? AND delivered_primary < "
        + "qty_primary", Long.class, orderId);
    jdbc.update("UPDATE sales.sales_order SET status = ?, version = version + 1 WHERE id = ?",
        open == 0 ? "DELIVERED" : "PARTIALLY_DELIVERED", orderId);
    audit.record("sales", "Delivery", number, "SHIP", null, Map.of("order", o.get("number"), "pickList",
        e.number()), null, e.companyId());
    events.publishEvent(new SalesEvents.DeliveryCreated(e.companyId(), id, number, orderId,
        (UUID) o.get("customer_id")));
  }

  /**
   * Proof of delivery: name of the signatory on the BL and the scan of the signed BL (mandatory unless the
   * parameter {@code sales.pod.document-required} is false). Recorded by logistics (driver, storekeeper).
   */
  public Map<String, Object> recordPod(UUID deliveryId, String signedBy, String remarks, String filename,
      String contentType, byte[] scan) {
    access.require("logistics:delivery:update");
    Map<String, Object> d = support.row("delivery", deliveryId, true);
    if (!"SHIPPED".equals(d.get("status"))) {
      throw new BusinessException(HttpStatus.CONFLICT, "SAL_DELIVERY_STATUS_INVALID", d.get("number"), d.get("status"));
    }
    UUID company = (UUID) d.get("company_id");
    if (signedBy == null || signedBy.isBlank()) {
      throw new BusinessException("SAL_POD_SIGNATORY_REQUIRED");
    }
    boolean required = parameters.bool("sales.pod.document-required", company, true);
    if (scan != null && scan.length > 0) {
      documents.attach(company, "Delivery", deliveryId.toString(), "POD", "BL émargé " + d.get("number"),
          filename == null ? "pod.pdf" : filename, contentType == null ? "application/pdf" : contentType, scan);
    } else if (required && !documents.hasDocument("Delivery", deliveryId.toString(), "POD")) {
      throw new BusinessException("O2C_PCI_4_POD_REQUIRED", d.get("number"));
    }
    jdbc.update("UPDATE sales.delivery SET status = 'DELIVERED', pod_signed_by = ?, pod_recorded_by = ?, pod_at = ?, "
        + "pod_remarks = ? WHERE id = ?", signedBy.trim(), support.me(), Timestamp.from(Instant.now()), remarks,
        deliveryId);
    audit.record("sales", "Delivery", (String) d.get("number"), "POD", Map.of("status", "SHIPPED"),
        Map.of("status", "DELIVERED", "signedBy", signedBy), remarks, company);
    return get(deliveryId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID deliveryId) {
    access.require("sales:delivery:read");
    Map<String, Object> d = new LinkedHashMap<>(support.row("delivery", deliveryId, false));
    partners.find((UUID) d.get("customer_id")).ifPresent(p -> d.put("customer_name", p.legalName()));
    d.put("order_number", jdbc.queryForObject("SELECT number FROM sales.sales_order WHERE id = ?", String.class,
        d.get("order_id")));
    List<Map<String, Object>> lines = new ArrayList<>();
    for (Map<String, Object> l : jdbc.queryForList("SELECT * FROM sales.delivery_line WHERE delivery_id = ?",
        deliveryId)) {
      Map<String, Object> m = new LinkedHashMap<>(l);
      items.find((UUID) l.get("item_id")).ifPresent(i -> {
        m.put("item_code", i.code());
        m.put("item_name", i.nameFr());
      });
      lines.add(m);
    }
    d.put("lines", lines);
    d.put("documents", access.has("platform:dms:read") ? documents.list("Delivery", deliveryId.toString())
        : List.of());
    return d;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, String status, int page, int size) {
    access.require("sales:delivery:read");
    String st = status == null ? "" : status;
    PageResponse<Map<String, Object>> p = support.page("SELECT d.*, o.number AS order_number", "FROM sales.delivery d "
        + "JOIN sales.sales_order o ON o.id = d.order_id WHERE d.company_id = ? AND (? = '' OR d.status = ?)",
        "ORDER BY d.shipped_at DESC", new Object[] {companyId, st, st}, page, size);
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Map<String, Object> r : p.content()) {
      Map<String, Object> m = new LinkedHashMap<>(r);
      partners.find((UUID) r.get("customer_id")).ifPresent(c -> m.put("customer_name", c.legalName()));
      rows.add(m);
    }
    return new PageResponse<>(rows, p.page(), p.size(), p.totalElements(), p.totalPages());
  }

  // ------------------------------------------------------------------ SalesDeliveries (logistics)

  @Override
  @Transactional(readOnly = true)
  public List<DeliveryView> deliveriesToRoute(UUID companyId) {
    return jdbc.queryForList("SELECT d.*, o.number AS order_number, o.delivery_address FROM sales.delivery d JOIN "
        + "sales.sales_order o ON o.id = d.order_id WHERE d.company_id = ? AND d.status = 'SHIPPED' ORDER BY "
        + "d.shipped_at", companyId).stream().map(this::view).toList();
  }

  @Override
  @Transactional(readOnly = true)
  public java.util.Optional<DeliveryView> delivery(UUID deliveryId) {
    return jdbc.queryForList("SELECT d.*, o.number AS order_number, o.delivery_address FROM sales.delivery d JOIN "
        + "sales.sales_order o ON o.id = d.order_id WHERE d.id = ?", deliveryId).stream().findFirst().map(this::view);
  }

  private DeliveryView view(Map<String, Object> r) {
    UUID customer = (UUID) r.get("customer_id");
    return new DeliveryView((UUID) r.get("id"), (UUID) r.get("company_id"), (String) r.get("number"),
        (String) r.get("order_number"), customer, partners.find(customer).map(PartnerDirectory.PartnerView::legalName)
            .orElse(""), (String) r.get("delivery_address"), (String) r.get("status"));
  }

  @Override
  public void confirmDelivery(UUID deliveryId, String signedBy, String remarks, String filename, String contentType,
      byte[] scan) {
    recordPod(deliveryId, signedBy, remarks, filename, contentType, scan);
  }
}
