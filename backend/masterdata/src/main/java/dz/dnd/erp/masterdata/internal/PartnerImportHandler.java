package dz.dnd.erp.masterdata.internal;

import dz.dnd.erp.masterdata.internal.partner.Partner;
import dz.dnd.erp.masterdata.internal.partner.PartnerAddress;
import dz.dnd.erp.masterdata.internal.partner.PartnerService;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Partner import (migration), matched on code; identifiers are validated exactly as in the UI. */
@Component
class PartnerImportHandler implements dz.dnd.erp.platform.api.ImportHandler {

  private final PartnerService partners;

  PartnerImportHandler(PartnerService partners) {
    this.partners = partners;
  }

  @Override
  public String objectType() {
    return "masterdata.partner";
  }

  @Override
  public String requiredPermission() {
    return "masterdata:partner:create";
  }

  @Override
  public List<Column> columns() {
    return List.of(new Column("code", true, "Code tiers (clé)"), new Column("legal_name", true, "Raison sociale"),
        new Column("legal_form", false, "SARL, SPA, EURL, PERSON…"),
        new Column("roles", true, "CUSTOMER|SUPPLIER|BREEDER|CARRIER|PROVIDER|EMPLOYEE"),
        new Column("rc", false, "Registre de commerce"), new Column("nif", false, "NIF"),
        new Column("nis", false, "NIS"),
        new Column("ai", false, "Article d'imposition"), new Column("payment_terms_days", false, "Délai de paiement"),
        new Column("credit_limit", false, "Plafond d'encours (DZD)"), new Column("address", false, "Adresse"),
        new Column("wilaya", false, "Wilaya"), new Column("commune", false, "Commune"));
  }

  @Override
  public RowOutcome process(Map<String, String> row, Context context) {
    UUID company = context.companyId();
    if (company == null) {
      throw new RowRejected("companyId", "Société obligatoire pour l'import de tiers");
    }
    Set<String> roles = Arrays.stream(row.get("roles").split("[|;,]")).map(String::trim).filter(s -> !s.isEmpty())
        .collect(Collectors.toSet());
    BigDecimal credit;
    Integer terms;
    try {
      credit = blank(row.get("credit_limit")) == null ? null
          : new BigDecimal(row.get("credit_limit").replace(',', '.'));
      terms = blank(row.get("payment_terms_days")) == null ? null
          : Integer.valueOf(row.get("payment_terms_days").trim());
    } catch (NumberFormatException e) {
      throw new RowRejected(null, "Nombre invalide : " + e.getMessage());
    }
    Partner.Attributes a = new Partner.Attributes(row.get("legal_name"), blank(row.get("legal_form")), roles,
        blank(row.get("rc")), blank(row.get("nif")), blank(row.get("nis")), blank(row.get("ai")), "DZD", terms, credit,
        null, null);
    List<PartnerAddress> addresses = blank(row.get("address")) == null ? List.of()
        : List.of(new PartnerAddress("BILLING", row.get("address"), blank(row.get("wilaya")),
            blank(row.get("commune")), null));
    var existing = partners.search(company, row.get("code"), "", org.springframework.data.domain.PageRequest.of(0, 5))
        .stream().filter(p -> p.getCode().equals(row.get("code"))).findFirst();
    if (existing.isEmpty()) {
      partners.create(company, row.get("code"), a, addresses, List.of());
      return RowOutcome.CREATED;
    }
    Partner p = existing.get();
    boolean same = Objects.equals(p.getLegalName(), a.legalName()) && p.roleSet().equals(roles)
        && Objects.equals(p.getRc(), a.rc()) && Objects.equals(p.getNif(), a.nif())
        && Objects.equals(p.getNis(), a.nis())
        && (credit == null ? p.getCreditLimit() == null : p.getCreditLimit() != null
            && p.getCreditLimit().compareTo(credit) == 0);
    if (same) {
      return RowOutcome.UNCHANGED;
    }
    partners.update(p.getId(), a, addresses.isEmpty() ? null : addresses, null);
    return RowOutcome.UPDATED;
  }

  private static String blank(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }
}
