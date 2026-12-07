package dz.dnd.erp.platform.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Append-only, hash-chained audit log. Records are written in the caller's transaction. */
public interface AuditTrail {

  /** One change of a business object, oldest first in {@link #history}. */
  record Change(Instant occurredAt, String actor, String action, String before, String after, String reason) {
  }

  void record(String module, String entityType, String entityId, String action, Object before,
      Object after, String reason, UUID companyId);

  default void record(String module, String entityType, Object entityId, String action, Object before,
      Object after) {
    record(module, entityType, String.valueOf(entityId), action, before, after, null, null);
  }

  /**
   * Change history of one object of a module (no permission check: the calling module checks the right to read the
   * object itself).
   */
  List<Change> history(String module, String entityType, String entityId);
}
