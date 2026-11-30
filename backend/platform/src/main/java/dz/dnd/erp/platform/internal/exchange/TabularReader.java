package dz.dnd.erp.platform.internal.exchange;

import dz.dnd.erp.platform.api.BusinessException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

/** Reads CSV (comma or semicolon, UTF-8 with or without BOM) and XLSX files into header-keyed rows. */
final class TabularReader {

  private TabularReader() {
  }

  static List<Map<String, String>> read(String filename, byte[] content) {
    String name = filename == null ? "" : filename.toLowerCase(java.util.Locale.ROOT);
    try {
      return name.endsWith(".xlsx") || name.endsWith(".xls") ? xlsx(content) : csv(content);
    } catch (IOException | RuntimeException e) {
      throw new BusinessException("IMPORT_FILE_UNREADABLE", e.getMessage());
    }
  }

  private static List<Map<String, String>> csv(byte[] content) throws IOException {
    String text = new String(content, StandardCharsets.UTF_8);
    if (text.startsWith("﻿")) {
      text = text.substring(1);
    }
    String firstLine = text.lines().findFirst().orElse("");
    char delimiter = firstLine.chars().filter(c -> c == ';').count() >= firstLine.chars().filter(c -> c == ',').count()
        ? ';' : ',';
    List<Map<String, String>> rows = new ArrayList<>();
    try (Reader reader = new InputStreamReader(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),
        StandardCharsets.UTF_8);
        CSVParser parser = CSVFormat.DEFAULT.builder().setDelimiter(delimiter).setHeader()
            .setSkipHeaderRecord(true).setTrim(true).setIgnoreEmptyLines(true).get().parse(reader)) {
      for (CSVRecord record : parser) {
        Map<String, String> row = new LinkedHashMap<>();
        for (String h : parser.getHeaderNames()) {
          row.put(h.trim(), record.isMapped(h) && record.isSet(h) ? record.get(h) : "");
        }
        rows.add(row);
      }
    }
    return rows;
  }

  private static List<Map<String, String>> xlsx(byte[] content) throws IOException {
    List<Map<String, String>> rows = new ArrayList<>();
    DataFormatter fmt = new DataFormatter(java.util.Locale.ROOT);
    try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(content))) {
      Sheet sheet = wb.getSheetAt(0);
      Row header = sheet.getRow(sheet.getFirstRowNum());
      List<String> headers = new ArrayList<>();
      for (Cell c : header) {
        headers.add(fmt.formatCellValue(c).trim());
      }
      for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
        Row row = sheet.getRow(r);
        if (row == null) {
          continue;
        }
        Map<String, String> values = new LinkedHashMap<>();
        boolean empty = true;
        for (int i = 0; i < headers.size(); i++) {
          String v = fmt.formatCellValue(row.getCell(i)).trim();
          empty &= v.isEmpty();
          values.put(headers.get(i), v);
        }
        if (!empty) {
          rows.add(values);
        }
      }
    }
    return rows;
  }
}
