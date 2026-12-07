package dz.dnd.erp.platform.internal.operations.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.internal.iam.AccessRequestService;
import dz.dnd.erp.platform.internal.operations.OperationsService;
import dz.dnd.erp.platform.internal.operations.ReversibilityService;
import dz.dnd.erp.platform.internal.security.LoginHistory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Security operations (access requests, login history) and IT operations (backups, DRP, deployments, reversibility).
 */
@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "Platform - Security and operations")
class OperationsController {

  /** Decision with a comment. */
  record Decision(String comment) {
  }

  /** Integrity check of a backup file. */
  record Verification(String sha256) {
  }

  /** Reversibility request. */
  record ExportRequest(UUID companyId, String reason) {
  }

  private final AccessRequestService accessRequests;
  private final LoginHistory logins;
  private final OperationsService operations;
  private final ReversibilityService reversibility;

  OperationsController(AccessRequestService accessRequests, LoginHistory logins, OperationsService operations,
      ReversibilityService reversibility) {
    this.accessRequests = accessRequests;
    this.logins = logins;
    this.operations = operations;
    this.reversibility = reversibility;
  }

  // access requests (SCE-040)

  @GetMapping("/access-requests")
  PageResponse<Map<String, Object>> accessRequests(@RequestParam(required = false) String status,
      @RequestParam(required = false) String username, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return accessRequests.list(status, username, page, size);
  }

  @PostMapping("/access-requests")
  @Operation(summary = "Request a dated role for a user (validated by another user)")
  Map<String, Object> requestAccess(@RequestBody AccessRequestService.AccessRequestCommand cmd) {
    return accessRequests.request(cmd);
  }

  @GetMapping("/access-requests/{id}")
  Map<String, Object> accessRequest(@PathVariable UUID id) {
    return accessRequests.get(id);
  }

  @PostMapping("/access-requests/{id}/approve")
  Map<String, Object> approveAccess(@PathVariable UUID id, @RequestBody(required = false) Decision d) {
    return accessRequests.approve(id, d == null ? null : d.comment());
  }

  @PostMapping("/access-requests/{id}/reject")
  Map<String, Object> rejectAccess(@PathVariable UUID id, @RequestBody Decision d) {
    return accessRequests.reject(id, d.comment());
  }

  // login history (EXT-0408)

  @GetMapping("/security/logins")
  PageResponse<Map<String, Object>> logins(@RequestParam(required = false) String username,
      @RequestParam(required = false) String eventType,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return logins.search(username, eventType, from, to, page, size);
  }

  // backups and DRP (EXT-0421..0426)

  @PostMapping("/operations/backups")
  @Operation(summary = "Report a backup run (backup job, technical role BACKUP_AGENT)")
  Map<String, Object> reportBackup(@RequestBody OperationsService.BackupReport report) {
    return operations.reportBackup(report);
  }

  @GetMapping("/operations/backups")
  PageResponse<Map<String, Object>> backups(@RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return operations.backups(status, page, size);
  }

  @GetMapping("/operations/backups/status")
  Map<String, Object> backupStatus() {
    return operations.backupStatus();
  }

  @PostMapping("/operations/backups/{id}/verify")
  Map<String, Object> verifyBackup(@PathVariable UUID id, @RequestBody Verification v) {
    return operations.verifyBackup(id, v.sha256());
  }

  @PostMapping("/operations/dr-exercises")
  Map<String, Object> recordExercise(@RequestBody OperationsService.ExerciseCommand cmd) {
    return operations.recordExercise(cmd);
  }

  @GetMapping("/operations/dr-exercises")
  PageResponse<Map<String, Object>> exercises(@RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return operations.exercises(status, page, size);
  }

  @GetMapping("/operations/dr-exercises/{id}")
  Map<String, Object> exercise(@PathVariable UUID id) {
    return operations.exercise(id);
  }

  @PostMapping("/operations/dr-exercises/{id}/validate")
  Map<String, Object> validateExercise(@PathVariable UUID id, @RequestBody(required = false) Decision d) {
    return operations.validateExercise(id, d == null ? null : d.comment());
  }

  @PostMapping("/operations/dr-exercises/{id}/reject")
  Map<String, Object> rejectExercise(@PathVariable UUID id, @RequestBody Decision d) {
    return operations.rejectExercise(id, d.comment());
  }

  // deployments (EXT-0429)

  @GetMapping("/operations/deployments")
  PageResponse<Map<String, Object>> deployments(@RequestParam(required = false) String environment,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return operations.deployments(environment, page, size);
  }

  // reversibility (EXT-0439..0441)

  @PostMapping("/reversibility-exports")
  Map<String, Object> requestExport(@RequestBody ExportRequest r) {
    return reversibility.request(r.companyId(), r.reason());
  }

  @GetMapping("/reversibility-exports")
  PageResponse<Map<String, Object>> exports(@RequestParam(required = false) UUID companyId,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return reversibility.list(companyId, page, size);
  }

  @GetMapping("/reversibility-exports/{id}")
  Map<String, Object> export(@PathVariable UUID id) {
    return reversibility.get(id);
  }

  @PostMapping("/reversibility-exports/{id}/validate")
  @Operation(summary = "Validate and produce the export (another user than the requester)")
  Map<String, Object> validateExport(@PathVariable UUID id) {
    return reversibility.validate(id);
  }

  @PostMapping("/reversibility-exports/{id}/reject")
  Map<String, Object> rejectExport(@PathVariable UUID id, @RequestBody Decision d) {
    return reversibility.reject(id, d.comment());
  }

  @GetMapping(value = "/reversibility-exports/{id}/manifest", produces = MediaType.APPLICATION_JSON_VALUE)
  String manifest(@PathVariable UUID id) {
    return reversibility.manifest(id);
  }

  @GetMapping("/reversibility-exports/{id}/verify")
  Map<String, Object> verifyExport(@PathVariable UUID id) {
    return reversibility.verify(id);
  }

  @GetMapping(value = "/reversibility-exports/{id}/download", produces = "application/zip")
  ResponseEntity<byte[]> download(@PathVariable UUID id) {
    ReversibilityService.Archive archive = reversibility.download(id);
    return ResponseEntity.ok().header("Content-Disposition", "attachment; filename=\"" + archive.filename() + "\"")
        .body(archive.bytes());
  }
}
