package dz.dnd.erp.masterdata.internal.partner;

import dz.dnd.erp.masterdata.PartnerOnboarding;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class PartnerOnboardingService implements PartnerOnboarding {

  private final PartnerService partners;

  PartnerOnboardingService(PartnerService partners) {
    this.partners = partners;
  }

  @Override
  public UUID propose(UUID companyId, Proposal p) {
    return partners.create(companyId, p.code(), new Partner.Attributes(p.legalName(), p.legalForm(), p.roles(), p.rc(),
        p.nif(), p.nis(), null, "DZD", p.paymentTermsDays(), p.creditLimit(), p.priceGroup(), p.salesRep()),
        List.of(), List.of()).partner().getId();
  }
}
