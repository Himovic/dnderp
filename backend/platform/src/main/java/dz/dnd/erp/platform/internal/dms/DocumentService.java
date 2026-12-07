package dz.dnd.erp.platform.internal.dms;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.DocumentStore;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.Scope;
import dz.dnd.erp.platform.api.ScopeType;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.Errors;
import dz.dnd.erp.platform.internal.common.Pages;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Versioned documents attached to any entity, with fingerprint, full-text index and legal retention. */
@Service
@Transactional
public class DocumentService implements DocumentStore {

  private final DocumentRepository documents;
  private final DocumentVersionRepository versions;
  private final BlobStorage storage;
  private final JdbcTemplate jdbc;
  private final Parameters parameters;
  private final AccessControl access;
  private final AuditTrail audit;
  private final Actors actors;

  DocumentService(DocumentRepository documents, DocumentVersionRepository versions, BlobStorage storage,
      JdbcTemplate jdbc, Parameters parameters, AccessControl access, AuditTrail audit, Actors actors) {
    this.documents = documents;
    this.versions = versions;
    this.storage = storage;
    this.jdbc = jdbc;
    this.parameters = parameters;
    this.access = access;
    this.audit = audit;
    this.actors = actors;
  }

  @Override
  public DocumentInfo attach(UUID companyId, String entityType, String entityId, String docType, String title,
      String filename, String contentType, byte[] content) {
    access.require("platform:dms:create");
    return attachTrusted(companyId, entityType, entityId, docType, title, filename, contentType, content);
  }

  /**
   * Attaches a document produced by a platform process whose own permission was already checked (reversibility
   * archives). Not reachable from business modules (internal package).
   */
  public DocumentInfo attachTrusted(UUID companyId, String entityType, String entityId, String docType, String title,
      String filename, String contentType, byte[] content) {
    int years = parameters.integer("dms.retention.years", companyId, 10);
    DocumentEntity doc = documents.save(new DocumentEntity(companyId, entityType, entityId, docType,
        title == null ? filename : title, LocalDate.now().plusYears(years)));
    DocumentVersion version = store(doc, 1, filename, contentType, content);
    audit.record("platform", "Document", doc.getId().toString(), "ATTACH", null,
        Map.of("entity", entityType + "/" + entityId, "file", filename, "sha256", version.getSha256()), null,
        companyId);
    return info(doc, version);
  }

  public DocumentInfo addVersion(UUID documentId, String filename, String contentType, byte[] content) {
    access.require("platform:dms:update");
    DocumentEntity doc = documents.findById(documentId).orElseThrow(() -> Errors.notFound("Document", documentId));
    int v = doc.nextVersion();
    DocumentVersion version = store(doc, v, filename, contentType, content);
    audit.record("platform", "Document", documentId.toString(), "NEW_VERSION", null,
        Map.of("version", v, "file", filename, "sha256", version.getSha256()), null, doc.getCompanyId());
    return info(doc, version);
  }

  private DocumentVersion store(DocumentEntity doc, int versionNo, String filename, String contentType,
      byte[] content) {
    String sha = sha256(content);
    String key = doc.getId() + "/v" + versionNo + "-" + sha.substring(0, 12);
    storage.put(key, content, contentType);
    String text = contentType != null && (contentType.startsWith("text/") || contentType.contains("json")
        || contentType.contains("xml") || contentType.contains("csv"))
        ? new String(content, StandardCharsets.UTF_8) : null;
    DocumentVersion version = versions.save(new DocumentVersion(doc.getId(), versionNo, filename,
        contentType == null ? "application/octet-stream" : contentType, content.length, sha, key, text,
        actors.current()));
    versions.flush();
    jdbc.update("UPDATE platform.document SET search_vector = to_tsvector('simple', coalesce(title, '') || ' ' "
        + "|| coalesce(?, '') || ' ' || coalesce(?, '')) WHERE id = ?", filename, text, doc.getId());
    return version;
  }

  @Override
  @Transactional(readOnly = true)
  public List<DocumentInfo> list(String entityType, String entityId) {
    access.require("platform:dms:read");
    return documents.findByEntityTypeAndEntityIdOrderByCreatedAt(entityType, entityId).stream()
        .map(d -> info(d, versions.findByDocumentIdAndVersionNo(d.getId(), d.getCurrentVersion()).orElseThrow()))
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public boolean hasDocument(String entityType, String entityId, String docType) {
    return documents.existsByEntityTypeAndEntityIdAndDocType(entityType, entityId, docType);
  }

  /** Content of a version; the stored fingerprint is re-checked (integrity). */
  @Transactional(readOnly = true)
  public Content content(UUID documentId, Integer versionNo) {
    access.require("platform:dms:read");
    return contentTrusted(documentId, versionNo);
  }

  /** Content of a document read by a platform process that checked its own permission (internal package only). */
  public Content contentTrusted(UUID documentId, Integer versionNo) {
    DocumentEntity doc = documents.findById(documentId).orElseThrow(() -> Errors.notFound("Document", documentId));
    DocumentVersion v = versions.findByDocumentIdAndVersionNo(documentId,
        versionNo == null ? doc.getCurrentVersion() : versionNo)
        .orElseThrow(() -> Errors.notFound("DocumentVersion", versionNo));
    byte[] bytes = storage.get(v.getStorageKey());
    if (!sha256(bytes).equals(v.getSha256())) {
      throw new BusinessException("DOCUMENT_INTEGRITY_VIOLATION", documentId);
    }
    return new Content(v.getFilename(), v.getContentType(), bytes);
  }

  /** File content. */
  public record Content(String filename, String contentType, byte[] bytes) {
  }

  @Transactional(readOnly = true)
  public List<DocumentInfo> search(String query, int limit) {
    access.require("platform:dms:read");
    List<UUID> ids = jdbc.queryForList("SELECT id FROM platform.document WHERE search_vector @@ "
        + "plainto_tsquery('simple', ?) ORDER BY ts_rank(search_vector, plainto_tsquery('simple', ?)) DESC LIMIT ?",
        UUID.class, query, query, limit);
    return ids.stream().map(id -> documents.findById(id).orElseThrow())
        .map(d -> info(d, versions.findByDocumentIdAndVersionNo(d.getId(), d.getCurrentVersion()).orElseThrow()))
        .toList();
  }

  /** Row of the document register (current version). */
  public record DocumentRow(UUID id, String entityType, String entityId, String docType, String title,
      int currentVersion, String filename, String contentType, long size, String sha256, Instant createdAt,
      String createdBy, LocalDate retentionUntil, boolean legalHold) {
  }

  /**
   * Document register of a company, newest first, server-side paginated; optional full-text query and filters on the
   * owning object type and the document type.
   */
  @Transactional(readOnly = true)
  public PageResponse<DocumentRow> browse(UUID companyId, String query, String entityType, String docType, int page,
      int size) {
    access.require("platform:dms:read", Scope.of(ScopeType.COMPANY, companyId));
    Pageable pageable = Pages.of(page, size, Sort.unsorted());
    StringBuilder where = new StringBuilder(" WHERE d.company_id = ?");
    List<Object> args = new ArrayList<>(List.of(companyId));
    if (query != null && !query.isBlank()) {
      where.append(" AND (d.search_vector @@ plainto_tsquery('simple', ?) OR d.title ILIKE ? OR v.filename ILIKE ?)");
      String like = "%" + query.trim() + "%";
      args.addAll(List.of(query.trim(), like, like));
    }
    if (entityType != null && !entityType.isBlank()) {
      where.append(" AND d.entity_type = ?");
      args.add(entityType);
    }
    if (docType != null && !docType.isBlank()) {
      where.append(" AND d.doc_type = ?");
      args.add(docType);
    }
    String from = " FROM platform.document d JOIN platform.document_version v"
        + " ON v.document_id = d.id AND v.version_no = d.current_version";
    Long total = jdbc.queryForObject("SELECT count(*)" + from + where, Long.class, args.toArray());
    List<Object> pageArgs = new ArrayList<>(args);
    pageArgs.add(pageable.getPageSize());
    pageArgs.add(pageable.getOffset());
    List<DocumentRow> rows = jdbc.query("SELECT d.id, d.entity_type, d.entity_id, d.doc_type, d.title,"
        + " d.current_version, v.filename, v.content_type, v.size_bytes, v.sha256, d.created_at, d.created_by,"
        + " d.retention_until, d.legal_hold" + from + where + " ORDER BY d.created_at DESC, d.id LIMIT ? OFFSET ?",
        (rs, i) -> new DocumentRow(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4),
            rs.getString(5), rs.getInt(6), rs.getString(7), rs.getString(8), rs.getLong(9), rs.getString(10),
            rs.getTimestamp(11).toInstant(), rs.getString(12), rs.getObject(13, LocalDate.class),
            rs.getBoolean(14)),
        pageArgs.toArray());
    long count = total == null ? 0 : total;
    return new PageResponse<>(rows, pageable.getPageNumber(), pageable.getPageSize(), count,
        (int) ((count + pageable.getPageSize() - 1) / pageable.getPageSize()));
  }

  /** Deletion is refused during the legal retention period or under legal hold. */
  public void delete(UUID documentId, String reason) {
    access.require("platform:dms:admin");
    DocumentEntity doc = documents.findById(documentId).orElseThrow(() -> Errors.notFound("Document", documentId));
    if (doc.isLegalHold() || LocalDate.now().isBefore(doc.getRetentionUntil())) {
      throw new BusinessException("DOCUMENT_UNDER_RETENTION", doc.getRetentionUntil());
    }
    audit.record("platform", "Document", documentId.toString(), "DELETE", Map.of("title", doc.getTitle()), null,
        reason, doc.getCompanyId());
    jdbc.update("DELETE FROM platform.document_version WHERE document_id = ?", documentId);
    documents.delete(doc);
  }

  private static DocumentInfo info(DocumentEntity d, DocumentVersion v) {
    return new DocumentInfo(d.getId(), d.getEntityType(), d.getEntityId(), d.getDocType(), d.getTitle(),
        d.getCurrentVersion(), v.getFilename(), v.getContentType(), v.getSizeBytes(), v.getSha256());
  }

  static String sha256(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
