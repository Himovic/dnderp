package dz.dnd.erp.platform.api;

import java.util.UUID;

/** Append-only, hash-chained audit log. Records are written in the caller's transaction. */
public interface AuditTrail {

  void record(String module, String entityType, String entityId, String action, Object before,
      Object after, String reason, UUID companyId);

  default void record(String module, String entityType, Object entityId, String action, Object before,
      Object after) {
    record(module, entityType, String.valueOf(entityId), action, before, after, null, null);
  }
}
