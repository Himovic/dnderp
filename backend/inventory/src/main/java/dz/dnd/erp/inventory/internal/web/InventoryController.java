package dz.dnd.erp.inventory.internal.web;

import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.inventory.internal.CountService;
import dz.dnd.erp.inventory.internal.InventoryQueries;
import dz.dnd.erp.inventory.internal.LotService;
import dz.dnd.erp.inventory.internal.TransferService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory")
@Tag(name = "Inventory", description = "Stock, lots, FEFO allocation, transfers, counts, valuation")
class InventoryController {

  private final InventoryQueries queries;
  private final LotService lots;
  private final TransferService transfers;
  private final CountService counts;
  private final StockService stock;

  InventoryController(InventoryQueries queries, LotService lots, TransferService transfers, CountService counts,
      StockService stock) {
    this.queries = queries;
    this.lots = lots;
    this.transfers = transfers;
    this.counts = counts;
    this.stock = stock;
  }

  record Reason(String reason) {
  }

  record Comment(String comment) {
  }

  record ScrapCommand(UUID locationId, BigDecimal qtyPrimary, BigDecimal qtySecondary, String costCenter,
      String reason) {
  }

  record IssueCommand(UUID itemId, UUID lotId, UUID locationId, BigDecimal qtyPrimary, BigDecimal qtySecondary,
      String expenseAccount, String costCenter, String reason) {
  }

  record RelocateCommand(UUID itemId, UUID lotId, UUID fromLocation, UUID toLocation, BigDecimal qtyPrimary,
      BigDecimal qtySecondary) {
  }

  record TransferCommand(UUID fromWarehouse, UUID toLocation, String vehicle,
      List<TransferService.TransferLine> lines) {
  }

  record TransferReceipt(List<TransferService.ReceivedLine> lines, String costCenter, String reason) {
  }

  record CountCommand(UUID warehouseId, String zoneCode, String kind, Boolean blind) {
  }

  record CountEntries(List<CountService.CountEntry> entries) {
  }

  record CostCenter(String costCenter) {
  }

  // ---- stock and movements

  @GetMapping("/companies/{companyId}/stock")
  PageResponse<Map<String, Object>> stock(@PathVariable UUID companyId, @RequestParam(required = false) UUID itemId,
      @RequestParam(required = false) UUID warehouseId, @RequestParam(required = false) UUID locationId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return queries.stock(companyId, itemId, warehouseId, locationId, page, size);
  }

  @GetMapping("/companies/{companyId}/available")
  @Operation(summary = "Allocatable stock of an item in FEFO order")
  List<StockService.StockLine> available(@PathVariable UUID companyId, @RequestParam UUID itemId) {
    queries.requireRead();
    return stock.available(companyId, itemId);
  }

  @GetMapping("/companies/{companyId}/locations/by-code")
  @Operation(summary = "Resolve a scanned or typed location code")
  dz.dnd.erp.masterdata.LogisticsDirectory.LocationView location(@PathVariable UUID companyId,
      @RequestParam String code) {
    return queries.locationByCode(companyId, code);
  }

  @GetMapping("/companies/{companyId}/movements")
  PageResponse<Map<String, Object>> movements(@PathVariable UUID companyId,
      @RequestParam(required = false) UUID itemId, @RequestParam(required = false) String type,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return queries.movements(companyId, itemId, type, page, size);
  }

  @PostMapping("/companies/{companyId}/issues")
  @Operation(summary = "Issue a lot to a cost centre (consumption, posted)")
  Map<String, Object> issue(@PathVariable UUID companyId, @RequestBody IssueCommand c) {
    return queries.issueToCostCenter(companyId, c.itemId(), c.lotId(), c.locationId(), c.qtyPrimary(),
        c.qtySecondary(), c.expenseAccount(), c.costCenter(), c.reason());
  }

  @PostMapping("/companies/{companyId}/relocations")
  void relocate(@PathVariable UUID companyId, @RequestBody RelocateCommand c) {
    queries.relocate(companyId, c.itemId(), c.lotId(), c.fromLocation(), c.toLocation(), c.qtyPrimary(),
        c.qtySecondary());
  }

  @GetMapping("/companies/{companyId}/valuation")
  PageResponse<Map<String, Object>> valuation(@PathVariable UUID companyId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return queries.valuation(companyId, page, size);
  }

  @GetMapping("/companies/{companyId}/valuation/accounts")
  @Operation(summary = "Stock value per stock account compared with the ledger")
  List<Map<String, Object>> valuationByAccount(@PathVariable UUID companyId) {
    return queries.valuationByAccount(companyId);
  }

  // ---- lots

  @GetMapping("/companies/{companyId}/lots")
  PageResponse<Map<String, Object>> lots(@PathVariable UUID companyId, @RequestParam(required = false) UUID itemId,
      @RequestParam(required = false) String status, @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return lots.lots(companyId, itemId, status, q, page, size);
  }

  @GetMapping("/companies/{companyId}/expiring")
  List<Map<String, Object>> expiring(@PathVariable UUID companyId, @RequestParam(required = false) Integer days) {
    return lots.expiring(companyId, days);
  }

  @GetMapping("/lots/{id}")
  @Operation(summary = "Lot traceability: origin, movements, stock, downstream documents")
  Map<String, Object> lot(@PathVariable UUID id) {
    return lots.trace(id);
  }

  @PostMapping("/lots/{id}/block")
  Map<String, Object> block(@PathVariable UUID id, @RequestBody Reason r) {
    lots.block(id, r.reason());
    return lots.trace(id);
  }

  @PostMapping("/lots/{id}/release")
  @Operation(summary = "Release validation (two distinct quality validators)")
  Map<String, Object> release(@PathVariable UUID id, @RequestBody(required = false) Comment c) {
    String result = lots.release(id, c == null ? null : c.comment());
    Map<String, Object> out = new java.util.LinkedHashMap<>(lots.trace(id));
    out.put("releaseResult", result);
    return out;
  }

  @PostMapping("/lots/{id}/non-conforming")
  Map<String, Object> nonConforming(@PathVariable UUID id, @RequestBody Reason r) {
    lots.declareNonConforming(id, r.reason());
    return lots.trace(id);
  }

  @PostMapping("/lots/{id}/scrap")
  Map<String, Object> scrap(@PathVariable UUID id, @RequestBody ScrapCommand c) {
    return Map.of("value", lots.scrap(id, c.locationId(), c.qtyPrimary(), c.qtySecondary(), c.costCenter(),
        c.reason()));
  }

  // ---- transfers (SCE-013)

  @GetMapping("/companies/{companyId}/transfers")
  PageResponse<Map<String, Object>> transfers(@PathVariable UUID companyId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return transfers.list(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/transfers")
  Map<String, Object> createTransfer(@PathVariable UUID companyId, @RequestBody TransferCommand c) {
    return transfers.get(transfers.create(companyId, c.fromWarehouse(), c.toLocation(), c.vehicle(), c.lines()));
  }

  @GetMapping("/transfers/{id}")
  Map<String, Object> transfer(@PathVariable UUID id) {
    return transfers.get(id);
  }

  @PostMapping("/transfers/{id}/ship")
  Map<String, Object> ship(@PathVariable UUID id) {
    return transfers.ship(id);
  }

  @PostMapping("/transfers/{id}/receive")
  Map<String, Object> receiveTransfer(@PathVariable UUID id, @RequestBody(required = false) TransferReceipt c) {
    return c == null ? transfers.receive(id, List.of(), null, null)
        : transfers.receive(id, c.lines(), c.costCenter(), c.reason());
  }

  // ---- counts (SCE-014, SCE-022)

  @GetMapping("/companies/{companyId}/counts")
  PageResponse<Map<String, Object>> counts(@PathVariable UUID companyId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return counts.list(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/counts")
  Map<String, Object> openCount(@PathVariable UUID companyId, @RequestBody CountCommand c) {
    return counts.get(counts.open(companyId, c.warehouseId(), c.zoneCode(), c.kind(),
        c.blind() == null || c.blind()));
  }

  @GetMapping("/counts/{id}")
  Map<String, Object> count(@PathVariable UUID id) {
    return counts.get(id);
  }

  @PostMapping("/counts/{id}/entries")
  @Operation(summary = "Counted quantities (idempotent on the client reference, for offline mobile sync)")
  Map<String, Object> countEntries(@PathVariable UUID id, @RequestBody CountEntries c) {
    return counts.record(id, c.entries());
  }

  @PostMapping("/counts/{id}/validate")
  Map<String, Object> validateCount(@PathVariable UUID id, @RequestBody(required = false) CostCenter c) {
    return counts.validate(id, c == null ? null : c.costCenter());
  }
}
