package dz.dnd.erp.quality.internal.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.quality.internal.CapaService;
import dz.dnd.erp.quality.internal.HaccpService;
import dz.dnd.erp.quality.internal.InspectionService;
import dz.dnd.erp.quality.internal.NonConformityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/quality")
@Tag(name = "Quality", description = "Control plans, inspections, non-conformities, CAPA, audits, HACCP, documents")
class QualityController {

  private final InspectionService inspections;
  private final NonConformityService nonconformities;
  private final CapaService capas;
  private final HaccpService haccp;

  QualityController(InspectionService inspections, NonConformityService nonconformities, CapaService capas,
      HaccpService haccp) {
    this.inspections = inspections;
    this.nonconformities = nonconformities;
    this.capas = capas;
    this.haccp = haccp;
  }

  record InstrumentCommand(String code, String name, LocalDate calibratedOn, Integer calibrationDays) {
  }

  record PlanCommand(String code, String name, UUID itemId, String trigger, Integer sampleSize,
      List<InspectionService.Characteristic> characteristics) {
  }

  record Decision(boolean accept, String comment) {
  }

  record Reason(String reason) {
  }

  record NcCommand(String source, String sourceRef, UUID lotId, String title, String description, String severity) {
  }

  record Disposition(String disposition, String reason) {
  }

  record CapaCommand(String kind, UUID nonconformityId, String title, String owner) {
  }

  record Analysis(String method, String rootCause, List<CapaService.Action> actions) {
  }

  record Effectiveness(boolean effective, String comment) {
  }

  record AuditCommand(String kind, String scope, UUID partnerId, LocalDate plannedDate, String leadAuditor) {
  }

  record Finding(String severity, String requirement, String description, String capaOwner) {
  }

  record HaccpRecord(BigDecimal value, UUID lotId, String lotNumber, String comment) {
  }

  // ---- instruments and plans (PCI 0)

  @GetMapping("/companies/{companyId}/instruments")
  List<Map<String, Object>> instruments(@PathVariable UUID companyId) {
    return inspections.instruments(companyId);
  }

  @PostMapping("/companies/{companyId}/instruments")
  Map<String, Object> addInstrument(@PathVariable UUID companyId, @RequestBody InstrumentCommand c) {
    return Map.of("id", inspections.addInstrument(companyId, c.code(), c.name(), c.calibratedOn(),
        c.calibrationDays()));
  }

  @PostMapping("/instruments/{id}/calibration")
  void calibrate(@PathVariable UUID id, @RequestParam LocalDate on) {
    inspections.calibrate(id, on);
  }

  @GetMapping("/companies/{companyId}/plans")
  List<Map<String, Object>> plans(@PathVariable UUID companyId) {
    return inspections.plans(companyId);
  }

  @PostMapping("/companies/{companyId}/plans")
  Map<String, Object> createPlan(@PathVariable UUID companyId, @RequestBody PlanCommand c) {
    return inspections.plan(inspections.createPlan(companyId, c.code(), c.name(), c.itemId(), c.trigger(),
        c.sampleSize() == null ? 1 : c.sampleSize(), c.characteristics()));
  }

  @GetMapping("/plans/{id}")
  Map<String, Object> plan(@PathVariable UUID id) {
    return inspections.plan(id);
  }

  @PostMapping("/plans/{id}/validate")
  @Operation(summary = "Activate a control plan: another user than its author")
  Map<String, Object> validatePlan(@PathVariable UUID id) {
    return inspections.validatePlan(id);
  }

  // ---- inspections (PCI 0 to 2)

  @GetMapping("/companies/{companyId}/inspections")
  PageResponse<Map<String, Object>> inspectionList(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return inspections.inspections(companyId, status, page, size);
  }

  @PostMapping("/inspections")
  Map<String, Object> createInspection(@RequestParam UUID lotId, @RequestParam UUID planId) {
    return inspections.inspection(inspections.createInspection(lotId, planId));
  }

  @GetMapping("/inspections/{id}")
  Map<String, Object> inspection(@PathVariable UUID id) {
    return inspections.inspection(id);
  }

  @PostMapping("/inspections/{id}/sample")
  @Operation(summary = "Sampling by quality (PCI 0)")
  Map<String, Object> sample(@PathVariable UUID id) {
    return inspections.sample(id);
  }

  @PostMapping("/inspections/{id}/results")
  @Operation(summary = "Results: calibrated instrument, reagent lot; conformity computed against tolerances (PCI 1)")
  Map<String, Object> results(@PathVariable UUID id, @RequestBody List<InspectionService.Result> results) {
    return inspections.record(id, results);
  }

  @PostMapping("/inspections/{id}/decision")
  @Operation(summary = "Usage decision; a rejection opens a non-conformity and isolates the lot")
  Map<String, Object> decide(@PathVariable UUID id, @RequestBody Decision d) {
    return inspections.decide(id, d.accept(), d.comment());
  }

  @PostMapping("/inspections/{id}/derogation")
  @Operation(summary = "Derogation by another user than the analyst (PCI 1)")
  Map<String, Object> derogate(@PathVariable UUID id, @RequestBody Reason r) {
    return inspections.derogate(id, r.reason());
  }

  // ---- non-conformities (PCI 3, 4)

  @GetMapping("/companies/{companyId}/nonconformities")
  PageResponse<Map<String, Object>> ncList(@PathVariable UUID companyId, @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return nonconformities.list(companyId, status, page, size);
  }

  @PostMapping("/companies/{companyId}/nonconformities")
  @Operation(summary = "Declare a non-conformity; the lot is blocked and isolated at once (PCI 3)")
  Map<String, Object> declare(@PathVariable UUID companyId, @RequestBody NcCommand c) {
    return nonconformities.get(nonconformities.declare(companyId, c.source(), c.sourceRef(), c.lotId(), c.title(),
        c.description(), c.severity()));
  }

  @GetMapping("/nonconformities/{id}")
  Map<String, Object> nc(@PathVariable UUID id) {
    return nonconformities.get(id);
  }

  @PostMapping("/nonconformities/{id}/disposition")
  @Operation(summary = "Fate of the lot, by another user than the declarer (PCI 3)")
  Map<String, Object> disposition(@PathVariable UUID id, @RequestBody Disposition d) {
    return nonconformities.decide(id, d.disposition(), d.reason());
  }

  record FinanceValidation(String costCenter, String reason) {
  }

  @PostMapping("/nonconformities/{id}/finance-validation")
  @Operation(summary = "Scrap validated by management control; Direction above the threshold (PCI 4)")
  Map<String, Object> finance(@PathVariable UUID id, @RequestBody FinanceValidation r) {
    return nonconformities.validateFinance(id, r.costCenter(), r.reason());
  }

  @PostMapping("/nonconformities/{id}/executive-validation")
  Map<String, Object> executive(@PathVariable UUID id, @RequestBody Reason r) {
    return nonconformities.validateExecutive(id, r.reason());
  }

  @PostMapping("/nonconformities/{id}/close")
  Map<String, Object> closeNc(@PathVariable UUID id) {
    return nonconformities.close(id);
  }

  // ---- CAPA (PCI 5, 6)

  @GetMapping("/companies/{companyId}/capas")
  PageResponse<Map<String, Object>> capaList(@PathVariable UUID companyId,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return capas.list(companyId, status, page, size);
  }

  @PostMapping("/companies/{companyId}/capas")
  Map<String, Object> createCapa(@PathVariable UUID companyId, @RequestBody CapaCommand c) {
    return capas.get(capas.create(companyId, c.kind(), c.nonconformityId(), null, c.title(), c.owner()));
  }

  @GetMapping("/capas/{id}")
  Map<String, Object> capa(@PathVariable UUID id) {
    return capas.get(id);
  }

  @PostMapping("/capas/{id}/analysis")
  @Operation(summary = "Structured root-cause analysis and action plan (PCI 5)")
  Map<String, Object> analyse(@PathVariable UUID id, @RequestBody Analysis a) {
    return capas.analyse(id, a.method(), a.rootCause(), a.actions());
  }

  @PostMapping("/capas/{id}/validate-plan")
  Map<String, Object> validateCapa(@PathVariable UUID id) {
    return capas.validatePlan(id);
  }

  @PostMapping("/capa-actions/{id}/complete")
  Map<String, Object> completeAction(@PathVariable UUID id, @RequestBody Reason r) {
    return capas.completeAction(id, r.reason());
  }

  @PostMapping("/capas/{id}/effectiveness")
  @Operation(summary = "Effectiveness check after the delay, by quality, never by the owner (PCI 6)")
  Map<String, Object> effectiveness(@PathVariable UUID id, @RequestBody Effectiveness e) {
    return capas.checkEffectiveness(id, e.effective(), e.comment());
  }

  // ---- audits (SCE-029)

  @GetMapping("/companies/{companyId}/audits")
  PageResponse<Map<String, Object>> audits(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return capas.audits(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/audits")
  Map<String, Object> planAudit(@PathVariable UUID companyId, @RequestBody AuditCommand c) {
    return capas.getAudit(capas.planAudit(companyId, c.kind(), c.scope(), c.partnerId(), c.plannedDate(),
        c.leadAuditor()));
  }

  @GetMapping("/audits/{id}")
  Map<String, Object> audit(@PathVariable UUID id) {
    return capas.getAudit(id);
  }

  @PostMapping("/audits/{id}/findings")
  Map<String, Object> finding(@PathVariable UUID id, @RequestBody Finding f) {
    return capas.addFinding(id, f.severity(), f.requirement(), f.description(), f.capaOwner());
  }

  @PostMapping(value = "/audits/{id}/evidence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  Map<String, Object> evidence(@PathVariable UUID id, @RequestParam String title,
      @RequestPart("file") MultipartFile file) throws IOException {
    return capas.attachEvidence(id, title, file.getOriginalFilename(), file.getContentType(), file.getBytes());
  }

  @PostMapping("/audits/{id}/report")
  Map<String, Object> report(@PathVariable UUID id, @RequestBody Reason r) {
    return capas.report(id, r.reason());
  }

  @PostMapping("/audits/{id}/close")
  Map<String, Object> closeAudit(@PathVariable UUID id) {
    return capas.closeAudit(id);
  }

  // ---- HACCP and documents

  @GetMapping("/companies/{companyId}/ccps")
  List<Map<String, Object>> ccps(@PathVariable UUID companyId) {
    return haccp.ccps(companyId);
  }

  @PostMapping("/companies/{companyId}/ccps")
  Map<String, Object> createCcp(@PathVariable UUID companyId, @RequestBody HaccpService.CcpCommand c) {
    return Map.of("id", haccp.createCcp(companyId, c));
  }

  @PostMapping("/ccps/{id}/validate")
  Map<String, Object> validateCcp(@PathVariable UUID id) {
    return haccp.validateCcp(id);
  }

  @PostMapping("/ccps/{id}/records")
  @Operation(summary = "Monitoring record; outside the critical limits a corrective action and an NC are required")
  Map<String, Object> haccpRecord(@PathVariable UUID id, @RequestBody HaccpRecord r) {
    return haccp.record(id, r.value(), r.lotId(), r.lotNumber(), r.comment());
  }

  @GetMapping("/ccps/{id}/records")
  PageResponse<Map<String, Object>> haccpRecords(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return haccp.records(id, page, size);
  }

  @PostMapping("/haccp-records/verification")
  @Operation(summary = "Verification of monitoring records by quality, never by the operator")
  Map<String, Object> verify(@RequestBody List<UUID> ids) {
    return Map.of("verified", haccp.verify(ids));
  }

  @GetMapping("/companies/{companyId}/ccps/late")
  List<Map<String, Object>> late(@PathVariable UUID companyId) {
    return haccp.lateCcps(companyId);
  }

  @GetMapping("/companies/{companyId}/documents")
  List<Map<String, Object>> documents(@PathVariable UUID companyId) {
    return haccp.documents(companyId);
  }

  @PostMapping(value = "/companies/{companyId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  Map<String, Object> createDocument(@PathVariable UUID companyId, @RequestParam String code,
      @RequestParam String title, @RequestParam String kind, @RequestParam(required = false) Integer reviewMonths,
      @RequestPart("file") MultipartFile file) throws IOException {
    return Map.of("id", haccp.createDocument(companyId, code, title, kind, reviewMonths, file.getOriginalFilename(),
        file.getContentType(), file.getBytes()));
  }

  @PostMapping("/documents/{id}/approve")
  Map<String, Object> approveDocument(@PathVariable UUID id) {
    return haccp.approveDocument(id);
  }

  @GetMapping("/companies/{companyId}/kpis")
  Map<String, Object> kpis(@PathVariable UUID companyId, @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to) {
    return haccp.kpis(companyId, from, to);
  }
}
