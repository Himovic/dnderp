package dz.dnd.erp.assets.internal.web;

import dz.dnd.erp.assets.internal.AssetService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assets")
@Tag(name = "Fixed assets", description = "Register, depreciation, transfers, disposals, physical inventory")
class AssetController {

  private final AssetService assets;

  AssetController(AssetService assets) {
    this.assets = assets;
  }

  record CategoryCommand(String label, String assetAccount, String depreciationAccount, String method,
      int usefulLifeMonths, BigDecimal decliningCoefficient) {
  }

  record TransferCommand(UUID siteId, String location, String costCenter, LocalDate date) {
  }

  record DisposalCommand(LocalDate date, BigDecimal proceeds, UUID buyerId, String reason) {
  }

  record CampaignCommand(String label, UUID siteId) {
  }

  record ScanCommand(String label, String location) {
  }

  @GetMapping("/categories")
  List<Map<String, Object>> categories() {
    return assets.categories();
  }

  @PutMapping("/categories/{code}")
  void saveCategory(@PathVariable String code, @RequestBody CategoryCommand c) {
    assets.saveCategory(code, c.label(), c.assetAccount(), c.depreciationAccount(), c.method(), c.usefulLifeMonths(),
        c.decliningCoefficient());
  }

  @GetMapping("/companies/{companyId}/register")
  PageResponse<Map<String, Object>> register(@PathVariable UUID companyId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return assets.register(companyId, asOf, page, size);
  }

  @PostMapping("/companies/{companyId}/assets")
  Map<String, Object> create(@PathVariable UUID companyId, @RequestBody AssetService.AssetCommand c) {
    return assets.asset(assets.create(companyId, c));
  }

  @GetMapping("/assets/{id}")
  Map<String, Object> asset(@PathVariable UUID id) {
    return assets.asset(id);
  }

  @Operation(summary = "Commission an asset (another user than the creator): schedule and optional acquisition")
  @PostMapping("/assets/{id}/activate")
  Map<String, Object> activate(@PathVariable UUID id, @RequestParam(required = false) BigDecimal vat) {
    return assets.activate(id, vat);
  }

  @PostMapping("/assets/{id}/transfer")
  void transfer(@PathVariable UUID id, @RequestBody TransferCommand c) {
    assets.transfer(id, c.siteId(), c.location(), c.costCenter(), c.date());
  }

  @PostMapping("/assets/{id}/disposal")
  void requestDisposal(@PathVariable UUID id, @RequestBody DisposalCommand c) {
    assets.requestDisposal(id, c.date(), c.proceeds(), c.buyerId(), c.reason());
  }

  @PostMapping("/assets/{id}/disposal/validate")
  Map<String, Object> validateDisposal(@PathVariable UUID id) {
    return assets.validateDisposal(id);
  }

  @Operation(summary = "Post pending depreciation up to a date (idempotent)")
  @PostMapping("/companies/{companyId}/depreciation-runs")
  Map<String, Integer> run(@PathVariable UUID companyId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodEnd) {
    return Map.of("assets", assets.runDepreciation(companyId, periodEnd));
  }

  @PostMapping("/companies/{companyId}/inventory-campaigns")
  Map<String, UUID> openCampaign(@PathVariable UUID companyId, @RequestBody CampaignCommand c) {
    return Map.of("id", assets.openCampaign(companyId, c.label(), c.siteId()));
  }

  @PostMapping("/inventory-campaigns/{id}/scans")
  Map<String, Object> scan(@PathVariable UUID id, @RequestBody ScanCommand c) {
    return assets.scan(id, c.label(), c.location());
  }

  @PostMapping("/inventory-campaigns/{id}/close")
  Map<String, Object> close(@PathVariable UUID id) {
    return assets.closeCampaign(id);
  }
}
