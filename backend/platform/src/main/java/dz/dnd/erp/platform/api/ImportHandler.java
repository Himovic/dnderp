package dz.dnd.erp.platform.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * SPI of the generic import tool (also used for data migration). One handler per object type,
 * idempotent: rows are matched on a natural key, so re-loading the same file changes nothing.
 */
public interface ImportHandler {

  enum RowOutcome { CREATED, UPDATED, UNCHANGED }

  record Column(String name, boolean required, String description) {
  }

  record Context(UUID companyId, boolean simulation, String actor) {
  }

  /** Thrown for a rejected row; the job continues with the next row. */
  class RowRejected extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final String field;

    public RowRejected(String field, String message) {
      super(message);
      this.field = field;
    }

    public String getField() {
      return field;
    }
  }

  String objectType();

  /** Permission required to run the import, e.g. {@code masterdata:item:create}. */
  String requiredPermission();

  List<Column> columns();

  /**
   * Validates and (unless simulating) persists one row. Runs in its own transaction; in simulation
   * the transaction is rolled back after the row.
   */
  RowOutcome process(Map<String, String> row, Context context);
}
