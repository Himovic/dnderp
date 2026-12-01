package dz.dnd.erp.inventory;

import java.util.UUID;

/**
 * SPI checked before any release of a lot to AVAILABLE (Q2R PCI 2): a quality module refuses the release while the
 * lot record is not complete (open or rejected inspection...). Implementations throw a business exception.
 */
public interface LotReleaseGuard {

  void beforeRelease(UUID companyId, UUID lotId, String lotNumber);
}
