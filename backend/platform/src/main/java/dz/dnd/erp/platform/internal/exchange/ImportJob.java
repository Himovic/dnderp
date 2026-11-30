package dz.dnd.erp.platform.internal.exchange;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "platform", name = "import_job")
public class ImportJob {

  @Id
  private UUID id;
  @Column(name = "object_type", nullable = false)
  private String objectType;
  @Column(nullable = false)
  private String filename;
  @Column(nullable = false)
  private String mode;
  @Column(nullable = false)
  private String status = "RUNNING";
  @Column(name = "total_rows", nullable = false)
  private int totalRows;
  @Column(name = "created_rows", nullable = false)
  private int createdRows;
  @Column(name = "updated_rows", nullable = false)
  private int updatedRows;
  @Column(name = "unchanged_rows", nullable = false)
  private int unchangedRows;
  @Column(name = "rejected_rows", nullable = false)
  private int rejectedRows;
  @Column(name = "file_sha256", nullable = false)
  private String fileSha256;
  @Column(name = "company_id")
  private UUID companyId;
  @Column(name = "started_by", nullable = false)
  private String startedBy;
  @Column(name = "started_at", nullable = false)
  private Instant startedAt;
  @Column(name = "finished_at")
  private Instant finishedAt;

  protected ImportJob() {
  }

  public ImportJob(String objectType, String filename, String mode, String fileSha256, UUID companyId,
      String startedBy) {
    this.id = UUID.randomUUID();
    this.objectType = objectType;
    this.filename = filename;
    this.mode = mode;
    this.fileSha256 = fileSha256;
    this.companyId = companyId;
    this.startedBy = startedBy;
    this.startedAt = Instant.now();
  }

  void count(String outcome) {
    totalRows++;
    switch (outcome) {
      case "CREATED" -> createdRows++;
      case "UPDATED" -> updatedRows++;
      case "UNCHANGED" -> unchangedRows++;
      default -> rejectedRows++;
    }
  }

  void finish() {
    this.status = rejectedRows == 0 ? "SUCCEEDED" : "PARTIAL";
    this.finishedAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public String getObjectType() {
    return objectType;
  }

  public String getFilename() {
    return filename;
  }

  public String getMode() {
    return mode;
  }

  public String getStatus() {
    return status;
  }

  public int getTotalRows() {
    return totalRows;
  }

  public int getCreatedRows() {
    return createdRows;
  }

  public int getUpdatedRows() {
    return updatedRows;
  }

  public int getUnchangedRows() {
    return unchangedRows;
  }

  public int getRejectedRows() {
    return rejectedRows;
  }

  public String getStartedBy() {
    return startedBy;
  }

  public Instant getStartedAt() {
    return startedAt;
  }

  public Instant getFinishedAt() {
    return finishedAt;
  }
}
