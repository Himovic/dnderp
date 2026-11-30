package dz.dnd.erp.masterdata;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Read API on business partners for other modules. */
public interface PartnerDirectory {

  record PartnerView(UUID id, UUID companyId, String code, String legalName, Set<String> roles, String rc,
      String nif, String nis, String status, int paymentTermsDays, BigDecimal creditLimit, String priceGroup,
      String salesRep, String currency) {
    public PartnerView {
      roles = Set.copyOf(roles);
    }

    public boolean hasRole(String role) {
      return roles.contains(role);
    }
  }

  /** A bank account; {@code changedAt} feeds the treasury anti-fraud control on recent RIB changes. */
  record BankAccountView(UUID id, UUID partnerId, String rib, String bankName, String currency, String status,
      String enteredBy, Instant changedAt, String callbackBy, Instant callbackAt) {
    public boolean verified() {
      return "ACTIVE".equals(status) && callbackAt != null;
    }
  }

  Optional<PartnerView> find(UUID partnerId);

  /** Throws {@code PARTNER_NOT_USABLE} unless the partner is ACTIVE and holds the role. */
  PartnerView requireUsable(UUID partnerId, String role);

  List<BankAccountView> bankAccounts(UUID partnerId);

  Optional<BankAccountView> activeBankAccount(UUID partnerId);
}
