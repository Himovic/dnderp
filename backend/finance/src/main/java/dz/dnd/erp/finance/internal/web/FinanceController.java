package dz.dnd.erp.finance.internal.web;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.finance.internal.ledger.Account;
import dz.dnd.erp.finance.internal.ledger.ClosingService;
import dz.dnd.erp.finance.internal.ledger.Entry;
import dz.dnd.erp.finance.internal.ledger.EntryService;
import dz.dnd.erp.finance.internal.ledger.EntryService.LineCommand;
import dz.dnd.erp.finance.internal.ledger.FinanceSetupService;
import dz.dnd.erp.finance.internal.ledger.Journal;
import dz.dnd.erp.finance.internal.ledger.LedgerService;
import dz.dnd.erp.finance.internal.ledger.Period;
import dz.dnd.erp.finance.internal.ledger.PostingScheme;
import dz.dnd.erp.finance.internal.report.ReportService;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/v1/finance")
@Tag(name = "Finance")
class FinanceController {

  record AccountDto(UUID id, String number, String labelFr, String labelAr, int accountClass, String auxiliary,
      boolean lettering, boolean analyticRequired, boolean active) {
    static AccountDto of(Account a) {
      return new AccountDto(a.getId(), a.getNumber(), a.getLabelFr(), a.getLabelAr(), a.getAccountClass(),
          a.getAuxiliary(), a.isLettering(), a.isAnalyticRequired(), a.isActive());
    }
  }

  record JournalDto(String code, String label, String type, boolean attachmentRequired, BigDecimal threshold) {
    static JournalDto of(Journal j) {
      return new JournalDto(j.getCode(), j.getLabel(), j.getJournalType(), j.isAttachmentRequired(),
          j.getAttachmentThreshold());
    }
  }

  record PeriodDto(UUID id, int number, LocalDate startDate, LocalDate endDate, String status, String closedModules) {
    static PeriodDto of(Period p) {
      return new PeriodDto(p.getId(), p.getNumber(), p.getStartDate(), p.getEndDate(), p.getStatus(),
          String.join(",", p.modules()));
    }
  }

  record LineDto(UUID id, int lineNo, UUID accountId, UUID partnerId, String description, BigDecimal debit,
      BigDecimal credit, LocalDate dueDate, String lettering, Map<String, BigDecimal> analytics) {
  }

  record EntryDto(UUID id, String number, String status, LocalDate date, String reference, String description,
      BigDecimal totalDebit, BigDecimal totalCredit, String sourceType, String sourceId, UUID reversalOf,
      UUID reversedBy, String createdBy, String validatedBy, List<LineDto> lines) {
    static EntryDto of(Entry e) {
      return new EntryDto(e.getId(), e.getNumber(), e.getStatus(), e.getEntryDate(), e.getReference(),
          e.getDescription(), e.getTotalDebit(), e.getTotalCredit(), e.getSourceType(), e.getSourceId(),
          e.getReversalOf(), e.getReversedBy(), e.getCreatedBy(), e.getValidatedBy(), e.getLines().stream()
              .map(l -> new LineDto(l.getId(), l.getLineNo(), l.getAccountId(), l.getPartnerId(), l.getDescription(),
                  l.getDebit(), l.getCredit(), l.getDueDate(), l.getLetteringCode(), l.getAnalytics().stream()
                      .collect(java.util.stream.Collectors.toMap(a -> a.getAxisCode() + ":" + a.getValueCode(),
                          a -> a.getAmount(), BigDecimal::add)))).toList());
    }
  }

  record EntryCommand(UUID companyId, String journal, LocalDate date, String reference, String description,
      List<LineCommand> lines) {
  }

  record ReverseCommand(LocalDate date, String reason) {
  }

  record LetterCommand(UUID companyId, List<UUID> lineIds) {
  }

  record InitCommand(UUID companyId, int year) {
  }

  record AccountCommand(UUID companyId, String number, String labelFr, String labelAr) {
  }

  record JournalCommand(UUID companyId, String code, String label, String type, boolean attachmentRequired,
      BigDecimal attachmentThreshold) {
  }

  record AxisCommand(UUID companyId, String code, String label, String requiredForClasses) {
  }

  record ValueCommand(UUID companyId, String axis, String code, String label, String parentCode) {
  }

  record KeyCommand(UUID companyId, String code, String axis, Map<String, BigDecimal> distribution) {
  }

  record RateCommand(String currency, LocalDate date, String type, BigDecimal rate) {
  }

  record SchemeCommand(UUID companyId, String journalCode, String description, List<Map<String, Object>> rules) {
  }

  private final FinanceSetupService setup;
  private final EntryService entries;
  private final LedgerService ledger;
  private final ReportService reports;
  private final ClosingService closing;
  private final AccessControl access;

  FinanceController(FinanceSetupService setup, EntryService entries, LedgerService ledger, ReportService reports,
      ClosingService closing, AccessControl access) {
    this.setup = setup;
    this.entries = entries;
    this.ledger = ledger;
    this.reports = reports;
    this.closing = closing;
    this.access = access;
  }

  // ---- set-up ----

  @PostMapping("/setup/initialise")
  @Operation(summary = "SCF chart, default journals, fiscal year and cost-centre axis for a company")
  Map<String, Object> initialise(@RequestBody InitCommand cmd) {
    return Map.of("chart", setup.initialiseCompany(cmd.companyId(), cmd.year()).getId());
  }

  @GetMapping("/accounts")
  List<AccountDto> accounts(@RequestParam UUID companyId) {
    return setup.accounts(companyId).stream().map(AccountDto::of).toList();
  }

  @PostMapping("/accounts")
  @ResponseStatus(HttpStatus.CREATED)
  AccountDto createAccount(@RequestBody AccountCommand cmd) {
    return AccountDto.of(setup.createAccount(cmd.companyId(), cmd.number(), cmd.labelFr(), cmd.labelAr()));
  }

  @GetMapping("/journals")
  List<JournalDto> journals(@RequestParam UUID companyId) {
    return setup.journals(companyId).stream().map(JournalDto::of).toList();
  }

  @PutMapping("/journals")
  JournalDto configureJournal(@RequestBody JournalCommand cmd) {
    return JournalDto.of(setup.configureJournal(cmd.companyId(), cmd.code(), cmd.label(), cmd.type(),
        cmd.attachmentRequired(), cmd.attachmentThreshold()));
  }

  @PostMapping("/fiscal-years")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> openYear(@RequestBody InitCommand cmd) {
    return Map.of("code", setup.openFiscalYear(cmd.companyId(), cmd.year(), 1).getCode());
  }

  @GetMapping("/periods")
  List<PeriodDto> periods(@RequestParam UUID companyId) {
    return setup.periods(companyId).stream().map(PeriodDto::of).toList();
  }

  @PostMapping("/analytic/axes")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> axis(@RequestBody AxisCommand cmd) {
    return Map.of("id", setup.createAxis(cmd.companyId(), cmd.code(), cmd.label(), cmd.requiredForClasses()).getId());
  }

  @GetMapping("/analytic/values")
  List<Map<String, String>> values(@RequestParam UUID companyId, @RequestParam(defaultValue = "CC") String axis) {
    return setup.analyticValues(companyId, axis).stream()
        .map(v -> Map.of("code", v.getCode(), "label", v.getLabel())).toList();
  }

  @PostMapping("/analytic/values")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> value(@RequestBody ValueCommand cmd) {
    return Map.of("id", setup.addAnalyticValue(cmd.companyId(), cmd.axis(), cmd.code(), cmd.label(),
        cmd.parentCode()).getId());
  }

  @PostMapping("/analytic/allocation-keys")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> key(@RequestBody KeyCommand cmd) {
    return Map.of("code", setup.saveAllocationKey(cmd.companyId(), cmd.code(), cmd.axis(), cmd.distribution())
        .getCode());
  }

  @PutMapping("/exchange-rates")
  void rate(@RequestBody RateCommand cmd) {
    setup.setExchangeRate(cmd.currency(), cmd.date(), cmd.type() == null ? "SPOT" : cmd.type(), cmd.rate());
  }

  @GetMapping("/posting-schemes")
  List<Map<String, Object>> schemes() {
    return setup.schemes().stream().map((PostingScheme s) -> Map.<String, Object>of("eventType", s.getEventType(),
        "company", String.valueOf(s.getCompanyId()), "journal", s.getJournalCode(), "description", s.getDescription(),
        "rules", s.getRules())).toList();
  }

  @PutMapping("/posting-schemes/{eventType}")
  void saveScheme(@PathVariable String eventType, @RequestBody SchemeCommand cmd) {
    setup.saveScheme(cmd.companyId(), eventType, cmd.journalCode(), cmd.description(), cmd.rules());
  }

  // ---- entries ----

  @GetMapping("/entries")
  PageResponse<EntryDto> entries(@RequestParam UUID companyId, @RequestParam LocalDate from, @RequestParam LocalDate to,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return PageResponse.of(entries.list(companyId, from, to, PageRequest.of(Math.max(page, 0),
        Math.min(Math.max(size, 1), 500))), EntryDto::of);
  }

  @GetMapping("/entries/{id}")
  EntryDto entry(@PathVariable UUID id) {
    return EntryDto.of(entries.get(id));
  }

  @PostMapping("/entries")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Manual entry (draft; validated by another accountant)")
  EntryDto create(@RequestBody EntryCommand cmd) {
    return EntryDto.of(entries.createDraft(cmd.companyId(), cmd.journal(), cmd.date(), cmd.reference(),
        cmd.description(), cmd.lines()));
  }

  @PutMapping("/entries/{id}")
  EntryDto update(@PathVariable UUID id, @RequestBody EntryCommand cmd) {
    return EntryDto.of(entries.updateDraft(id, cmd.reference(), cmd.description(), cmd.lines()));
  }

  @PostMapping("/entries/{id}/validate")
  EntryDto validate(@PathVariable UUID id) {
    return EntryDto.of(entries.validate(id));
  }

  @DeleteMapping("/entries/{id}")
  void delete(@PathVariable UUID id) {
    entries.deleteDraft(id);
  }

  @GetMapping("/entries/{id}/history")
  @Operation(summary = "History of an entry: creation, draft updates (before / after), validation and number, reversal")
  List<dz.dnd.erp.platform.api.AuditTrail.Change> entryHistory(@PathVariable UUID id) {
    return entries.history(id);
  }

  @GetMapping("/history/{entityType}/{entityId}")
  @Operation(summary = "History of a finance object (Period, Journal, Lettering, AnalyticAxis, AnalyticValue, "
      + "AllocationKey, Account, PostingScheme, FiscalYear, ExchangeRate)")
  List<dz.dnd.erp.platform.api.AuditTrail.Change> history(@PathVariable String entityType,
      @PathVariable String entityId) {
    return entries.objectHistory(entityType, entityId);
  }

  @PostMapping("/entries/{id}/reverse")
  @Operation(summary = "Reversal of a validated entry (validated entries are immutable)")
  EntryDto reverse(@PathVariable UUID id, @RequestBody ReverseCommand cmd) {
    return EntryDto.of(entries.reverse(id, cmd.date(), cmd.reason()));
  }

  // ---- lettering ----

  @GetMapping("/open-items")
  List<Ledger.OpenItem> openItems(@RequestParam UUID companyId, @RequestParam UUID partnerId,
      @RequestParam String auxiliary) {
    access.require("finance:lettering:read");
    return ledger.openItems(companyId, partnerId, auxiliary);
  }

  @PostMapping("/lettering")
  Map<String, String> letter(@RequestBody LetterCommand cmd) {
    access.require("finance:lettering:create");
    return Map.of("code", ledger.letter(cmd.companyId(), cmd.lineIds()));
  }

  @PostMapping("/lettering/{code}/cancel")
  @Operation(summary = "Cancel a lettering with a reason (items open again; past aged balances unchanged)")
  Map<String, Integer> unletter(@PathVariable String code, @RequestParam UUID companyId,
      @RequestBody ReverseCommand cmd) {
    access.require("finance:lettering:update");
    return Map.of("lines", ledger.unletter(companyId, code, cmd.reason()));
  }

  @PostMapping("/lettering/auto")
  Map<String, Integer> autoLetter(@RequestParam UUID companyId, @RequestParam UUID partnerId,
      @RequestParam String auxiliary) {
    access.require("finance:lettering:create");
    return Map.of("lettered", ledger.autoLetter(companyId, partnerId, auxiliary));
  }

  // ---- reports ----

  @GetMapping("/reports/trial-balance")
  List<ReportService.BalanceLine> trialBalance(@RequestParam UUID companyId, @RequestParam LocalDate from,
      @RequestParam LocalDate to, @RequestParam(defaultValue = "") String prefix) {
    return reports.trialBalance(companyId, from, to, prefix);
  }

  @GetMapping("/reports/auxiliary-balance")
  List<ReportService.BalanceLine> auxiliaryBalance(@RequestParam UUID companyId, @RequestParam String auxiliary,
      @RequestParam LocalDate to) {
    return reports.auxiliaryBalance(companyId, auxiliary, to);
  }

  @GetMapping("/reports/general-ledger")
  List<ReportService.LedgerLine> generalLedger(@RequestParam UUID companyId, @RequestParam String account,
      @RequestParam LocalDate from, @RequestParam LocalDate to) {
    return reports.generalLedger(companyId, account, from, to);
  }

  @GetMapping("/reports/journal")
  List<Map<String, Object>> journal(@RequestParam UUID companyId, @RequestParam String journal,
      @RequestParam LocalDate from, @RequestParam LocalDate to) {
    return reports.journal(companyId, journal, from, to);
  }

  @GetMapping("/reports/aged-balance")
  List<ReportService.AgedLine> agedBalance(@RequestParam UUID companyId, @RequestParam String auxiliary,
      @RequestParam LocalDate asOf) {
    return reports.agedBalance(companyId, auxiliary, asOf);
  }

  @GetMapping("/reports/statement")
  @Operation(summary = "SCF statements: BALANCE_ASSETS, BALANCE_LIABILITIES, INCOME")
  List<ReportService.StatementLine> statement(@RequestParam UUID companyId, @RequestParam String report,
      @RequestParam LocalDate from, @RequestParam LocalDate to) {
    return reports.statement(companyId, report, from, to);
  }

  @GetMapping("/reports/cash-flow")
  List<Map<String, Object>> cashFlow(@RequestParam UUID companyId, @RequestParam LocalDate from,
      @RequestParam LocalDate to) {
    return reports.cashFlow(companyId, from, to);
  }

  // ---- closing ----

  @PostMapping("/periods/{id}/close")
  @Operation(summary = "Run the closing check-list and close the period when no blocking control fails")
  ClosingService.ClosingReport close(@PathVariable UUID id) {
    return closing.closePeriod(id);
  }

  @PostMapping("/periods/{id}/close-module")
  PeriodDto closeModule(@PathVariable UUID id, @RequestParam String module) {
    return PeriodDto.of(closing.closeModule(id, module));
  }

  @PostMapping("/periods/{id}/reopen")
  PeriodDto reopen(@PathVariable UUID id, @RequestParam String reason) {
    return PeriodDto.of(closing.reopen(id, reason));
  }

  @PostMapping("/fiscal-years/{id}/close")
  Map<String, Object> closeYear(@PathVariable UUID id) {
    return Map.of("status", closing.closeYear(id).getStatus());
  }

  @GetMapping("/closing-runs")
  List<Map<String, Object>> runs(@RequestParam UUID companyId) {
    return closing.runs(companyId);
  }
}
