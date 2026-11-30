package dz.dnd.erp.platform.internal.exchange;

import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.internal.common.Actors;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Controlled exports (CSV/XLSX): every export is logged and audited. Rights are checked by callers. */
@Service
public class ExportService {

  private final JdbcTemplate jdbc;
  private final AuditTrail audit;
  private final Actors actors;

  ExportService(JdbcTemplate jdbc, AuditTrail audit, Actors actors) {
    this.jdbc = jdbc;
    this.audit = audit;
    this.actors = actors;
  }

  @Transactional
  public byte[] csv(String objectType, String filters, List<String> headers, List<List<Object>> rows) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (CSVPrinter printer = new CSVPrinter(new OutputStreamWriter(out, StandardCharsets.UTF_8),
        CSVFormat.DEFAULT.builder().setDelimiter(';').setHeader(headers.toArray(String[]::new)).get())) {
      out.write(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
      for (List<Object> row : rows) {
        printer.printRecord(row);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    log(objectType, "CSV", rows.size(), filters);
    return out.toByteArray();
  }

  @Transactional
  public byte[] xlsx(String objectType, String filters, List<String> headers, List<List<Object>> rows) {
    try (SXSSFWorkbook wb = new SXSSFWorkbook(500); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet(objectType.length() > 31 ? objectType.substring(0, 31) : objectType);
      Row header = sheet.createRow(0);
      for (int i = 0; i < headers.size(); i++) {
        header.createCell(i).setCellValue(headers.get(i));
      }
      int r = 1;
      for (List<Object> row : rows) {
        Row line = sheet.createRow(r++);
        for (int i = 0; i < row.size(); i++) {
          Object v = row.get(i);
          if (v instanceof Number n) {
            line.createCell(i).setCellValue(n.doubleValue());
          } else {
            line.createCell(i).setCellValue(v == null ? "" : v.toString());
          }
        }
      }
      wb.write(out);
      wb.dispose();
      log(objectType, "XLSX", rows.size(), filters);
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private void log(String objectType, String format, int count, String filters) {
    jdbc.update("INSERT INTO platform.export_log (id, actor, object_type, format, row_count, filters, exported_at)"
        + " VALUES (?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), actors.current(), objectType, format, count,
        filters == null ? null : filters.length() > 2000 ? filters.substring(0, 2000) : filters,
        Timestamp.from(Instant.now()));
    audit.record("platform", "Export", objectType, "EXPORT", null,
        Map.of("format", format, "rows", count, "filters", String.valueOf(filters)), null, null);
  }
}
