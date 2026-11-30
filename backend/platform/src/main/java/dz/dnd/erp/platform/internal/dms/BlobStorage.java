package dz.dnd.erp.platform.internal.dms;

/** Binary storage of document versions (MinIO/S3 in production, file system for development and tests). */
public interface BlobStorage {

  void put(String key, byte[] content, String contentType);

  byte[] get(String key);
}
