package dz.dnd.erp.livestock.internal.web;

import dz.dnd.erp.livestock.internal.LivestockService;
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
@RequestMapping("/api/v1/livestock")
@Tag(name = "Livestock", description = "Live animals: purchases, inspections, mortality, sales, slaughter")
class LivestockController {

  private final LivestockService livestock;

  LivestockController(LivestockService livestock) {
    this.livestock = livestock;
  }

  record Pen(String code, String name, int capacity) {
  }

  record Weight(BigDecimal weight) {
  }

  record Inspection(String result, String notes, Integer withdrawalDays) {
  }

  record Death(String reason, String costCenter) {
  }

  record Slaughter(UUID carcassItemId, List<LivestockService.SlaughterLine> lines) {
  }

  @GetMapping("/companies/{companyId}/pens")
  List<Map<String, Object>> pens(@PathVariable UUID companyId) {
    return livestock.pens(companyId);
  }

  @PostMapping("/companies/{companyId}/pens")
  List<Map<String, Object>> addPen(@PathVariable UUID companyId, @RequestBody Pen p) {
    livestock.addPen(companyId, p.code(), p.name(), p.capacity());
    return livestock.pens(companyId);
  }

  @GetMapping("/companies/{companyId}/animals")
  PageResponse<Map<String, Object>> animals(@PathVariable UUID companyId, @RequestParam(required = false) String status,
      @RequestParam(required = false) String tag, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return livestock.animals(companyId, status, tag, page, size);
  }

  @PostMapping("/companies/{companyId}/purchases")
  @Operation(summary = "Purchase of live animals (health certificate, tags, live weight price)")
  Map<String, Object> purchase(@PathVariable UUID companyId, @RequestBody LivestockService.PurchaseCommand c) {
    return Map.of("purchaseId", livestock.purchase(companyId, c));
  }

  @GetMapping("/animals/{id}")
  Map<String, Object> animal(@PathVariable UUID id) {
    return livestock.get(id);
  }

  @PostMapping("/animals/{id}/weighings")
  Map<String, Object> weigh(@PathVariable UUID id, @RequestBody Weight w) {
    return livestock.weigh(id, w.weight());
  }

  @PostMapping("/animals/{id}/inspections")
  Map<String, Object> inspect(@PathVariable UUID id, @RequestBody Inspection i) {
    return livestock.inspect(id, i.result(), i.notes(), i.withdrawalDays());
  }

  @PostMapping("/animals/{id}/death")
  Map<String, Object> death(@PathVariable UUID id, @RequestBody Death d) {
    return livestock.death(id, d.reason(), d.costCenter());
  }

  @GetMapping("/companies/{companyId}/slaughters")
  List<Map<String, Object>> slaughters(@PathVariable UUID companyId) {
    return livestock.slaughters(companyId);
  }

  @PostMapping("/companies/{companyId}/slaughters")
  @Operation(summary = "Slaughter batch: ante-mortem control, carcass lot in stock, carcass yield")
  Map<String, Object> slaughter(@PathVariable UUID companyId, @RequestBody Slaughter s) {
    return livestock.slaughter(companyId, s.carcassItemId(), s.lines());
  }

  @PostMapping("/companies/{companyId}/sales")
  Map<String, Object> sell(@PathVariable UUID companyId, @RequestBody LivestockService.SaleCommand c) {
    return livestock.sell(companyId, c);
  }
}
