package dz.dnd.erp.masterdata.internal.web;

import dz.dnd.erp.masterdata.PartnerDirectory.BankAccountView;
import dz.dnd.erp.masterdata.internal.partner.BankAccount;
import dz.dnd.erp.masterdata.internal.partner.Partner;
import dz.dnd.erp.masterdata.internal.partner.PartnerAddress;
import dz.dnd.erp.masterdata.internal.partner.PartnerContact;
import dz.dnd.erp.masterdata.internal.partner.PartnerService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/masterdata/partners")
@Tag(name = "Master data - Partners")
class PartnerController {

  record AddressDto(String kind, String line1, String wilaya, String commune, String postalCode) {
  }

  record ContactDto(String fullName, String jobTitle, String phone, String email) {
  }

  record PartnerCommand(UUID companyId, String code, Partner.Attributes attributes, List<AddressDto> addresses,
      List<ContactDto> contacts) {
  }

  record PartnerDto(UUID id, UUID companyId, String code, Partner.Attributes attributes, String status,
      String createdBy, String validatedBy, Instant validatedAt, List<AddressDto> addresses, List<ContactDto> contacts,
      List<String> similarNames, long version) {
  }

  record BankAccountCommand(String bankName, String rib, String iban, String swift, String currency) {
  }

  record CallbackCommand(boolean confirmed, String note) {
  }

  record ReasonCommand(String reason) {
  }

  private final PartnerService partners;

  PartnerController(PartnerService partners) {
    this.partners = partners;
  }

  @GetMapping
  PageResponse<PartnerDto> search(@RequestParam UUID companyId, @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String role, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return PageResponse.of(partners.search(companyId, q, role,
        PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 500), Sort.by("code"))),
        p -> toDto(p, List.of()));
  }

  @GetMapping("/{id}")
  PartnerDto get(@PathVariable UUID id) {
    return toDto(partners.get(id), List.of());
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create a partner (RC/NIF/NIS checks, duplicate detection)")
  PartnerDto create(@RequestBody PartnerCommand cmd) {
    var saved = partners.create(cmd.companyId(), cmd.code(), cmd.attributes(), addresses(cmd.addresses()),
        contacts(cmd.contacts()));
    return toDto(saved.partner(), saved.similarNames());
  }

  @PutMapping("/{id}")
  PartnerDto update(@PathVariable UUID id, @RequestBody PartnerCommand cmd) {
    var saved = partners.update(id, cmd.attributes(), cmd.addresses() == null ? null : addresses(cmd.addresses()),
        cmd.contacts() == null ? null : contacts(cmd.contacts()));
    return toDto(saved.partner(), saved.similarNames());
  }

  @PostMapping("/{id}/validate")
  PartnerDto validate(@PathVariable UUID id) {
    return toDto(partners.validatePartner(id), List.of());
  }

  @PostMapping("/{id}/block")
  PartnerDto block(@PathVariable UUID id, @RequestBody ReasonCommand cmd) {
    return toDto(partners.block(id, cmd.reason()), List.of());
  }

  @GetMapping("/{id}/bank-accounts")
  List<BankAccountView> bankAccounts(@PathVariable UUID id) {
    return partners.bankAccounts(id);
  }

  @PostMapping("/{id}/bank-accounts")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Enter a RIB (pending call-back verification by another user)")
  BankAccountView addBankAccount(@PathVariable UUID id, @RequestBody BankAccountCommand cmd) {
    BankAccount a = partners.addBankAccount(id, cmd.bankName(), cmd.rib(), cmd.iban(), cmd.swift(), cmd.currency());
    return partners.bankAccounts(id).stream().filter(v -> v.id().equals(a.getId())).findFirst().orElseThrow();
  }

  @PostMapping("/bank-accounts/{accountId}/callback")
  @Operation(summary = "Record the call-back verification of a RIB")
  BankAccountView callback(@PathVariable UUID accountId, @RequestBody CallbackCommand cmd) {
    BankAccount a = partners.recordCallback(accountId, cmd.confirmed(), cmd.note());
    return partners.bankAccounts(a.getPartnerId()).stream().filter(v -> v.id().equals(accountId)).findFirst()
        .orElseThrow();
  }

  private static List<PartnerAddress> addresses(List<AddressDto> list) {
    return list == null ? List.of() : list.stream()
        .map(a -> new PartnerAddress(a.kind(), a.line1(), a.wilaya(), a.commune(), a.postalCode())).toList();
  }

  private static List<PartnerContact> contacts(List<ContactDto> list) {
    return list == null ? List.of() : list.stream()
        .map(c -> new PartnerContact(c.fullName(), c.jobTitle(), c.phone(), c.email())).toList();
  }

  private static PartnerDto toDto(Partner p, List<String> similar) {
    return new PartnerDto(p.getId(), p.getCompanyId(), p.getCode(), new Partner.Attributes(p.getLegalName(),
        p.getLegalForm(), p.roleSet(), p.getRc(), p.getNif(), p.getNis(), p.getAi(), p.getCurrency(),
        p.getPaymentTermsDays(), p.getCreditLimit(), p.getPriceGroup(), p.getSalesRep()), p.getStatus().name(),
        p.getCreatedBy(), p.getValidatedBy(), p.getValidatedAt(),
        p.getAddresses().stream().map(a -> new AddressDto(a.getKind(), a.getLine1(), a.getWilaya(), a.getCommune(),
            a.getPostalCode())).toList(),
        p.getContacts().stream().map(c -> new ContactDto(c.getFullName(), c.getJobTitle(), c.getPhone(),
            c.getEmail())).toList(), similar, p.getVersion());
  }
}
