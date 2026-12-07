package dz.dnd.erp.masterdata.internal.partner;

import dz.dnd.erp.masterdata.MasterdataEvents;
import dz.dnd.erp.masterdata.PartnerDirectory;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Partners: legal identifier checks (formats are parameters), duplicate detection on NIF/RC and name,
 * validation circuit (creator ≠ validator), RIB entered under call-back verification by another user.
 */
@Service
@Transactional
public class PartnerService implements PartnerDirectory {

  static final Set<String> ROLES = Set.of("CUSTOMER", "SUPPLIER", "BREEDER", "CARRIER", "PROVIDER", "EMPLOYEE",
      "PROSPECT");
  static final Set<String> PERSON_FORMS = Set.of("PERSON", "PP", "INDIVIDUAL");

  private final PartnerRepository partners;
  private final BankAccountRepository accounts;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final Parameters parameters;
  private final AuditTrail audit;
  private final CurrentUserProvider users;
  private final Notifications notifications;
  private final ApplicationEventPublisher events;
  private final dz.dnd.erp.platform.api.ControlRules rules;

  PartnerService(PartnerRepository partners, BankAccountRepository accounts, AccessControl access,
      SegregationOfDuties sod, Parameters parameters, AuditTrail audit, CurrentUserProvider users,
      Notifications notifications, ApplicationEventPublisher events, dz.dnd.erp.platform.api.ControlRules rules) {
    this.partners = partners;
    this.accounts = accounts;
    this.access = access;
    this.sod = sod;
    this.parameters = parameters;
    this.audit = audit;
    this.users = users;
    this.notifications = notifications;
    this.events = events;
    this.rules = rules;
  }

  private String me() {
    return users.require().username();
  }

  /** Creation result with name-similarity warnings (exact NIF/RC duplicates are refused). */
  public record Saved(Partner partner, List<String> similarNames) {
    public Saved {
      similarNames = List.copyOf(similarNames);
    }
  }

  public Saved create(UUID companyId, String code, Partner.Attributes a, List<PartnerAddress> addresses,
      List<PartnerContact> contacts) {
    access.require("masterdata:partner:create");
    if (partners.findByCompanyIdAndCode(companyId, code).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", code);
    }
    validate(companyId, a, null);
    Partner partner = new Partner(companyId, code);
    partner.apply(a);
    checkAddresses(companyId, addresses);
    partner.replaceAddresses(addresses == null ? List.of() : addresses);
    partner.replaceContacts(contacts == null ? List.of() : contacts);
    partners.save(partner);
    audit.record("masterdata", "Partner", partner.getId().toString(), "CREATE", null, snapshot(partner), null,
        companyId);
    return new Saved(partner, similar(companyId, a.legalName(), partner.getId()));
  }

  public Saved update(UUID id, Partner.Attributes a, List<PartnerAddress> addresses, List<PartnerContact> contacts) {
    access.require("masterdata:partner:update");
    Partner partner = get(id);
    validate(partner.getCompanyId(), a, id);
    Map<String, Object> before = snapshot(partner);
    partner.apply(a);
    if (addresses != null) {
      checkAddresses(partner.getCompanyId(), addresses);
      partner.replaceAddresses(addresses);
    }
    if (contacts != null) {
      partner.replaceContacts(contacts);
    }
    audit.record("masterdata", "Partner", id.toString(), "UPDATE", before, snapshot(partner), null,
        partner.getCompanyId());
    return new Saved(partner, similar(partner.getCompanyId(), a.legalName(), id));
  }

  /**
   * Address control: kind from the parameterised list, street line, and for Algeria a wilaya of the reference list
   * (name or number, accents and case ignored) and a 5-digit postal code (parameterised pattern).
   */
  private void checkAddresses(UUID companyId, List<PartnerAddress> list) {
    if (list == null) {
      return;
    }
    List<String> kinds = java.util.Arrays.stream(parameters.string("masterdata.address.kinds", companyId,
        "BILLING,DELIVERY,HEAD_OFFICE,PICKUP").split(",")).map(String::trim).toList();
    List<String> wilayas = java.util.Arrays.stream(parameters.string("masterdata.address.wilayas", companyId,
        WILAYAS).split(",")).map(PartnerService::fold).toList();
    String postal = parameters.string("masterdata.address.postal-code.regex", companyId, "^[0-9]{5}$");
    for (PartnerAddress ad : list) {
      if (!kinds.contains(ad.getKind())) {
        throw new BusinessException("ADDRESS_KIND_INVALID", ad.getKind(), String.join(", ", kinds));
      }
      if (isBlank(ad.getLine1()) || ad.getLine1().trim().length() < 5) {
        throw new BusinessException("ADDRESS_LINE_REQUIRED");
      }
      if ("DZ".equals(ad.getCountry())) {
        String w = isBlank(ad.getWilaya()) ? "" : ad.getWilaya().trim();
        boolean byNumber = w.matches("[0-9]{1,2}") && Integer.parseInt(w) >= 1 && Integer.parseInt(w) <= wilayas.size();
        if (!byNumber && !wilayas.contains(fold(w))) {
          throw new BusinessException("ADDRESS_WILAYA_UNKNOWN", w);
        }
        if (!isBlank(ad.getPostalCode()) && !ad.getPostalCode().trim().matches(postal)) {
          throw new BusinessException("ADDRESS_POSTAL_CODE_FORMAT", ad.getPostalCode());
        }
      }
    }
  }

  /** The 58 wilayas (default reference list, parameter {@code masterdata.address.wilayas}). */
  public static final String WILAYAS = "Adrar,Chlef,Laghouat,Oum El Bouaghi,Batna,Béjaïa,Biskra,Béchar,Blida,Bouira,"
      + "Tamanrasset,Tébessa,Tlemcen,Tiaret,Tizi Ouzou,Alger,Djelfa,Jijel,Sétif,Saïda,Skikda,Sidi Bel Abbès,Annaba,"
      + "Guelma,Constantine,Médéa,Mostaganem,M'Sila,Mascara,Ouargla,Oran,El Bayadh,Illizi,Bordj Bou Arreridj,Boumerdès,"
      + "El Tarf,Tindouf,Tissemsilt,El Oued,Khenchela,Souk Ahras,Tipaza,Mila,Aïn Defla,Naâma,Aïn Témouchent,Ghardaïa,"
      + "Relizane,Timimoun,Bordj Badji Mokhtar,Ouled Djellal,Béni Abbès,In Salah,In Guezzam,Touggourt,Djanet,"
      + "El M'Ghair,El Meniaa";

  private static String fold(String s) {
    return java.text.Normalizer.normalize(s.trim(), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
        .replaceAll("[^A-Za-z0-9]", "").toUpperCase(java.util.Locale.ROOT);
  }

  private void validate(UUID companyId, Partner.Attributes a, UUID self) {
    if (a.legalName() == null || a.legalName().isBlank()) {
      throw new BusinessException("PARTNER_NAME_REQUIRED");
    }
    if (a.roles() == null || a.roles().isEmpty() || !ROLES.containsAll(a.roles())) {
      throw new BusinessException("PARTNER_ROLE_INVALID", String.valueOf(a.roles()));
    }
    boolean legalEntity = !PERSON_FORMS.contains(String.valueOf(a.legalForm()).toUpperCase(java.util.Locale.ROOT));
    boolean trading = a.roles().contains("CUSTOMER") || a.roles().contains("SUPPLIER");
    if (legalEntity && trading && parameters.bool("masterdata.partner.legal-ids.required", companyId, true)) {
      if (isBlank(a.rc())) {
        throw new BusinessException("PARTNER_RC_REQUIRED");
      }
      if (isBlank(a.nif())) {
        throw new BusinessException("PARTNER_NIF_REQUIRED");
      }
    }
    checkFormat(companyId, "rc", a.rc(), "^[0-9]{2}/[0-9]{2}-[0-9]{7} ?[A-Z] ?[0-9]{2}$", "PARTNER_RC_FORMAT");
    checkFormat(companyId, "nif", a.nif(), "^[0-9]{15}([0-9]{5})?$", "PARTNER_NIF_FORMAT");
    checkFormat(companyId, "nis", a.nis(), "^[0-9]{15}$", "PARTNER_NIS_FORMAT");
    checkFormat(companyId, "ai", a.ai(), "^[0-9]{11}$", "PARTNER_AI_FORMAT");
    if (!isBlank(a.nif()) && partners.findByCompanyIdAndNif(companyId, a.nif().trim()).stream()
        .anyMatch(p -> !p.getId().equals(self))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PARTNER_DUPLICATE_NIF", a.nif());
    }
    if (!isBlank(a.rc()) && partners.findByCompanyIdAndRc(companyId, a.rc().trim()).stream()
        .anyMatch(p -> !p.getId().equals(self))) {
      throw new BusinessException(HttpStatus.CONFLICT, "PARTNER_DUPLICATE_RC", a.rc());
    }
    if (a.creditLimit() != null && a.creditLimit().signum() < 0) {
      throw new BusinessException("PARTNER_CREDIT_LIMIT_INVALID");
    }
  }

  private void checkFormat(UUID companyId, String field, String value, String defaultRegex, String code) {
    if (isBlank(value)) {
      return;
    }
    String regex = parameters.string("masterdata.partner." + field + ".regex", companyId, defaultRegex);
    if (!value.trim().matches(regex)) {
      throw new BusinessException(code, value);
    }
  }

  private static boolean isBlank(String s) {
    return s == null || s.isBlank();
  }

  private List<String> similar(UUID companyId, String name, UUID exclude) {
    double threshold = parameters.decimal("masterdata.partner.duplicate.similarity", companyId,
        new BigDecimal("0.5")).doubleValue();
    return partners.findAllById(partners.similarNames(companyId, name, threshold, exclude)).stream()
        .map(p -> p.getCode() + " — " + p.getLegalName()).toList();
  }

  /** Validation by a user different from the creator (PCI on master data). */
  public Partner validatePartner(UUID id) {
    access.require("masterdata:partner:validate");
    Partner partner = get(id);
    sod.assertDistinct("MD_PARTNER_VALIDATION", partner.getCreatedBy(), me());
    // a trading partner is validated with a billing address (rule, BLOCK / WARN / OFF per company)
    boolean trading = partner.roleSet().contains("CUSTOMER") || partner.roleSet().contains("SUPPLIER");
    rules.enforce("MD_PARTNER_ADDRESS_REQUIRED", partner.getCompanyId(), trading && partner.getAddresses().stream()
        .noneMatch(a -> "BILLING".equals(a.getKind())), partner.getCode());
    String before = partner.getStatus().name();
    partner.activate(me());
    audit.record("masterdata", "Partner", id.toString(), "VALIDATE", Map.of("status", before),
        Map.of("status", "ACTIVE"), null, partner.getCompanyId());
    return partner;
  }

  public Partner block(UUID id, String reason) {
    access.require("masterdata:partner:validate");
    if (isBlank(reason)) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Partner partner = get(id);
    String before = partner.getStatus().name();
    partner.block(reason);
    audit.record("masterdata", "Partner", id.toString(), "BLOCK", Map.of("status", before),
        Map.of("status", "BLOCKED"), reason, partner.getCompanyId());
    return partner;
  }

  // ------------------------------------------------------------------ bank accounts

  public BankAccount addBankAccount(UUID partnerId, String bankName, String rib, String iban, String swift,
      String currency) {
    access.require("masterdata:bankaccount:update");
    Partner partner = get(partnerId);
    String normalised = LegalIds.normaliseRib(rib);
    if (parameters.bool("masterdata.rib.key-check", partner.getCompanyId(), true)
        && "DZD".equals(currency == null ? "DZD" : currency) && !LegalIds.isValidRib(normalised)) {
      throw new BusinessException("RIB_INVALID", rib);
    }
    BankAccount account = accounts.save(new BankAccount(partnerId, bankName, normalised, iban, swift, currency, me()));
    audit.record("masterdata", "BankAccount", account.getId().toString(), "CREATE", null,
        Map.of("partner", partner.getCode(), "rib", mask(normalised), "status", account.getStatus()),
        null, partner.getCompanyId());
    events.publishEvent(new MasterdataEvents.BankAccountChanged(partnerId, account.getId(), me(), Instant.now()));
    notifications.notifyRole("KEY_USER_FINANCE", "SECURITY", "RIB à vérifier par contre-appel",
        partner.getCode() + " — " + partner.getLegalName(), "/masterdata/partners/" + partnerId);
    return account;
  }

  /**
   * Records the call-back with the partner. Must be done by another user than the one who entered the RIB;
   * a confirmed RIB becomes ACTIVE and replaces the previous active one.
   */
  public BankAccount recordCallback(UUID accountId, boolean confirmed, String note) {
    access.require("masterdata:bankaccount:validate");
    BankAccount account = accounts.findById(accountId)
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "BankAccount", accountId));
    if (!"PENDING_CALLBACK".equals(account.getStatus())) {
      throw new BusinessException(HttpStatus.CONFLICT, "BANK_ACCOUNT_NOT_PENDING");
    }
    if (isBlank(note)) {
      throw new BusinessException("BANK_CALLBACK_NOTE_REQUIRED");
    }
    sod.assertDistinct("MD_BANK_CALLBACK", account.getEnteredBy(), me());
    if (confirmed) {
      accounts.findByPartnerIdOrderByEnteredAtDesc(account.getPartnerId()).stream()
          .filter(a -> "ACTIVE".equals(a.getStatus())).forEach(BankAccount::deactivate);
    }
    account.verify(me(), note, confirmed);
    audit.record("masterdata", "BankAccount", accountId.toString(), confirmed ? "CALLBACK_OK" : "CALLBACK_KO", null,
        Map.of("status", account.getStatus(), "rib", mask(account.getRib())), note, null);
    events.publishEvent(new MasterdataEvents.BankAccountVerified(account.getPartnerId(), accountId, me(),
        Instant.now()));
    return account;
  }

  static String mask(String rib) {
    return rib == null || rib.length() < 6 ? "****" : "*".repeat(rib.length() - 4) + rib.substring(rib.length() - 4);
  }

  // ------------------------------------------------------------------ queries

  @Transactional(readOnly = true)
  public Page<Partner> search(UUID companyId, String q, String role, Pageable pageable) {
    access.require("masterdata:partner:read");
    return partners.search(companyId, q == null ? "" : q, role == null ? "" : role, pageable);
  }

  @Transactional(readOnly = true)
  public Partner get(UUID id) {
    return partners.findById(id)
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Partner", id));
  }

  private static Map<String, Object> snapshot(Partner p) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("legalName", p.getLegalName());
    m.put("roles", p.roleSet().toString());
    m.put("rc", String.valueOf(p.getRc()));
    m.put("nif", String.valueOf(p.getNif()));
    m.put("nis", String.valueOf(p.getNis()));
    m.put("creditLimit", String.valueOf(p.getCreditLimit()));
    m.put("paymentTermsDays", p.getPaymentTermsDays());
    m.put("status", p.getStatus().name());
    return m;
  }

  // ------------------------------------------------------------------ PartnerDirectory

  @Override
  @Transactional(readOnly = true)
  public Optional<PartnerView> find(UUID partnerId) {
    return partners.findById(partnerId).map(PartnerService::view);
  }

  @Override
  @Transactional(readOnly = true)
  public PartnerView requireUsable(UUID partnerId, String role) {
    Partner p = get(partnerId);
    if (p.getStatus() != Partner.Status.ACTIVE || (role != null && !p.roleSet().contains(role))) {
      throw new BusinessException("PARTNER_NOT_USABLE", p.getCode(), p.getStatus(), String.valueOf(role));
    }
    return view(p);
  }

  @Override
  @Transactional(readOnly = true)
  public List<BankAccountView> bankAccounts(UUID partnerId) {
    return accounts.findByPartnerIdOrderByEnteredAtDesc(partnerId).stream().map(PartnerService::view).toList();
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<BankAccountView> activeBankAccount(UUID partnerId) {
    return bankAccounts(partnerId).stream().filter(a -> "ACTIVE".equals(a.status())).findFirst();
  }

  static PartnerView view(Partner p) {
    return new PartnerView(p.getId(), p.getCompanyId(), p.getCode(), p.getLegalName(), p.roleSet(), p.getRc(),
        p.getNif(), p.getNis(), p.getStatus().name(), p.getPaymentTermsDays(), p.getCreditLimit(), p.getPriceGroup(),
        p.getSalesRep(), p.getCurrency());
  }

  static BankAccountView view(BankAccount a) {
    return new BankAccountView(a.getId(), a.getPartnerId(), a.getRib(), a.getBankName(), a.getCurrency(),
        a.getStatus(), a.getEnteredBy(), a.getEnteredAt(), a.getCallbackBy(), a.getCallbackAt());
  }
}
