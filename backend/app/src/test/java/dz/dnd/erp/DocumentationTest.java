package dz.dnd.erp;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dz.dnd.erp.testsupport.Requirement;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Documentation delivered with the code (EXT-0442..0444, DSI-168): required documents present, controlled header
 * (version, owner, author, distinct reviewer, review date), version history, valid internal links, ADR statuses,
 * change log per delivered phase and the published OpenAPI 3.1 description.
 */
class DocumentationTest {

  private static final List<String> HEADER = List.of("title", "version", "owner", "author", "reviewer", "reviewed");
  private static final Pattern LINK = Pattern.compile("\\]\\(([^)\\s]+)\\)|<img src=\"([^\"]+)\"");
  private static final Pattern HEADING = Pattern.compile("(?m)^#+\\s+(.+)$");

  private static Path root() {
    Path p = Path.of("").toAbsolutePath();
    while (p != null && !Files.exists(p.resolve("CHANGELOG.md"))) {
      p = p.getParent();
    }
    assertThat(p).as("repository root (CHANGELOG.md)").isNotNull();
    return p;
  }

  private static String read(Path p) {
    try {
      return Files.readString(p, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException(p.toString(), e);
    }
  }

  private static List<Path> markdown(Path dir) {
    try (Stream<Path> s = Files.walk(dir)) {
      return s.filter(f -> f.toString().endsWith(".md")).sorted().toList();
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Controlled documents: index, operations, user guides and the detailed manual. */
  private static List<Path> controlled() {
    Path docs = root().resolve("docs");
    List<Path> out = new ArrayList<>(List.of(docs.resolve("README.md")));
    out.addAll(markdown(docs.resolve("ops")));
    out.addAll(markdown(docs.resolve("user-guides")));
    out.addAll(markdown(docs.resolve("manuel")));
    return out;
  }

  /** GitHub-style anchor of a heading: lower case, punctuation removed, spaces replaced by hyphens. */
  private static String anchor(String heading) {
    return heading.trim().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}_\\- ]", "").replace(' ', '-');
  }

  private static List<String> anchors(Path doc) {
    List<String> out = new ArrayList<>();
    Matcher m = HEADING.matcher(read(doc).replaceAll("(?s)```.*?```", ""));
    while (m.find()) {
      out.add(anchor(m.group(1)));
    }
    return out;
  }

  private static Map<String, String> header(Path doc) {
    String text = read(doc);
    assertThat(text).as(doc + " header").startsWith("---\n");
    Map<String, String> h = new LinkedHashMap<>();
    for (String line : text.substring(4, text.indexOf("\n---", 4)).split("\n")) {
      int i = line.indexOf(':');
      h.put(line.substring(0, i).trim(), line.substring(i + 1).trim());
    }
    return h;
  }

  @Test
  @Requirement({"EXT-0442", "DSI-168"})
  void requiredDocumentsExistWithAControlledHeader() throws IOException {
    Path r = root();
    for (String required : List.of("docs/README.md", "docs/architecture.md", "docs/traceability.md",
        "docs/requirements/INDEX.md", "docs/user-guides/README.md", "docs/ops/installation.md",
        "docs/ops/backup-restore.md", "docs/ops/pra.md", "docs/ops/reversibility.md", "docs/ops/security.md",
        "docs/ops/monitoring.md", "docs/ops/upgrade.md", "CHANGELOG.md", "deploy/backup/backup.sh",
        "deploy/backup/restore.sh", "docs/manuel/README.md")) {
      assertThat(r.resolve(required)).as(required).isRegularFile();
    }
    // the detailed manual: technical chapters, functional chapters, illustrated demonstrations and annexes
    Path manual = r.resolve("docs/manuel");
    Map<String, Integer> chapters = Map.of("technique/T", 12, "fonctionnel/F", 13, "demonstrations/D", 12,
        "annexes/A", 10);
    chapters.forEach((prefix, count) -> assertThat(markdown(manual).stream()
        .filter(f -> manual.relativize(f).toString().replace('\\', '/').startsWith(prefix)).count())
        .as("manual chapters " + prefix).isGreaterThanOrEqualTo(count));
    for (Path demo : markdown(manual.resolve("demonstrations"))) {
      assertThat(read(demo)).as(demo + " screenshots").containsPattern("!\\[[^\\]]*\\]\\(\\.\\./img/demo/");
    }
    for (Path doc : controlled()) {
      assertThat(header(doc).keySet()).as(doc.toString()).containsAll(HEADER);
      assertThat(header(doc).values()).as(doc.toString()).allSatisfy(v -> assertThat(v).isNotBlank());
    }
    JsonNode api = new ObjectMapper().readTree(r.resolve("docs/api/dd-erp-openapi.json").toFile());
    assertThat(api.path("openapi").asText()).startsWith("3.1");
    assertThat(api.path("paths").size()).isGreaterThan(300);
  }

  @Test
  @Requirement({"EXT-0443"})
  void documentsAreReviewedByAnotherPersonAndTheirLinksResolve() {
    for (Path doc : controlled()) {
      Map<String, String> h = header(doc);
      assertThat(h.get("reviewer")).as(doc + " reviewer").isNotEqualToIgnoringCase(h.get("author"));
      assertThat(LocalDate.parse(h.get("reviewed"))).as(doc + " review date").isBeforeOrEqualTo(LocalDate.now());
    }
    Path r = root();
    List<Path> all = new ArrayList<>(markdown(r.resolve("docs")));
    all.add(r.resolve("CHANGELOG.md"));
    all.add(r.resolve("README.md"));
    List<String> broken = new ArrayList<>();
    for (Path doc : all) {
      if (!Files.exists(doc)) {
        continue;
      }
      Matcher m = LINK.matcher(read(doc).replaceAll("(?s)```.*?```", ""));
      while (m.find()) {
        String target = m.group(1) != null ? m.group(1) : m.group(2);
        if (target.contains("://") || target.startsWith("#") || target.startsWith("mailto:")) {
          continue;
        }
        String file = target.contains("#") ? target.substring(0, target.indexOf('#')) : target;
        Path resolved = doc.getParent().resolve(file).normalize();
        if (!Files.exists(resolved)) {
          broken.add(r.relativize(doc) + " -> " + target);
        } else if (target.contains("#") && file.endsWith(".md")
            && !anchors(resolved).contains(target.substring(target.indexOf('#') + 1))) {
          broken.add(r.relativize(doc) + " -> " + target + " (anchor)");
        }
      }
    }
    assertThat(broken).as("broken internal links").isEmpty();
    for (Path adr : markdown(r.resolve("docs/adr"))) {
      assertThat(read(adr)).as(adr + " status").containsPattern("(?m)^- Statut ?: ?\\S+");
    }
  }

  @Test
  @Requirement({"EXT-0444"})
  void documentsKeepTheirVersionHistoryAndEveryPhaseHasAChangeLogEntry() {
    for (Path doc : controlled()) {
      String text = read(doc);
      assertThat(text).as(doc + " history").contains("## Historique");
      List<String> rows = text.substring(text.indexOf("## Historique")).lines()
          .filter(l -> l.startsWith("| ") && !l.startsWith("| Version")).toList();
      assertThat(rows).as(doc + " history rows").isNotEmpty();
      String last = rows.get(rows.size() - 1).split("\\|")[1].trim();
      assertThat(last).as(doc + " last history version = header version").isEqualTo(header(doc).get("version"));
    }
    Path r = root();
    String changelog = read(r.resolve("CHANGELOG.md"));
    try (Stream<Path> plans = Files.list(r.resolve("docs/plans"))) {
      plans.map(p -> p.getFileName().toString()).filter(n -> n.matches("phase-\\d+\\.md")).forEach(n -> {
        String phase = n.replaceAll("\\D", "");
        assertThat(changelog).as("change log entry of phase " + phase).containsPattern("## \\[[0-9.]+\\] — "
            + "\\d{4}-\\d{2}-\\d{2} — Phase " + phase + "\\b");
      });
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    // ADRs are numbered without gaps: a decision is superseded, never deleted
    List<Integer> numbers = markdown(r.resolve("docs/adr")).stream()
        .map(p -> Integer.parseInt(p.getFileName().toString().substring(0, 4))).toList();
    for (int i = 0; i < numbers.size(); i++) {
      assertThat(numbers.get(i)).isEqualTo(i + 1);
    }
  }
}
