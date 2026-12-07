package dz.dnd.erp.bi.internal.web;

import dz.dnd.erp.bi.internal.DashboardService;
import dz.dnd.erp.bi.internal.KpiAdminService;
import dz.dnd.erp.bi.internal.SnapshotService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bi")
@Tag(name = "BI", description = "Dashboards, KPI drill-down, history, alerts, controlled exports, BI connector")
class BiController {

  private final DashboardService dashboards;
  private final KpiAdminService admin;
  private final SnapshotService snapshots;

  BiController(DashboardService dashboards, KpiAdminService admin, SnapshotService snapshots) {
    this.dashboards = dashboards;
    this.admin = admin;
    this.snapshots = snapshots;
  }

  record ChangeRequest(KpiAdminService.Settings settings, String reason) {
  }

  record Decision(boolean approve, String comment) {
  }

  record Comment(String comment) {
  }

  @GetMapping("/dashboards")
  @Operation(summary = "Dashboards the user may read")
  List<Map<String, Object>> dashboards() {
    return dashboards.dashboards();
  }

  /** New card layout of a dashboard. */
  record DashboardLayout(List<DashboardService.Card> cards, String reason) {
  }

  @GetMapping("/dashboards/{code}/cards")
  List<Map<String, Object>> dashboardCards(@PathVariable String code) {
    return dashboards.cards(code);
  }

  @PutMapping("/dashboards/{code}/cards")
  @Operation(summary = "Configure the cards of a dashboard (KPIs, order, default drill-down dimension)")
  List<Map<String, Object>> configureDashboard(@PathVariable String code, @RequestBody DashboardLayout layout) {
    return dashboards.configure(code, layout.cards(), layout.reason());
  }

  @GetMapping("/companies/{companyId}/dashboards/{code}")
  @Operation(summary = "Cards of a dashboard for a month (value, level against thresholds, 12-month trend, alert)")
  Map<String, Object> dashboard(@PathVariable UUID companyId, @PathVariable String code,
      @RequestParam(required = false) LocalDate month) {
    return dashboards.dashboard(companyId, code, month);
  }

  @GetMapping("/companies/{companyId}/kpis/{code}")
  @Operation(summary = "Drill-down: filtered value, breakdown by dimension, monthly history")
  Map<String, Object> drill(@PathVariable UUID companyId, @PathVariable String code,
      @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
      @RequestParam(required = false) String dimension, @RequestParam(required = false) String filterDimension,
      @RequestParam(required = false) String filterValue) {
    return dashboards.drill(companyId, code, from, to, dimension, filterDimension, filterValue);
  }

  @GetMapping("/companies/{companyId}/kpis/{code}/details")
  @Operation(summary = "Source documents of a KPI value (last drill-down level), paginated")
  PageResponse<Map<String, Object>> details(@PathVariable UUID companyId, @PathVariable String code,
      @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
      @RequestParam(required = false) String filterDimension, @RequestParam(required = false) String filterValue,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return dashboards.details(companyId, code, from, to, filterDimension, filterValue, page, size);
  }

  @PostMapping(value = "/companies/{companyId}/kpis/{code}/export", produces = "text/csv")
  @Operation(summary = "Controlled export (right, purpose for confidential KPIs, watermark, log)")
  ResponseEntity<String> export(@PathVariable UUID companyId, @PathVariable String code,
      @RequestBody DashboardService.ExportRequest r) {
    return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + code + ".csv\"")
        .body(dashboards.export(companyId, code, r));
  }

  @GetMapping("/companies/{companyId}/exports")
  PageResponse<Map<String, Object>> exports(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return dashboards.exports(companyId, page, size);
  }

  @GetMapping("/companies/{companyId}/kpis")
  @Operation(summary = "KPI parameters of the company (thresholds, target, confidentiality, owner)")
  List<Map<String, Object>> kpis(@PathVariable UUID companyId) {
    return admin.kpis(companyId);
  }

  @PostMapping("/companies/{companyId}/kpis/{code}/changes")
  @Operation(summary = "Change request of a KPI's parameters (applied after validation by another user)")
  Map<String, Object> requestChange(@PathVariable UUID companyId, @PathVariable String code,
      @RequestBody ChangeRequest r) {
    return admin.requestChange(companyId, code, r.settings(), r.reason());
  }

  @GetMapping("/companies/{companyId}/changes")
  PageResponse<Map<String, Object>> changes(@PathVariable UUID companyId, @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return admin.changes(companyId, status, page, size);
  }

  @PostMapping("/changes/{id}/decision")
  @Operation(summary = "Approval or rejection of a KPI parameter change, never by the requester")
  Map<String, Object> decide(@PathVariable UUID id, @RequestBody Decision d) {
    return admin.decide(id, d.approve(), d.comment());
  }

  @PostMapping("/companies/{companyId}/snapshots")
  @Operation(summary = "Computes the monthly snapshots (one KPI or all), backfill included")
  List<Map<String, Object>> compute(@PathVariable UUID companyId, @RequestParam(required = false) LocalDate month,
      @RequestParam(required = false) String kpi) {
    return snapshots.computeNow(companyId, month, kpi, null);
  }

  @PostMapping("/companies/{companyId}/snapshots/freeze")
  @Operation(summary = "Freezes the history of an ended month")
  Map<String, Object> freeze(@PathVariable UUID companyId, @RequestParam LocalDate month) {
    return Map.of("frozen", snapshots.freeze(companyId, month));
  }

  @GetMapping("/companies/{companyId}/snapshots/verification")
  @Operation(summary = "Snapshots whose fingerprint no longer matches their value (should be empty)")
  List<Map<String, Object>> verify(@PathVariable UUID companyId) {
    return snapshots.verify(companyId);
  }

  @GetMapping("/companies/{companyId}/alerts")
  PageResponse<Map<String, Object>> alerts(@PathVariable UUID companyId, @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return snapshots.alertsOf(companyId, status, page, size);
  }

  @PostMapping("/alerts/{id}/acknowledgement")
  @Operation(summary = "Acknowledgement of a KPI alert with the analysis / action taken")
  Map<String, Object> acknowledge(@PathVariable UUID id, @RequestBody Comment c) {
    return snapshots.acknowledge(id, c.comment());
  }

  @GetMapping("/feed/companies/{companyId}/kpis")
  @Operation(summary = "BI connector: KPI dimension (Power BI, read-only)")
  List<Map<String, Object>> feedKpis(@PathVariable UUID companyId) {
    return dashboards.feedKpis(companyId);
  }

  @GetMapping("/feed/companies/{companyId}/snapshots")
  @Operation(summary = "BI connector: monthly KPI facts, paginated, incremental from a period")
  PageResponse<Map<String, Object>> feedSnapshots(@PathVariable UUID companyId,
      @RequestParam(required = false) LocalDate since, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "1000") int size) {
    return dashboards.feedSnapshots(companyId, since, page, size);
  }
}
