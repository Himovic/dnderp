package dz.dnd.erp.platform.api;

import java.time.LocalDate;
import java.util.UUID;

/** Document numbers per company / document type / period / site, gapless for fiscal documents. */
public interface NumberingService {

  /**
   * Allocates the next number inside the caller's transaction: a rollback releases it, so the
   * sequence never has holes.
   */
  String next(UUID companyId, String documentType, LocalDate documentDate, String siteCode);

  default String next(UUID companyId, String documentType, LocalDate documentDate) {
    return next(companyId, documentType, documentDate, null);
  }
}
