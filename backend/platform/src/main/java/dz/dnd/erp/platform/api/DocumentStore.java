package dz.dnd.erp.platform.api;

import java.util.List;
import java.util.UUID;

/** Attachments and electronic documents on any business entity (versioned, retained, searchable). */
public interface DocumentStore {

  record DocumentInfo(UUID id, String entityType, String entityId, String docType, String title,
      int currentVersion, String filename, String contentType, long size, String sha256) {
  }

  DocumentInfo attach(UUID companyId, String entityType, String entityId, String docType, String title,
      String filename, String contentType, byte[] content);

  List<DocumentInfo> list(String entityType, String entityId);

  /** True when at least one document of the given type is attached (mandatory evidence checks). */
  boolean hasDocument(String entityType, String entityId, String docType);
}
