package dz.dnd.erp.warehouse.internal;

import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** GS1-128 logistic labels: an SSCC per logistic unit, printable as ZPL (thermal printers) or PDF. */
@Service
@Transactional
public class LabelService {

  public record LabelCommand(UUID lotId, BigDecimal qtyPrimary, BigDecimal netWeight) {
  }

  private final JdbcTemplate jdbc;
  private final WmsSupport support;
  private final StockService stock;
  private final ItemCatalog items;
  private final Parameters parameters;
  private final AccessControl access;
  private final AuditTrail audit;

  LabelService(JdbcTemplate jdbc, WmsSupport support, StockService stock, ItemCatalog items, Parameters parameters,
      AccessControl access, AuditTrail audit) {
    this.jdbc = jdbc;
    this.support = support;
    this.stock = stock;
    this.items = items;
    this.parameters = parameters;
    this.access = access;
    this.audit = audit;
  }

  public Map<String, Object> create(UUID companyId, LabelCommand c) {
    access.require("warehouse:label:create");
    StockService.LotView lot = stock.lot(c.lotId()).filter(l -> l.companyId().equals(companyId))
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Lot", c.lotId()));
    ItemCatalog.ItemView item = items.requireUsable(lot.itemId());
    if (c.qtyPrimary() == null || c.qtyPrimary().signum() <= 0) {
      throw new BusinessException("WMS_QTY_EXCEEDED", String.valueOf(c.qtyPrimary()), "0");
    }
    long serial = jdbc.queryForObject("SELECT nextval('warehouse.sscc_serial')", Long.class);
    String sscc = Gs1.sscc(parameters.string("warehouse.sscc-extension", companyId, "3"),
        parameters.string("warehouse.gs1-company-prefix", companyId, "6130000"), serial);
    String data = Gs1.elementString(sscc, lot.expiryDate(), c.netWeight(), item.code(), lot.lotNumber());
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO warehouse.logistic_label (id, company_id, sscc, item_id, lot_id, lot_number, expiry_date, "
        + "qty_primary, net_weight, gs1_data, printed_by, printed_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id,
        companyId, sscc, item.id(), lot.id(), lot.lotNumber(), lot.expiryDate(), c.qtyPrimary(), c.netWeight(), data,
        support.me(), Timestamp.from(Instant.now()));
    audit.record("warehouse", "Label", sscc, "PRINT", null, Map.of("lot", lot.lotNumber()), null, companyId);
    return get(id);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID id) {
    access.require("warehouse:label:read");
    Map<String, Object> l = new java.util.LinkedHashMap<>(support.row("logistic_label", id, false));
    l.put("human_readable", Gs1.humanReadable((String) l.get("gs1_data")));
    return l;
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, UUID lotId, int page, int size) {
    access.require("warehouse:label:read");
    String lot = lotId == null ? "" : lotId.toString();
    return support.page("SELECT *", "FROM warehouse.logistic_label WHERE company_id = ? AND (? = '' OR "
        + "CAST(lot_id AS TEXT) = ?)", "ORDER BY printed_at DESC", new Object[] {companyId, lot, lot}, page, size);
  }

  /** ZPL II for 4×6" thermal printers: GS1-128 (FNC1 = >8) and the human-readable lines. */
  @Transactional(readOnly = true)
  public String zpl(UUID id) {
    Map<String, Object> l = get(id);
    ItemCatalog.ItemView item = items.find((UUID) l.get("item_id")).orElseThrow();
    String data = ((String) l.get("gs1_data")).replace(String.valueOf(Gs1.GS), ">8");
    return "^XA^CI28\n"
        + "^FO40,40^A0N,40,40^FD" + zplText(item.nameFr()) + "^FS\n"
        + "^FO40,95^A0N,30,30^FDArticle : " + zplText(item.code()) + "   Lot : " + zplText((String) l.get("lot_number"))
        + "^FS\n"
        + "^FO40,135^A0N,30,30^FDDLC/DDM : " + (l.get("expiry_date") == null ? "-" : l.get("expiry_date"))
        + "   Qté : " + plain(l.get("qty_primary")) + " " + item.stockUom() + "   Poids net : "
        + plain(l.get("net_weight")) + " kg^FS\n"
        + "^FO40,200^BY3^BCN,220,N,N,N^FD>:>8" + data + "^FS\n"
        + "^FO40,440^A0N,28,28^FD" + l.get("human_readable") + "^FS\n"
        + "^FO40,490^A0N,48,48^FDSSCC " + l.get("sscc") + "^FS\n"
        + "^XZ\n";
  }

  private static String zplText(String s) {
    return s == null ? "" : s.replace("^", " ").replace("~", " ");
  }

  private static String plain(Object o) {
    return o instanceof BigDecimal b ? b.stripTrailingZeros().toPlainString() : "-";
  }

  /** A6 landscape PDF with the barcode drawn from the Code 128 modules. */
  @Transactional(readOnly = true)
  public byte[] pdf(UUID id) {
    Map<String, Object> l = get(id);
    ItemCatalog.ItemView item = items.find((UUID) l.get("item_id")).orElseThrow();
    SimplePdf pdf = new SimplePdf(420, 298);
    pdf.text(20, 268, 16, true, item.nameFr());
    pdf.text(20, 248, 10, false, "Article : " + item.code() + "    Lot : " + l.get("lot_number"));
    Object expiry = l.get("expiry_date");
    pdf.text(20, 233, 10, false, "DLC/DDM : " + (expiry == null ? "-" : LocalDate.parse(expiry.toString())
        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))) + "    Qté : " + plain(l.get("qty_primary")) + " "
        + item.stockUom() + "    Poids net : " + plain(l.get("net_weight")) + " kg");
    pdf.line(20, 222, 400, 222);
    List<Integer> modules = Gs1.modules(Gs1.code128((String) l.get("gs1_data")));
    int total = modules.stream().mapToInt(Integer::intValue).sum();
    double unit = Math.min(1.2, 380.0 / (total + 20));
    double x = 20 + 10 * unit;
    boolean bar = true;
    for (int w : modules) {
      if (bar) {
        pdf.rect(x, 80, w * unit, 130);
      }
      x += w * unit;
      bar = !bar;
    }
    pdf.text(20, 62, 9, false, (String) l.get("human_readable"));
    pdf.text(20, 30, 18, true, "SSCC " + l.get("sscc"));
    return pdf.toBytes();
  }
}
