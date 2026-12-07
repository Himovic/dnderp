package dz.dnd.erp.platform.internal.dms.web;

import dz.dnd.erp.platform.api.DocumentStore.DocumentInfo;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.internal.dms.DocumentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/platform/dms")
@Tag(name = "Platform - Documents (GED)")
class DocumentController {

  private final DocumentService service;

  DocumentController(DocumentService service) {
    this.service = service;
  }

  @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  DocumentInfo attach(@RequestParam String entityType, @RequestParam String entityId,
      @RequestParam(defaultValue = "OTHER") String docType, @RequestParam(required = false) String title,
      @RequestParam(required = false) UUID companyId, @RequestPart("file") MultipartFile file) throws IOException {
    return service.attach(companyId, entityType, entityId, docType, title, file.getOriginalFilename(),
        file.getContentType(), file.getBytes());
  }

  @PostMapping(value = "/documents/{id}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  DocumentInfo addVersion(@PathVariable UUID id, @RequestPart("file") MultipartFile file) throws IOException {
    return service.addVersion(id, file.getOriginalFilename(), file.getContentType(), file.getBytes());
  }

  @GetMapping("/documents")
  List<DocumentInfo> list(@RequestParam String entityType, @RequestParam String entityId) {
    return service.list(entityType, entityId);
  }

  /** Document register of a company (paginated, newest first). */
  @GetMapping("/register")
  PageResponse<DocumentService.DocumentRow> register(@RequestParam UUID companyId,
      @RequestParam(required = false) String q, @RequestParam(required = false) String entityType,
      @RequestParam(required = false) String docType, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return service.browse(companyId, q, entityType, docType, page, size);
  }

  @GetMapping("/documents/{id}/content")
  ResponseEntity<byte[]> content(@PathVariable UUID id, @RequestParam(required = false) Integer version) {
    DocumentService.Content c = service.content(id, version);
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(c.filename(),
            java.nio.charset.StandardCharsets.UTF_8).build().toString())
        .contentType(MediaType.parseMediaType(c.contentType())).body(c.bytes());
  }

  @GetMapping("/search")
  List<DocumentInfo> search(@RequestParam String q, @RequestParam(defaultValue = "50") int limit) {
    return service.search(q, Math.min(limit, 500));
  }

  @DeleteMapping("/documents/{id}")
  void delete(@PathVariable UUID id, @RequestParam String reason) {
    service.delete(id, reason);
  }
}
