package dz.dnd.erp.inventory.internal;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.masterdata.LogisticsDirectory;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ImportHandler;
import dz.dnd.erp.platform.api.Parameters;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Opening stock (go-live migration): one row per item × lot × location, valued at a unit cost on the
 * valuation basis of the item and posted against the counter account parameter. Idempotent on the
 * natural key item × lot × location: a row already taken over is left unchanged.
 */
@Component
class OpeningStockImportHandler implements ImportHandler {

  static final String SOURCE = "Opening";

  private final StockLedger stock;
  private final ItemCatalog items;
  private final LogisticsDirectory logistics;
  private final Ledger ledger;
  private final Parameters parameters;
  private final JdbcTemplate jdbc;

  OpeningStockImportHandler(StockLedger stock, ItemCatalog items, LogisticsDirectory logistics, Ledger ledger,
      Parameters parameters, JdbcTemplate jdbc) {
    this.stock = stock;
    this.items = items;
    this.logistics = logistics;
    this.ledger = ledger;
    this.parameters = parameters;
    this.jdbc = jdbc;
  }

  @Override
  public String objectType() {
    return "inventory.opening-stock";
  }

  @Override
  public String requiredPermission() {
    return "inventory:config:admin";
  }

  @Override
  public List<Column> columns() {
    return List.of(new Column("item_code", true, "Code article"), new Column("lot_number", false, "Numéro de lot"),
        new Column("expiry_date", false, "Date de péremption (AAAA-MM-JJ)"),
        new Column("location_code", true, "Code emplacement"),
        new Column("qty_primary", true, "Quantité (unité de stock)"),
        new Column("qty_secondary", false, "Poids réel (kg)"),
        new Column("unit_cost", true, "Coût unitaire (DA) sur la base de valorisation de l’article"),
        new Column("stock_account", false, "Compte de stock (défaut : paramètre)"));
  }

  @Override
  public RowOutcome process(Map<String, String> row, Context context) {
    UUID company = context.companyId();
    if (company == null) {
      throw new RowRejected("companyId", "Société obligatoire");
    }
    ItemCatalog.ItemView item = items.findByCode(company, required(row, "item_code"))
        .orElseThrow(() -> new RowRejected("item_code", "Article inconnu"));
    LogisticsDirectory.LocationView location = logistics.locationByCode(company, required(row, "location_code"))
        .orElseThrow(() -> new RowRejected("location_code", "Emplacement inconnu"));
    String lot = row.get("lot_number") == null || row.get("lot_number").isBlank() ? "-" : row.get("lot_number").trim();
    String key = item.id() + "/" + lot + "/" + location.id();
    if (!jdbc.queryForList("SELECT 1 FROM inventory.movement WHERE source_type = ? AND source_id = ?", Integer.class,
        SOURCE, key).isEmpty()) {
      return RowOutcome.UNCHANGED;
    }
    BigDecimal primary = decimal(row, "qty_primary", true);
    BigDecimal secondary = decimal(row, "qty_secondary", false);
    BigDecimal unitCost = decimal(row, "unit_cost", true);
    BigDecimal basis = item.catchWeight() && secondary != null ? secondary : primary;
    BigDecimal value = basis.multiply(unitCost).setScale(2, RoundingMode.HALF_UP);
    String account = row.get("stock_account") == null || row.get("stock_account").isBlank()
        ? parameters.string("inventory.default-stock-account", company, "30") : row.get("stock_account").trim();
    try {
      stock.receive(new StockService.Receipt(company, item.id(), "-".equals(lot) ? null : lot,
          row.get("expiry_date") == null || row.get("expiry_date").isBlank() ? null
              : LocalDate.parse(row.get("expiry_date").trim()), null, location.id(), primary, secondary, value,
          account, "AVAILABLE", "OPENING", "Reprise", null, SOURCE, key));
      if (value.signum() > 0) {
        ledger.post(new Ledger.PostingRequest(company, "INVENTORY_OPENING", LocalDate.now(), "REPRISE-STOCK",
            "Reprise stock " + item.code() + " " + lot, null, null, Map.of("value", value),
            Map.of("stockAccount", account, "counterAccount",
                parameters.string("inventory.opening-counter-account", company, "471")), Map.of(), "inventory",
            SOURCE, key));
      }
    } catch (BusinessException e) {
      throw new RowRejected("item_code", e.getCode());
    }
    return RowOutcome.CREATED;
  }

  private static String required(Map<String, String> row, String key) {
    String v = row.get(key);
    if (v == null || v.isBlank()) {
      throw new RowRejected(key, "Obligatoire");
    }
    return v.trim();
  }

  private static BigDecimal decimal(Map<String, String> row, String key, boolean mandatory) {
    String v = row.get(key);
    if (v == null || v.isBlank()) {
      if (mandatory) {
        throw new RowRejected(key, "Obligatoire");
      }
      return null;
    }
    try {
      return new BigDecimal(v.trim().replace(',', '.').replace(" ", ""));
    } catch (NumberFormatException e) {
      throw new RowRejected(key, "Nombre invalide");
    }
  }
}
