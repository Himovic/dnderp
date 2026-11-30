package dz.dnd.erp.platform.internal.audit.web;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.internal.audit.AuditQueryService;
import dz.dnd.erp.platform.internal.audit.AuditQueryService.Entry;
import dz.dnd.erp.platform.internal.audit.AuditQueryService.Filter;
import dz.dnd.erp.platform.internal.audit.AuditVerifier;
import dz.dnd.erp.platform.internal.exchange.ExportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/audit")
@Tag(name = "Platform - Audit trail")
class AuditController {

  private final AuditQueryService query;
  private final AuditVerifier verifier;
  private final ExportService exports;
  private final AccessControl access;

  AuditController(AuditQueryService query, AuditVerifier verifier, ExportService exports, AccessControl access) {
    this.query = query;
    this.verifier = verifier;
    this.exports = exports;
    this.access = access;
  }

  @GetMapping
  PageResponse<Entry> search(@RequestParam(required = false) String module,
      @RequestParam(required = false) String entityType, @RequestParam(required = false) String entityId,
      @RequestParam(required = false) String actor, @RequestParam(required = false) String action,
      @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return query.search(new Filter(module, entityType, entityId, actor, action, from, to), page,
        Math.min(size, 500));
  }

  @PostMapping("/verify")
  @Operation(summary = "Recompute the hash chain now")
  AuditVerifier.Result verify() {
    access.require("platform:audit:admin");
    return verifier.verifyAndRecord();
  }

  @GetMapping(value = "/export", produces = "text/csv")
  @Operation(summary = "Export the filtered audit log (controlled and itself audited)")
  ResponseEntity<byte[]> export(@RequestParam(required = false) String module,
      @RequestParam(required = false) String entityType, @RequestParam(required = false) String entityId,
      @RequestParam(required = false) String actor, @RequestParam(required = false) String action,
      @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to) {
    access.require("platform:audit:read");
    Filter filter = new Filter(module, entityType, entityId, actor, action, from, to);
    List<Entry> rows = query.search(filter, 0, Integer.MAX_VALUE).content();
    byte[] csv = exports.csv("audit_log", filter.toString(),
        List.of("seq", "occurredAt", "actor", "clientIp", "module", "entityType", "entityId", "action", "reason",
            "diff", "hash"),
        rows.stream().map(e -> List.<Object>of(e.seq(), e.occurredAt(), e.actor(), String.valueOf(e.clientIp()),
            e.module(), e.entityType(), e.entityId(), e.action(), String.valueOf(e.reason()),
            String.valueOf(e.diff()), e.hash())).toList());
    return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=audit-log.csv")
        .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8")).body(csv);
  }
}
