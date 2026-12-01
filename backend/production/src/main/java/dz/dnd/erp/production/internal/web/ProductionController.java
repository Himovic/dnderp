package dz.dnd.erp.production.internal.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.production.internal.ProductionService;
import dz.dnd.erp.production.internal.ScaleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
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
@RequestMapping("/api/v1/production")
@Tag(name = "Production", description = "Work centres, BOMs, production orders, consumptions, declarations, closing")
class ProductionController {

  private final ProductionService production;
  private final ScaleService scales;

  ProductionController(ProductionService production, ScaleService scales) {
    this.production = production;
    this.scales = scales;
  }

  record Workcenter(String code, String name, BigDecimal hoursPerDay, BigDecimal costPerHour) {
  }

  record OrderCommand(UUID bomId, BigDecimal qty, LocalDate start, String costCenter) {
  }

  record Consume(UUID itemId, String lotNumber, UUID locationId, BigDecimal qtyPrimary, BigDecimal qtySecondary,
      UUID scaleReadingId) {
  }

  @GetMapping("/companies/{companyId}/workcenters")
  List<Map<String, Object>> workcenters(@PathVariable UUID companyId) {
    return production.workcenters(companyId);
  }

  @PostMapping("/companies/{companyId}/workcenters")
  List<Map<String, Object>> addWorkcenter(@PathVariable UUID companyId, @RequestBody Workcenter w) {
    production.addWorkcenter(companyId, w.code(), w.name(), w.hoursPerDay(), w.costPerHour());
    return production.workcenters(companyId);
  }

  @GetMapping("/companies/{companyId}/boms")
  List<Map<String, Object>> boms(@PathVariable UUID companyId) {
    return production.boms(companyId);
  }

  @PostMapping("/companies/{companyId}/boms")
  Map<String, Object> createBom(@PathVariable UUID companyId, @RequestBody ProductionService.BomCommand c) {
    return production.bom(production.createBom(companyId, c));
  }

  @GetMapping("/boms/{id}")
  Map<String, Object> bom(@PathVariable UUID id) {
    return production.bom(id);
  }

  @PostMapping("/boms/{id}/validate")
  @Operation(summary = "Validate a BOM (another user than its author)")
  Map<String, Object> validateBom(@PathVariable UUID id) {
    return production.validateBom(id);
  }

  @GetMapping("/companies/{companyId}/orders")
  PageResponse<Map<String, Object>> orders(@PathVariable UUID companyId, @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return production.list(companyId, status, page, size);
  }

  @PostMapping("/companies/{companyId}/orders")
  Map<String, Object> create(@PathVariable UUID companyId, @RequestBody OrderCommand c) {
    return production.get(production.createOrder(companyId, c.bomId(), c.qty(), c.start(), c.costCenter()));
  }

  record SubcontractCommand(UUID bomId, BigDecimal qty, LocalDate start, String costCenter, UUID subcontractorId,
      BigDecimal serviceUnitPrice, String reference) {
  }

  @PostMapping("/companies/{companyId}/subcontract-orders")
  @Operation(summary = "Subcontracting order: components issued to a validated supplier, service capitalised")
  Map<String, Object> subcontract(@PathVariable UUID companyId, @RequestBody SubcontractCommand c) {
    return production.get(production.createSubcontractOrder(companyId, c.bomId(), c.qty(), c.start(), c.costCenter(),
        c.subcontractorId(), c.serviceUnitPrice(), c.reference()));
  }

  record ScaleCommand(String code, String name, UUID workcenterId, BigDecimal capacityKg, LocalDate calibratedOn,
      Integer calibrationDays) {
  }

  record Reading(BigDecimal grossKg, BigDecimal tareKg, boolean stable) {
  }

  @GetMapping("/companies/{companyId}/scales")
  List<Map<String, Object>> scales(@PathVariable UUID companyId) {
    return scales.scales(companyId);
  }

  @PostMapping("/companies/{companyId}/scales")
  Map<String, Object> addScale(@PathVariable UUID companyId, @RequestBody ScaleCommand c) {
    return Map.of("id", scales.addScale(companyId, c.code(), c.name(), c.workcenterId(), c.capacityKg(),
        c.calibratedOn(), c.calibrationDays()));
  }

  @PostMapping("/scales/{id}/calibration")
  @Operation(summary = "Record a calibration certificate (restarts the calibration period)")
  void calibrate(@PathVariable UUID id, @RequestParam LocalDate on) {
    scales.calibrate(id, on);
  }

  @PostMapping("/scales/{id}/readings")
  @Operation(summary = "Reading pushed by the scale gateway: stable, within capacity, calibration not overdue")
  Map<String, Object> reading(@PathVariable UUID id, @RequestBody Reading r) {
    return Map.of("id", scales.record(id, r.grossKg(), r.tareKg(), r.stable()));
  }

  @GetMapping("/scales/{id}/readings")
  PageResponse<Map<String, Object>> readings(@PathVariable UUID id,
      @RequestParam(defaultValue = "true") boolean unusedOnly, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return scales.readings(id, unusedOnly, page, size);
  }

  @GetMapping("/orders/{id}")
  Map<String, Object> order(@PathVariable UUID id) {
    return production.get(id);
  }

  @PostMapping("/orders/{id}/release")
  @Operation(summary = "Launch: component availability (PCI 2), FEFO reservation, another user than the creator")
  Map<String, Object> release(@PathVariable UUID id) {
    return production.release(id);
  }

  @PostMapping("/orders/{id}/consumptions")
  Map<String, Object> consume(@PathVariable UUID id, @RequestBody Consume c) {
    return production.consume(id, c.itemId(), c.lotNumber(), c.locationId(), c.qtyPrimary(), c.qtySecondary(),
        c.scaleReadingId());
  }

  @PostMapping("/orders/{id}/declarations")
  Map<String, Object> declare(@PathVariable UUID id, @RequestBody ProductionService.Declaration d) {
    return production.declare(id, d);
  }

  @PostMapping("/orders/{id}/complete")
  Map<String, Object> complete(@PathVariable UUID id) {
    return production.complete(id);
  }

  @PostMapping("/orders/{id}/close")
  @Operation(summary = "Financial closing by management control: yield and variance (PCI 6)")
  Map<String, Object> close(@PathVariable UUID id) {
    return production.close(id);
  }

  @GetMapping("/lots/{lotId}/genealogy")
  Map<String, Object> genealogy(@PathVariable UUID lotId) {
    return production.genealogy(lotId);
  }

  @GetMapping("/companies/{companyId}/yields")
  List<Map<String, Object>> yields(@PathVariable UUID companyId, @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to) {
    return production.yields(companyId, from, to);
  }
}
