package dz.dnd.erp.platform.internal.dms;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "platform", name = "document_version")
public class DocumentVersion {

  @Id
  private UUID id;
  @Column(name = "document_id", nullable = false)
  private UUID documentId;
  @Column(name = "version_no", nullable = false)
  private int versionNo;
  @Column(nullable = false)
  private String filename;
  @Column(name = "content_type", nullable = false)
  private String contentType;
  @Column(name = "size_bytes", nullable = false)
  private long sizeBytes;
  @Column(nullable = false)
  private String sha256;
  @Column(name = "storage_key", nullable = false)
  private String storageKey;
  @Column(name = "extracted_text")
  private String extractedText;
  @Column(name = "uploaded_by", nullable = false)
  private String uploadedBy;
  @Column(name = "uploaded_at", nullable = false)
  private Instant uploadedAt;

  protected DocumentVersion() {
  }

  public DocumentVersion(UUID documentId, int versionNo, String filename, String contentType, long sizeBytes,
      String sha256, String storageKey, String extractedText, String uploadedBy) {
    this.id = UUID.randomUUID();
    this.documentId = documentId;
    this.versionNo = versionNo;
    this.filename = filename;
    this.contentType = contentType;
    this.sizeBytes = sizeBytes;
    this.sha256 = sha256;
    this.storageKey = storageKey;
    this.extractedText = extractedText;
    this.uploadedBy = uploadedBy;
    this.uploadedAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public UUID getDocumentId() {
    return documentId;
  }

  public int getVersionNo() {
    return versionNo;
  }

  public String getFilename() {
    return filename;
  }

  public String getContentType() {
    return contentType;
  }

  public long getSizeBytes() {
    return sizeBytes;
  }

  public String getSha256() {
    return sha256;
  }

  public String getStorageKey() {
    return storageKey;
  }

  public String getUploadedBy() {
    return uploadedBy;
  }

  public Instant getUploadedAt() {
    return uploadedAt;
  }
}
