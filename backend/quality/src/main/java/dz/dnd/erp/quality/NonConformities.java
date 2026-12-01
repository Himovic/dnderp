package dz.dnd.erp.quality;

import java.util.UUID;

/** Quality API for other modules: non-conformities raised by the system (cold chain excursion, complaints...). */
public interface NonConformities {

  /**
   * Opens a non-conformity on behalf of the system; with a lot, the lot is isolated (Q2R PCI 3) and quality is
   * notified. Severity MINOR, MAJOR or CRITICAL.
   */
  UUID raise(UUID companyId, String source, String sourceRef, UUID lotId, String title, String description,
      String severity);
}
