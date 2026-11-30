package dz.dnd.erp.masterdata.internal.partner;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/** Business partner with legal identifiers (RC, NIF, NIS, AI) and multiple roles. */
@Entity
@Table(schema = "masterdata", name = "partner")
public class Partner extends CompanyScopedEntity {

  public enum Status { DRAFT, ACTIVE, BLOCKED }

  @Column(nullable = false)
  private String code;
  @Column(name = "legal_name", nullable = false)
  private String legalName;
  @Column(name = "legal_form", nullable = false)
  private String legalForm = "SARL";
  @Column(nullable = false)
  private String roles;
  private String rc;
  private String nif;
  private String nis;
  private String ai;
  @Column(nullable = false)
  private String currency = "DZD";
  @Column(name = "payment_terms_days", nullable = false)
  private int paymentTermsDays = 30;
  @Column(name = "credit_limit", precision = 20, scale = 2)
  private BigDecimal creditLimit;
  @Column(name = "price_group")
  private String priceGroup;
  @Column(name = "sales_rep")
  private String salesRep;
  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Status status = Status.DRAFT;
  @Column(name = "validated_by")
  private String validatedBy;
  @Column(name = "validated_at")
  private Instant validatedAt;
  @Column(name = "block_reason")
  private String blockReason;

  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @JoinColumn(name = "partner_id", nullable = false)
  private List<PartnerAddress> addresses = new ArrayList<>();

  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @JoinColumn(name = "partner_id", nullable = false)
  private List<PartnerContact> contacts = new ArrayList<>();

  protected Partner() {
  }

  public Partner(UUID companyId, String code) {
    super(companyId);
    this.code = code;
  }

  /** Editable attributes. */
  public record Attributes(String legalName, String legalForm, Set<String> roles, String rc, String nif, String nis,
      String ai, String currency, Integer paymentTermsDays, BigDecimal creditLimit, String priceGroup,
      String salesRep) {
  }

  public void apply(Attributes a) {
    this.legalName = a.legalName();
    this.legalForm = a.legalForm() == null ? "SARL" : a.legalForm();
    this.roles = String.join(",", new TreeSet<>(a.roles()));
    this.rc = blankToNull(a.rc());
    this.nif = blankToNull(a.nif());
    this.nis = blankToNull(a.nis());
    this.ai = blankToNull(a.ai());
    this.currency = a.currency() == null ? "DZD" : a.currency();
    this.paymentTermsDays = a.paymentTermsDays() == null ? 30 : a.paymentTermsDays();
    this.creditLimit = a.creditLimit();
    this.priceGroup = a.priceGroup();
    this.salesRep = a.salesRep();
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }

  public void replaceAddresses(List<PartnerAddress> list) {
    addresses.clear();
    addresses.addAll(list);
  }

  public void replaceContacts(List<PartnerContact> list) {
    contacts.clear();
    contacts.addAll(list);
  }

  public void activate(String by) {
    this.status = Status.ACTIVE;
    this.validatedBy = by;
    this.validatedAt = Instant.now();
    this.blockReason = null;
  }

  public void block(String reason) {
    this.status = Status.BLOCKED;
    this.blockReason = reason;
  }

  public Set<String> roleSet() {
    return Arrays.stream(roles.split(",")).filter(s -> !s.isBlank()).collect(Collectors.toCollection(TreeSet::new));
  }

  public String getCode() {
    return code;
  }

  public String getLegalName() {
    return legalName;
  }

  public String getLegalForm() {
    return legalForm;
  }

  public String getRc() {
    return rc;
  }

  public String getNif() {
    return nif;
  }

  public String getNis() {
    return nis;
  }

  public String getAi() {
    return ai;
  }

  public String getCurrency() {
    return currency;
  }

  public int getPaymentTermsDays() {
    return paymentTermsDays;
  }

  public BigDecimal getCreditLimit() {
    return creditLimit;
  }

  public String getPriceGroup() {
    return priceGroup;
  }

  public String getSalesRep() {
    return salesRep;
  }

  public Status getStatus() {
    return status;
  }

  public String getValidatedBy() {
    return validatedBy;
  }

  public Instant getValidatedAt() {
    return validatedAt;
  }

  public String getBlockReason() {
    return blockReason;
  }

  public List<PartnerAddress> getAddresses() {
    return List.copyOf(addresses);
  }

  public List<PartnerContact> getContacts() {
    return List.copyOf(contacts);
  }
}
