package dz.dnd.erp.platform.internal.operations;

import com.fasterxml.jackson.databind.ObjectMapper;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.Errors;
import dz.dnd.erp.platform.internal.dms.DocumentService;
import dz.dnd.erp.platform.internal.persistence.ModuleFlywayMigrator;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSetMetaData;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reversibility (EXT-0439..0441): complete export of the data of one company, in an open format (one CSV per table,
 * UTF-8, header line) with a JSON manifest documenting every table (columns and types, row count, SHA-256). The rows of
 * a company are the rows carrying its {@code company_id} and, transitively, the rows referencing them by a foreign key
 * (document lines, versions…). The export is requested with a reason, validated by another user (SoD
 * {@code OPS_REVERSIBILITY_EXPORT}) who produces it, stored in the document store, verified against its manifest, and
 * every download is traced. Technical export: like a database dump it reads every module schema through the catalogue
 * (ADR 0020).
 */
@Service
@Transactional
public class ReversibilityService {

  /** Downloaded archive. */
  public record Archive(String filename, byte[] bytes) {
  }

  private static final String SELECT = """
      SELECT r.id, r.number, r.company_id AS "companyId", c.code AS "companyCode", r.reason, r.status,
             r.requested_by AS "requestedBy", r.requested_at AS "requestedAt", r.validated_by AS "validatedBy",
             r.validated_at AS "validatedAt", r.document_id AS "documentId", r.sha256, r.tables_count AS "tables",
             r.rows_count AS "rows", r.downloads
        FROM platform.reversibility_export r JOIN platform.company c ON c.id = r.company_id""";
  private static final Set<String> SKIPPED = Set.of("flyway_schema_history", "seed_history", "shedlock",
      "event_publication");

  private final JdbcTemplate jdbc;
  private final ModuleFlywayMigrator migrator;
  private final DocumentService documents;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final AuditTrail audit;
  private final Actors actors;
  private final ObjectMapper json = new ObjectMapper();

  ReversibilityService(JdbcTemplate jdbc, ModuleFlywayMigrator migrator, DocumentService documents,
      AccessControl access, SegregationOfDuties sod, AuditTrail audit, Actors actors) {
    this.jdbc = jdbc;
    this.migrator = migrator;
    this.documents = documents;
    this.access = access;
    this.sod = sod;
    this.audit = audit;
    this.actors = actors;
  }

  public Map<String, Object> request(UUID companyId, String reason) {
    access.require("platform:reversibility:create");
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Integer exists = jdbc.queryForObject("SELECT count(*) FROM platform.company WHERE id = ?", Integer.class,
        companyId);
    if (exists == null || exists == 0) {
      throw Errors.notFound("Company", companyId);
    }
    UUID id = UUID.randomUUID();
    Long seq = jdbc.queryForObject("SELECT count(*) + 1 FROM platform.reversibility_export", Long.class);
    jdbc.update("""
        INSERT INTO platform.reversibility_export (id, number, company_id, reason, status, requested_by, requested_at)
        VALUES (?, ?, ?, ?, 'REQUESTED', ?, now())""", id, "REV-" + seq + "-" + id.toString().substring(0, 8),
        companyId, reason.trim(), actors.current());
    Map<String, Object> row = get(id, false);
    audit.record("platform", "ReversibilityExport", id.toString(), "REQUEST", null, snapshot(row), reason, companyId);
    return row;
  }

  /** Validation by another user: the archive is produced and stored. */
  public Map<String, Object> validate(UUID id) {
    access.require("platform:reversibility:validate");
    Map<String, Object> before = get(id, false);
    if (!"REQUESTED".equals(before.get("status"))) {
      throw Errors.conflict("OPS_REVERSIBILITY_NOT_REQUESTED", before.get("status"));
    }
    sod.assertDistinct("OPS_REVERSIBILITY_EXPORT", (String) before.get("requestedBy"), actors.current());
    UUID companyId = (UUID) before.get("companyId");
    Produced produced = produce(companyId, (String) before.get("number"));
    var doc = documents.attachTrusted(companyId, "ReversibilityExport", id.toString(), "REVERSIBILITY",
        "Export de réversibilité " + before.get("number"), before.get("number") + ".zip", "application/zip",
        produced.zip());
    jdbc.update("""
        UPDATE platform.reversibility_export SET status = 'PRODUCED', validated_by = ?, validated_at = now(),
          document_id = ?, manifest = ?, sha256 = ?, tables_count = ?, rows_count = ?, version = version + 1
         WHERE id = ?""", actors.current(), doc.id(), produced.manifest(), doc.sha256(), produced.tables(),
        produced.rows(), id);
    Map<String, Object> after = get(id, false);
    audit.record("platform", "ReversibilityExport", id.toString(), "PRODUCE", snapshot(before), snapshot(after), null,
        companyId);
    return after;
  }

  public Map<String, Object> reject(UUID id, String comment) {
    access.require("platform:reversibility:validate");
    if (comment == null || comment.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Map<String, Object> before = get(id, false);
    if (!"REQUESTED".equals(before.get("status"))) {
      throw Errors.conflict("OPS_REVERSIBILITY_NOT_REQUESTED", before.get("status"));
    }
    sod.assertDistinct("OPS_REVERSIBILITY_EXPORT", (String) before.get("requestedBy"), actors.current());
    jdbc.update("""
        UPDATE platform.reversibility_export SET status = 'REJECTED', validated_by = ?, validated_at = now(),
          version = version + 1 WHERE id = ?""", actors.current(), id);
    Map<String, Object> after = get(id, false);
    audit.record("platform", "ReversibilityExport", id.toString(), "REJECT", snapshot(before), snapshot(after),
        comment, (UUID) before.get("companyId"));
    return after;
  }

  /** Download (traced, counted). */
  public Archive download(UUID id) {
    access.require("platform:reversibility:read");
    Map<String, Object> row = produced(id);
    byte[] bytes = documents.contentTrusted((UUID) row.get("documentId"), null).bytes();
    jdbc.update("UPDATE platform.reversibility_export SET downloads = downloads + 1 WHERE id = ?", id);
    jdbc.update("""
        INSERT INTO platform.export_log (id, actor, object_type, format, row_count, filters, exported_at)
        VALUES (?, ?, 'reversibility', 'zip', ?, ?, now())""", UUID.randomUUID(), actors.current(),
        ((Number) row.get("rows")).intValue(), "company=" + row.get("companyCode") + ";export=" + row.get("number"));
    audit.record("platform", "ReversibilityExport", id.toString(), "DOWNLOAD", null,
        Map.of("downloads", ((Number) row.get("downloads")).intValue() + 1), null, (UUID) row.get("companyId"));
    return new Archive(row.get("number") + ".zip", bytes);
  }

  /** Re-reads the stored archive and checks every file against the manifest. */
  @Transactional(readOnly = true)
  public Map<String, Object> verify(UUID id) {
    access.require("platform:reversibility:read");
    Map<String, Object> row = produced(id);
    byte[] bytes = documents.contentTrusted((UUID) row.get("documentId"), null).bytes();
    Map<String, String> actual = new TreeMap<>();
    String manifestText = null;
    try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
        byte[] content = zip.readAllBytes();
        if ("manifest.json".equals(e.getName())) {
          manifestText = new String(content, StandardCharsets.UTF_8);
        } else if (e.getName().startsWith("data/")) {
          actual.put(e.getName(), sha256(content));
        }
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    List<String> mismatches = new ArrayList<>();
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> manifest = json.readValue(manifestText == null ? "{}" : manifestText, Map.class);
      @SuppressWarnings("unchecked")
      List<Map<String, Object>> tables = (List<Map<String, Object>>) manifest.getOrDefault("tables", List.of());
      for (Map<String, Object> t : tables) {
        if (!String.valueOf(t.get("sha256")).equals(actual.remove(String.valueOf(t.get("file"))))) {
          mismatches.add(String.valueOf(t.get("file")));
        }
      }
    } catch (IOException e) {
      mismatches.add("manifest.json");
    }
    mismatches.addAll(actual.keySet());
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("number", row.get("number"));
    result.put("valid", mismatches.isEmpty() && sha256(bytes).equals(row.get("sha256")));
    result.put("mismatches", mismatches);
    return result;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(UUID id) {
    access.require("platform:reversibility:read");
    return get(id, true);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(UUID companyId, int page, int size) {
    access.require("platform:reversibility:read");
    int limit = Math.min(Math.max(1, size), 500);
    String where = " WHERE (CAST(? AS UUID) IS NULL OR r.company_id = ?)";
    Long total = jdbc.queryForObject("SELECT count(*) FROM platform.reversibility_export r" + where, Long.class,
        companyId, companyId);
    List<Map<String, Object>> rows = jdbc.queryForList(SELECT + where
        + " ORDER BY r.requested_at DESC, r.id LIMIT ? OFFSET ?", companyId, companyId, limit,
        (long) Math.max(0, page) * limit);
    long count = total == null ? 0 : total;
    return new PageResponse<>(rows, Math.max(0, page), limit, count, (int) ((count + limit - 1) / limit));
  }

  /** The manifest of a produced export. */
  @Transactional(readOnly = true)
  public String manifest(UUID id) {
    access.require("platform:reversibility:read");
    produced(id);
    return jdbc.queryForObject("SELECT manifest FROM platform.reversibility_export WHERE id = ?", String.class, id);
  }

  // ---------------------------------------------------------------- production

  private record Produced(byte[] zip, String manifest, int tables, long rows) {
  }

  private record Table(String schema, String name) {
    String qualified() {
      return schema + "." + name;
    }
  }

  private Produced produce(UUID companyId, String number) {
    Map<Table, String> conditions = conditions(companyId);
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    List<Map<String, Object>> tables = new ArrayList<>();
    long total = 0;
    try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
      for (Map.Entry<Table, String> e : conditions.entrySet()) {
        Table t = e.getKey();
        String file = "data/" + t.qualified() + ".csv";
        zip.putNextEntry(new ZipEntry(file));
        MessageDigest digest = digest();
        OutputStream out = new java.security.DigestOutputStream(new NonClosing(zip), digest);
        long[] rows = {0};
        List<Map<String, String>> columns = new ArrayList<>();
        jdbc.query("SELECT * FROM " + t.qualified() + " WHERE " + e.getValue() + " ORDER BY 1", rs -> {
          try {
            ResultSetMetaData md = rs.getMetaData();
            if (rows[0] == 0) {
              List<String> header = new ArrayList<>();
              for (int i = 1; i <= md.getColumnCount(); i++) {
                header.add(md.getColumnName(i));
                columns.add(Map.of("name", md.getColumnName(i), "type", md.getColumnTypeName(i)));
              }
              out.write((csv(header) + "\n").getBytes(StandardCharsets.UTF_8));
            }
            List<String> values = new ArrayList<>();
            for (int i = 1; i <= md.getColumnCount(); i++) {
              values.add(rs.getString(i));
            }
            out.write((csv(values) + "\n").getBytes(StandardCharsets.UTF_8));
            rows[0]++;
          } catch (IOException io) {
            throw new UncheckedIOException(io);
          }
        });
        if (rows[0] == 0) {
          columns.addAll(columnsOf(t));
          out.write((csv(columns.stream().map(c -> c.get("name")).toList()) + "\n")
              .getBytes(StandardCharsets.UTF_8));
        }
        out.flush();
        zip.closeEntry();
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("schema", t.schema());
        entry.put("table", t.name());
        entry.put("file", file);
        entry.put("selection", e.getValue().replace(companyId.toString(), ":company"));
        entry.put("rows", rows[0]);
        entry.put("sha256", HexFormat.of().formatHex(digest.digest()));
        entry.put("columns", columns);
        tables.add(entry);
        total += rows[0];
      }
      Map<String, Object> manifest = new LinkedHashMap<>();
      manifest.put("format", "dd-erp-reversibility/1");
      manifest.put("export", number);
      manifest.put("companyId", companyId.toString());
      manifest.put("generatedAt", Instant.now().toString());
      manifest.put("generatedBy", actors.current());
      manifest.put("encoding", "UTF-8, CSV RFC 4180, header line, empty field = NULL");
      manifest.put("tables", tables);
      String manifestText = json.writerWithDefaultPrettyPrinter().writeValueAsString(manifest);
      zip.putNextEntry(new ZipEntry("manifest.json"));
      zip.write(manifestText.getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("README.txt"));
      zip.write(("D&D ERP — export de réversibilité " + number + "\n"
          + "Un fichier CSV par table (data/<schéma>.<table>.csv), décrit dans manifest.json (colonnes, types,\n"
          + "sélection, nombre de lignes, empreinte SHA-256). Schéma documenté : docs/operations/reversibility.md\n")
          .getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
      zip.finish();
      return new Produced(buffer.toByteArray(), manifestText, tables.size(), total);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Selection of every table: rows of the company ({@code company_id}), the company itself, then — until no table is
   * added — rows referencing a selected table through a single-column foreign key.
   */
  private Map<Table, String> conditions(UUID companyId) {
    Set<String> schemas = migrator.getSchemas().stream().map(s -> s.schema()).collect(Collectors.toSet());
    String literal = "'" + companyId + "'::uuid";
    Map<Table, String> conditions = new TreeMap<>((a, b) -> a.qualified().compareTo(b.qualified()));
    List<Table> all = new ArrayList<>();
    for (Map<String, Object> t : jdbc.queryForList("""
        SELECT table_schema, table_name FROM information_schema.tables WHERE table_type = 'BASE TABLE'
         ORDER BY table_schema, table_name""")) {
      Table table = new Table((String) t.get("table_schema"), (String) t.get("table_name"));
      if (schemas.contains(table.schema()) && !SKIPPED.contains(table.name())) {
        all.add(table);
      }
    }
    Set<String> withCompany = jdbc.queryForList("""
        SELECT table_schema || '.' || table_name FROM information_schema.columns WHERE column_name = 'company_id'""",
        String.class).stream().collect(Collectors.toSet());
    for (Table t : all) {
      if (t.qualified().equals("platform.company")) {
        conditions.put(t, "id = " + literal);
      } else if (withCompany.contains(t.qualified())) {
        conditions.put(t, "company_id = " + literal);
      }
    }
    List<Map<String, Object>> fks = jdbc.queryForList("""
        SELECT cn.nspname || '.' || c.relname AS child, att.attname AS column,
               pn.nspname || '.' || p.relname AS parent, ratt.attname AS ref
          FROM pg_constraint con
          JOIN pg_class c ON c.oid = con.conrelid JOIN pg_namespace cn ON cn.oid = c.relnamespace
          JOIN pg_class p ON p.oid = con.confrelid JOIN pg_namespace pn ON pn.oid = p.relnamespace
          JOIN pg_attribute att ON att.attrelid = con.conrelid AND att.attnum = con.conkey[1]
          JOIN pg_attribute ratt ON ratt.attrelid = con.confrelid AND ratt.attnum = con.confkey[1]
         WHERE con.contype = 'f' AND array_length(con.conkey, 1) = 1
         ORDER BY 1, 2""");
    Map<String, Table> byName = new LinkedHashMap<>();
    all.forEach(t -> byName.put(t.qualified(), t));
    boolean added = true;
    while (added) {
      added = false;
      for (Map<String, Object> fk : fks) {
        Table child = byName.get((String) fk.get("child"));
        Table parent = byName.get((String) fk.get("parent"));
        if (child != null && parent != null && !conditions.containsKey(child) && conditions.containsKey(parent)
            && !child.equals(parent)) {
          conditions.put(child, "\"" + fk.get("column") + "\" IN (SELECT \"" + fk.get("ref") + "\" FROM "
              + parent.qualified() + " WHERE " + conditions.get(parent) + ")");
          added = true;
        }
      }
    }
    return conditions;
  }

  private List<Map<String, String>> columnsOf(Table t) {
    return jdbc.queryForList("""
        SELECT column_name, data_type FROM information_schema.columns WHERE table_schema = ? AND table_name = ?
         ORDER BY ordinal_position""", t.schema(), t.name()).stream()
        .map(c -> Map.of("name", (String) c.get("column_name"), "type", (String) c.get("data_type"))).toList();
  }

  private Map<String, Object> produced(UUID id) {
    Map<String, Object> row = get(id, false);
    if (!"PRODUCED".equals(row.get("status"))) {
      throw Errors.conflict("OPS_REVERSIBILITY_NOT_PRODUCED", row.get("status"));
    }
    return row;
  }

  private Map<String, Object> get(UUID id, boolean withHistory) {
    List<Map<String, Object>> rows = jdbc.queryForList(SELECT + " WHERE r.id = ?", id);
    if (rows.isEmpty()) {
      throw Errors.notFound("ReversibilityExport", id);
    }
    Map<String, Object> row = new LinkedHashMap<>(rows.get(0));
    if (withHistory) {
      row.put("history", audit.history("platform", "ReversibilityExport", id.toString()));
    }
    return row;
  }

  private static Map<String, Object> snapshot(Map<String, Object> row) {
    Map<String, Object> s = new LinkedHashMap<>();
    for (String k : List.of("number", "companyCode", "status", "validatedBy", "sha256", "tables", "rows")) {
      s.put(k, String.valueOf(row.get(k)));
    }
    return s;
  }

  static String csv(List<String> values) {
    return values.stream().map(v -> {
      if (v == null) {
        return "";
      }
      boolean quote = v.isEmpty() || v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r");
      return quote ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
    }).collect(Collectors.joining(","));
  }

  private static MessageDigest digest() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String sha256(byte[] bytes) {
    return HexFormat.of().formatHex(digest().digest(bytes));
  }

  /** Lets a digest stream wrap the zip entry without closing the archive. */
  private static final class NonClosing extends java.io.FilterOutputStream {
    NonClosing(OutputStream out) {
      super(out);
    }

    @Override
    public void write(byte[] b, int off, int len) throws IOException {
      out.write(b, off, len);
    }

    @Override
    public void close() throws IOException {
      flush();
    }
  }
}
