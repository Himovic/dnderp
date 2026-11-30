package dz.dnd.erp.platform.internal.numbering;

import dz.dnd.erp.platform.persistence.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/** Numbering format, e.g. {@code FA-{YYYY}-{SEQ:6}} (tokens: YYYY, YY, MM, SITE, TYPE, SEQ:n). */
@Entity
@Table(schema = "platform", name = "numbering_format")
public class NumberingFormat extends CompanyScopedEntity {

  @Column(name = "document_type", nullable = false)
  private String documentType;
  @Column(nullable = false)
  private String pattern;
  @Column(name = "reset_policy", nullable = false)
  private String resetPolicy = "YEARLY";
  @Column(name = "per_site", nullable = false)
  private boolean perSite;
  @Column(nullable = false)
  private boolean gapless = true;

  protected NumberingFormat() {
  }

  public NumberingFormat(UUID companyId, String documentType, String pattern, String resetPolicy, boolean perSite,
      boolean gapless) {
    super(companyId);
    this.documentType = documentType;
    update(pattern, resetPolicy, perSite, gapless);
  }

  public final void update(String pattern, String resetPolicy, boolean perSite, boolean gapless) {
    this.pattern = pattern;
    this.resetPolicy = resetPolicy;
    this.perSite = perSite;
    this.gapless = gapless;
  }

  public String getDocumentType() {
    return documentType;
  }

  public String getPattern() {
    return pattern;
  }

  public String getResetPolicy() {
    return resetPolicy;
  }

  public boolean isPerSite() {
    return perSite;
  }

  public boolean isGapless() {
    return gapless;
  }
}
