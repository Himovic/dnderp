package dz.dnd.erp.masterdata;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

/**
 * Creation of partners by other modules (CRM conversion, portals): the partner is created in DRAFT and only
 * becomes usable once its data owner validates it (data governance). The caller needs
 * {@code masterdata:partner:create}.
 */
public interface PartnerOnboarding {

  record Proposal(String code, String legalName, String legalForm, Set<String> roles, String rc, String nif,
      String nis, Integer paymentTermsDays, BigDecimal creditLimit, String priceGroup, String salesRep) {
  }

  UUID propose(UUID companyId, Proposal proposal);
}
