package dz.dnd.erp.platform.internal.exchange;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(schema = "platform", name = "import_rejection")
public class ImportRejection {

  @Id
  private UUID id;
  @Column(name = "job_id", nullable = false)
  private UUID jobId;
  @Column(name = "row_number", nullable = false)
  private int rowNumber;
  private String field;
  @Column(nullable = false)
  private String message;
  @Column(name = "raw_row")
  private String rawRow;

  protected ImportRejection() {
  }

  public ImportRejection(UUID jobId, int rowNumber, String field, String message, String rawRow) {
    this.id = UUID.randomUUID();
    this.jobId = jobId;
    this.rowNumber = rowNumber;
    this.field = field;
    this.message = message.length() > 1000 ? message.substring(0, 1000) : message;
    this.rawRow = rawRow != null && rawRow.length() > 4000 ? rawRow.substring(0, 4000) : rawRow;
  }

  public int getRowNumber() {
    return rowNumber;
  }

  public String getField() {
    return field;
  }

  public String getMessage() {
    return message;
  }

  public String getRawRow() {
    return rawRow;
  }
}
