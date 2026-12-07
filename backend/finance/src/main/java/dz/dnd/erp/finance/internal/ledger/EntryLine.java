package dz.dnd.erp.finance.internal.ledger;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(schema = "finance", name = "entry_line")
public class EntryLine {

  @Id
  private UUID id;
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "entry_id", nullable = false)
  private Entry entry;
  @Column(name = "line_no", nullable = false)
  private int lineNo;
  @Column(name = "account_id", nullable = false)
  private UUID accountId;
  @Column(name = "partner_id")
  private UUID partnerId;
  private String description;
  @Column(nullable = false, precision = 20, scale = 2)
  private BigDecimal debit = BigDecimal.ZERO;
  @Column(nullable = false, precision = 20, scale = 2)
  private BigDecimal credit = BigDecimal.ZERO;
  @Column(nullable = false)
  private String currency = "DZD";
  @Column(name = "currency_amount", precision = 20, scale = 2)
  private BigDecimal currencyAmount;
  @Column(name = "exchange_rate", precision = 20, scale = 8)
  private BigDecimal exchangeRate;
  @Column(name = "due_date")
  private LocalDate dueDate;
  @Column(name = "lettering_code")
  private String letteringCode;
  @Column(name = "lettered_at")
  private Instant letteredAt;

  @OneToMany(mappedBy = "line", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  private List<LineAnalytic> analytics = new ArrayList<>();

  protected EntryLine() {
  }

  public EntryLine(UUID accountId, UUID partnerId, String description, BigDecimal debit, BigDecimal credit,
      LocalDate dueDate) {
    this.id = UUID.randomUUID();
    this.accountId = accountId;
    this.partnerId = partnerId;
    this.description = description;
    this.debit = scale(debit);
    this.credit = scale(credit);
    this.dueDate = dueDate;
  }

  private static BigDecimal scale(BigDecimal v) {
    return v == null ? BigDecimal.ZERO.setScale(2) : v.setScale(2, RoundingMode.HALF_UP);
  }

  void attach(Entry entry, int lineNo) {
    this.entry = entry;
    this.lineNo = lineNo;
  }

  public void foreignCurrency(String currency, BigDecimal amount, BigDecimal rate) {
    this.currency = currency;
    this.currencyAmount = amount;
    this.exchangeRate = rate;
  }

  public void addAnalytic(String axis, String value, BigDecimal amount) {
    analytics.add(new LineAnalytic(this, axis, value, amount));
  }

  public void letter(String code) {
    this.letteringCode = code;
    this.letteredAt = Instant.now();
  }

  void unletter() {
    this.letteringCode = null;
    this.letteredAt = null;
  }

  public BigDecimal amount() {
    return debit.signum() != 0 ? debit : credit;
  }

  public UUID getId() {
    return id;
  }

  public Entry getEntry() {
    return entry;
  }

  public int getLineNo() {
    return lineNo;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getPartnerId() {
    return partnerId;
  }

  public String getDescription() {
    return description;
  }

  public BigDecimal getDebit() {
    return debit;
  }

  public BigDecimal getCredit() {
    return credit;
  }

  public String getCurrency() {
    return currency;
  }

  public BigDecimal getCurrencyAmount() {
    return currencyAmount;
  }

  public LocalDate getDueDate() {
    return dueDate;
  }

  public String getLetteringCode() {
    return letteringCode;
  }

  public List<LineAnalytic> getAnalytics() {
    return List.copyOf(analytics);
  }
}
