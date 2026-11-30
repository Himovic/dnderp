package dz.dnd.erp.masterdata.internal.partner;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Partner bank account (RIB). A new or changed RIB stays PENDING_CALLBACK until another user records
 * a call-back verification with the partner (anti-fraud control PCI P2P-6).
 */
@Entity
@Table(schema = "masterdata", name = "partner_bank_account")
public class BankAccount extends AuditableEntity {

  @Column(name = "partner_id", nullable = false)
  private UUID partnerId;
  @Column(name = "bank_name")
  private String bankName;
  @Column(nullable = false)
  private String rib;
  private String iban;
  private String swift;
  @Column(nullable = false)
  private String currency = "DZD";
  @Column(nullable = false)
  private String status = "PENDING_CALLBACK";
  @Column(name = "entered_by", nullable = false)
  private String enteredBy;
  @Column(name = "entered_at", nullable = false)
  private Instant enteredAt;
  @Column(name = "callback_by")
  private String callbackBy;
  @Column(name = "callback_at")
  private Instant callbackAt;
  @Column(name = "callback_note")
  private String callbackNote;

  protected BankAccount() {
  }

  public BankAccount(UUID partnerId, String bankName, String rib, String iban, String swift, String currency,
      String enteredBy) {
    this.partnerId = partnerId;
    this.bankName = bankName;
    this.rib = rib;
    this.iban = iban;
    this.swift = swift;
    this.currency = currency == null ? "DZD" : currency;
    this.enteredBy = enteredBy;
    this.enteredAt = Instant.now();
  }

  public void verify(String by, String note, boolean confirmed) {
    this.callbackBy = by;
    this.callbackAt = Instant.now();
    this.callbackNote = note;
    this.status = confirmed ? "ACTIVE" : "REJECTED";
  }

  public void deactivate() {
    this.status = "INACTIVE";
  }

  public UUID getPartnerId() {
    return partnerId;
  }

  public String getBankName() {
    return bankName;
  }

  public String getRib() {
    return rib;
  }

  public String getIban() {
    return iban;
  }

  public String getSwift() {
    return swift;
  }

  public String getCurrency() {
    return currency;
  }

  public String getStatus() {
    return status;
  }

  public String getEnteredBy() {
    return enteredBy;
  }

  public Instant getEnteredAt() {
    return enteredAt;
  }

  public String getCallbackBy() {
    return callbackBy;
  }

  public Instant getCallbackAt() {
    return callbackAt;
  }

  public String getCallbackNote() {
    return callbackNote;
  }
}
