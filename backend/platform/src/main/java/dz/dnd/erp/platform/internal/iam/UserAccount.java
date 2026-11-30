package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/** ERP user (identity authenticated by Keycloak; validity dates and status managed here). */
@Entity
@Table(schema = "platform", name = "user_account")
public class UserAccount extends AuditableEntity {

  @Column(nullable = false, unique = true)
  private String username;
  @Column(name = "display_name", nullable = false)
  private String displayName;
  private String email;
  private String subject;
  @Column(name = "manager_username")
  private String managerUsername;
  @Column(name = "valid_from", nullable = false)
  private LocalDate validFrom = LocalDate.now();
  @Column(name = "valid_to")
  private LocalDate validTo;
  @Column(nullable = false)
  private boolean active = true;
  @Column(nullable = false)
  private String locale = "fr";
  @Column(name = "last_login_at")
  private Instant lastLoginAt;

  protected UserAccount() {
  }

  public UserAccount(String username, String displayName, String email) {
    this.username = username;
    this.displayName = displayName == null ? username : displayName;
    this.email = email;
  }

  public boolean isValidOn(LocalDate date) {
    return active && !date.isBefore(validFrom) && (validTo == null || !date.isAfter(validTo));
  }

  public void update(String displayName, String email, String managerUsername, LocalDate validFrom,
      LocalDate validTo, boolean active, String locale) {
    this.displayName = displayName;
    this.email = email;
    this.managerUsername = managerUsername;
    this.validFrom = validFrom == null ? this.validFrom : validFrom;
    this.validTo = validTo;
    this.active = active;
    this.locale = locale == null ? this.locale : locale;
  }

  public void loggedIn(String subject, Instant at) {
    this.subject = subject;
    this.lastLoginAt = at;
  }

  public void deactivate(LocalDate endDate) {
    this.active = false;
    this.validTo = endDate;
  }

  public String getUsername() {
    return username;
  }

  public String getDisplayName() {
    return displayName;
  }

  public String getEmail() {
    return email;
  }

  public String getManagerUsername() {
    return managerUsername;
  }

  public LocalDate getValidFrom() {
    return validFrom;
  }

  public LocalDate getValidTo() {
    return validTo;
  }

  public boolean isActive() {
    return active;
  }

  public String getLocale() {
    return locale;
  }

  public Instant getLastLoginAt() {
    return lastLoginAt;
  }
}
