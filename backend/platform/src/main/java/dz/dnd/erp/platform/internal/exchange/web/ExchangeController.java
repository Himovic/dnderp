package dz.dnd.erp.platform.internal.exchange.web;

import dz.dnd.erp.platform.api.ImportHandler;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.internal.common.Pages;
import dz.dnd.erp.platform.internal.exchange.ExportService;
import dz.dnd.erp.platform.internal.exchange.ImportJob;
import dz.dnd.erp.platform.internal.exchange.ImportRejection;
import dz.dnd.erp.platform.internal.exchange.ImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/platform/imports")
@Tag(name = "Platform - Imports")
class ExchangeController {

  record JobDto(UUID id, String objectType, String filename, String mode, String status, int total, int created,
      int updated, int unchanged, int rejected, String startedBy, Instant startedAt, Instant finishedAt) {
    static JobDto of(ImportJob j) {
      return new JobDto(j.getId(), j.getObjectType(), j.getFilename(), j.getMode(), j.getStatus(), j.getTotalRows(),
          j.getCreatedRows(), j.getUpdatedRows(), j.getUnchangedRows(), j.getRejectedRows(), j.getStartedBy(),
          j.getStartedAt(), j.getFinishedAt());
    }
  }

  record RejectionDto(int row, String field, String message, String raw) {
    static RejectionDto of(ImportRejection r) {
      return new RejectionDto(r.getRowNumber(), r.getField(), r.getMessage(), r.getRawRow());
    }
  }

  record ObjectTypeDto(String objectType, String permission, List<ImportHandler.Column> columns) {
  }

  private final ImportService imports;
  private final ExportService exports;

  ExchangeController(ImportService imports, ExportService exports) {
    this.imports = imports;
    this.exports = exports;
  }

  @GetMapping("/types")
  List<ObjectTypeDto> types() {
    return imports.objectTypes().stream().map(t -> {
      ImportHandler h = imports.handler(t);
      return new ObjectTypeDto(t, h.requiredPermission(), h.columns());
    }).toList();
  }

  @GetMapping("/types/{objectType}/template")
  @Operation(summary = "Excel template with the expected columns")
  ResponseEntity<byte[]> template(@PathVariable String objectType) {
    ImportHandler h = imports.handler(objectType);
    byte[] xlsx = exports.xlsx(objectType, "template", h.columns().stream().map(ImportHandler.Column::name).toList(),
        List.of());
    return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,
        "attachment; filename=" + objectType + "-template.xlsx")
        .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .body(xlsx);
  }

  @PostMapping(value = "/{objectType}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(summary = "Import a CSV/XLSX file (simulation=true validates without persisting)")
  JobDto run(@PathVariable String objectType, @RequestParam(defaultValue = "true") boolean simulation,
      @RequestParam(required = false) UUID companyId, @RequestPart("file") MultipartFile file) throws IOException {
    return JobDto.of(imports.run(objectType, file.getOriginalFilename(), file.getBytes(), simulation, companyId));
  }

  @GetMapping("/jobs")
  PageResponse<JobDto> jobs(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return PageResponse.of(imports.history(Pages.of(page, size, Sort.unsorted())), JobDto::of);
  }

  @GetMapping("/jobs/{id}/rejections")
  List<RejectionDto> rejections(@PathVariable UUID id) {
    return imports.rejections(id).stream().map(RejectionDto::of).toList();
  }
}
