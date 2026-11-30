package dz.dnd.erp.finance;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Accounting API used by every business module. Postings follow the parameterised scheme of the
 * event type (no account is hard-coded in business code) and are numbered and validated in the
 * caller's transaction.
 */
public interface Ledger {

  /**
   * A business event to account for.
   *
   * @param amounts amounts referenced by the scheme rules (e.g. net, vat, gross, amount)
   * @param accounts account variables referenced by the scheme (e.g. expenseAccount=601)
   * @param analytics analytic assignment axis → value code (or {@code KEY:<allocationKey>})
   */
  record PostingRequest(UUID companyId, String eventType, LocalDate date, String reference, String description,
      UUID partnerId, LocalDate dueDate, Map<String, BigDecimal> amounts, Map<String, String> accounts,
      Map<String, String> analytics, String sourceModule, String sourceType, String sourceId) {
    public PostingRequest {
      amounts = amounts == null ? Map.of() : Map.copyOf(amounts);
      accounts = accounts == null ? Map.of() : Map.copyOf(accounts);
      analytics = analytics == null ? Map.of() : Map.copyOf(analytics);
    }
  }

  /** Line of a posted entry. */
  record PostedLine(UUID lineId, String account, UUID partnerId, BigDecimal debit, BigDecimal credit) {
  }

  /** A validated entry. */
  record PostedEntry(UUID entryId, String number, LocalDate date, List<PostedLine> lines) {
    public PostedEntry {
      lines = List.copyOf(lines);
    }
  }

  /** An unlettered partner line (receivable or payable). */
  record OpenItem(UUID lineId, UUID entryId, String entryNumber, LocalDate date, LocalDate dueDate, String account,
      UUID partnerId, String reference, BigDecimal debit, BigDecimal credit) {
    public BigDecimal balance() {
      return debit.subtract(credit);
    }
  }

  /** A validated line of an account (bank reconciliation, drill-down). */
  record AccountLine(UUID lineId, UUID entryId, String entryNumber, LocalDate date, String reference,
      String description, BigDecimal debit, BigDecimal credit) {
    public BigDecimal signedAmount() {
      return debit.subtract(credit);
    }
  }

  /** Account balance with its group-chart mapping (consolidation). */
  record AccountBalance(String account, String groupAccount, int accountClass, BigDecimal balance) {
  }

  PostedEntry post(PostingRequest request);

  /** Validated lines of the accounts starting with the prefix between two dates. */
  List<AccountLine> accountLines(UUID companyId, String accountPrefix, LocalDate from, LocalDate to);

  /** Balances of every account over the dates (debit − credit). */
  List<AccountBalance> accountBalances(UUID companyId, LocalDate from, LocalDate to);

  /**
   * Balances per account of the entries involving one of the partners (intercompany eliminations):
   * every line of an entry having at least one line on these partners.
   */
  List<AccountBalance> intercompanyBalances(UUID companyId, java.util.Set<UUID> partnerIds, LocalDate from,
      LocalDate to);

  /** Open items of every partner on an auxiliary type, due on or before the date. */
  List<OpenItem> openItemsDue(UUID companyId, String auxiliary, LocalDate dueUntil);

  /** Balance of one partner on an auxiliary type (all dates up to {@code to}). */
  BigDecimal partnerBalance(UUID companyId, UUID partnerId, String auxiliary, LocalDate to);

  Optional<PostedEntry> findBySource(String sourceType, String sourceId);

  /** Reverses a validated entry (immutability: corrections are new entries). */
  PostedEntry reverse(UUID entryId, LocalDate date, String reason);

  /** Debit minus credit of the accounts starting with {@code accountPrefix} over the dates. */
  BigDecimal balance(UUID companyId, String accountPrefix, LocalDate from, LocalDate to);

  /** Same, restricted to an analytic value. */
  BigDecimal analyticBalance(UUID companyId, String accountPrefix, String axis, String value, LocalDate from,
      LocalDate to);

  /** Open items of a partner on auxiliary accounts (CUSTOMER or SUPPLIER), oldest first. */
  List<OpenItem> openItems(UUID companyId, UUID partnerId, String auxiliary);

  /** Letters lines whose balance is within the lettering tolerance; returns the lettering code. */
  String letter(UUID companyId, List<UUID> lineIds);

  /** Throws {@code FIN_ANALYTIC_VALUE_UNKNOWN} unless the value exists on the company's axis. */
  void requireAnalyticValue(UUID companyId, String axis, String value);

  /** Throws {@code FIN_PERIOD_CLOSED} if the period of the date is closed for the module. */
  void requireOpenPeriod(UUID companyId, LocalDate date, String module);

  /** Rate to DZD of a currency on a date (latest known rate of the type on or before the date). */
  BigDecimal exchangeRate(String currency, LocalDate date, String rateType);
}
