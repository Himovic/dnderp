package dz.dnd.erp.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import dz.dnd.erp.ai.internal.AssistantService;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import dz.dnd.erp.testsupport.TestUsers;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The AI service is simulated by a local HTTP server answering like the Python service. */
@SpringBootTest(classes = AiTestApplication.class)
@Import({PostgresTestConfiguration.class, TestUsers.class})
class AiIT {

  static final HttpServer SERVICE;
  static final AtomicBoolean UP = new AtomicBoolean(true);
  static final List<String> REQUESTS = new CopyOnWriteArrayList<>();

  static {
    try {
      SERVICE = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    SERVICE.createContext("/", ex -> {
      String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      String path = ex.getRequestURI().getPath();
      REQUESTS.add(path + " " + body);
      String answer;
      int status = 200;
      if (!UP.get()) {
        status = 503;
        answer = "{\"detail\":\"down\"}";
      } else if (path.equals("/health")) {
        answer = "{\"status\":\"UP\"}";
      } else if (path.equals("/forecast")) {
        answer = "{\"values\":[120.5,125.0,130.25],\"lower\":[110,112,115],\"upper\":[131,138,145],\"alpha\":0.5,"
            + "\"beta\":0.1,\"gamma\":0,\"season\":0,\"rmse\":4.2,\"method\":\"holt\"}";
      } else if (path.equals("/anomalies")) {
        answer = "{\"anomalies\":[{\"index\":2,\"value\":500.0,\"median\":100.0,\"score\":9.1,"
            + "\"direction\":\"HIGH\"}]}";
      } else {
        answer = "{\"invoice_number\":\"FA-2026-118\",\"invoice_date\":\"2026-11-30\",\"nif\":\"000216001234567\","
            + "\"net\":100000.0,\"vat\":19000.0,\"gross\":119000.0,\"confidence\":1.0,\"characters\":420}";
      }
      byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Content-Type", "application/json");
      ex.sendResponseHeaders(status, bytes.length);
      ex.getResponseBody().write(bytes);
      ex.close();
    });
    SERVICE.start();
  }

  @DynamicPropertySource
  static void aiUrl(DynamicPropertyRegistry r) {
    r.add("erp.ai.url", () -> "http://localhost:" + SERVICE.getAddress().getPort());
  }

  @AfterAll
  static void stop() {
    SERVICE.stop(0);
  }

  @Autowired
  TestUsers users;
  @Autowired
  AssistantService assistant;
  @Autowired
  OrganizationService organization;
  @Autowired
  JdbcTemplate jdbc;

  @AfterEach
  void logout() {
    users.clear();
    UP.set(true);
  }

  UUID company() {
    users.as("ai-admin", "ERP_ADMIN");
    String code = "AI" + UUID.randomUUID().toString().substring(0, 6);
    return organization.createCompany(new OrganizationService.CompanyCommand(code, "Société IA", null, null, null,
        null, true)).getId();
  }

  /** Monthly history of a KPI (snapshots of the BI module). */
  void history(UUID company, String code, double... values) {
    LocalDate start = LocalDate.now().withDayOfMonth(1).minusMonths(values.length - 1L);
    for (int i = 0; i < values.length; i++) {
      LocalDate p = start.plusMonths(i);
      jdbc.update("INSERT INTO bi.snapshot (id, company_id, kpi_code, period, period_end, value, level, duration_ms, "
          + "computed_by, computed_at, hash) VALUES (?, ?, ?, ?, ?, ?, 'NONE', 1, 'test', ?, 'x')", UUID.randomUUID(),
          company, code, Date.valueOf(p), Date.valueOf(p.plusMonths(1).minusDays(1)), BigDecimal.valueOf(values[i]),
          Timestamp.from(Instant.now()));
    }
  }

  @Test
  @Requirement(value = {"DSI-165"}, partial = true)
  void forecastIsProposedAndAcceptedAsATargetChangeValidatedByAnotherUser() {
    UUID company = company();
    history(company, "DSI_OPEN_INCIDENTS", 100, 110, 105, 115, 120, 118);
    // the KPI is configured without target (NULL): the current target of the proposal is empty
    jdbc.update("INSERT INTO bi.kpi (company_id, code, domain, unit, higher_is_better, label_fr, updated_by, updated_at) "
        + "VALUES (?, 'DSI_OPEN_INCIDENTS', 'DSI', 'COUNT', FALSE, 'Incidents ouverts', 'test', now())", company);
    users.as("ai-cdg", "MANAGEMENT_CONTROLLER");
    assertThat(assistant.status()).containsEntry("available", true);
    assertThatThrownBy(() -> assistant.forecastKpi(company, "DSI_RESOLUTION_HOURS", 3))
        .hasMessage("AI_HISTORY_TOO_SHORT");
    Map<String, Object> s = assistant.forecastKpi(company, "DSI_OPEN_INCIDENTS", 3);
    assertThat(s.get("status")).isEqualTo("PROPOSED");
    assertThat(REQUESTS).anyMatch(r -> r.startsWith("/forecast") && r.contains("[100.0,110.0,105.0,115.0,120.0,"
        + "118.0]"));
    @SuppressWarnings("unchecked")
    Map<String, Object> result = (Map<String, Object>) s.get("result");
    assertThat((List<?>) result.get("periods")).hasSize(3);
    assertThat(result).containsEntry("currentTarget", null);
    // nothing changed before the decision
    assertThat(jdbc.queryForObject("SELECT count(*) FROM bi.kpi_change WHERE company_id = ?", Long.class, company))
        .isZero();
    UUID id = (UUID) s.get("id");
    Map<String, Object> accepted = assistant.accept(id, "Objectif aligné sur la tendance", null);
    assertThat(accepted.get("status")).isEqualTo("ACCEPTED");
    assertThat((String) accepted.get("applied_reference")).startsWith("BI-CHANGE:");
    Map<String, Object> change = jdbc.queryForMap("SELECT * FROM bi.kpi_change WHERE company_id = ?", company);
    assertThat(change.get("requested_by")).isEqualTo("ai-cdg");
    assertThat((String) change.get("after_value")).contains("120.5");
    assertThat(change.get("decided_by")).as("pending the four-eyes validation of the BI module").isNull();
    // a decided proposal cannot be decided again
    assertThatThrownBy(() -> assistant.reject(id, "non")).hasMessage("AI_SUGGESTION_NOT_PROPOSED");
  }

  @Test
  @Requirement(value = {"DSI-165"}, partial = true)
  void anomalyNeedsTheAnalysisOfTheUserAndUnauthorisedUsersCannotDecide() {
    UUID company = company();
    history(company, "DSI_OPEN_INCIDENTS", 100, 98, 500, 102, 101);
    users.as("ai-cdg", "MANAGEMENT_CONTROLLER");
    Map<String, Object> s = assistant.anomaliesKpi(company, "DSI_OPEN_INCIDENTS");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> found = (List<Map<String, Object>>) ((Map<String, Object>) s.get("result"))
        .get("anomalies");
    assertThat(found).singleElement().satisfies(a -> assertThat(a.get("period")).isEqualTo(
        LocalDate.now().withDayOfMonth(1).minusMonths(2).toString()));
    UUID id = (UUID) s.get("id");
    users.as("ai-clerk", "STOREKEEPER");
    assertThatThrownBy(() -> assistant.accept(id, "Analyse faite", null)).hasMessage("ACCESS_DENIED");
    users.as("ai-cdg");
    assertThatThrownBy(() -> assistant.accept(id, "ok", null)).hasMessage("AI_ANALYSIS_REQUIRED");
    assertThat(assistant.accept(id, "Incident réseau du 12, ticket clôturé", null).get("status"))
        .isEqualTo("ACCEPTED");
  }

  @Test
  @Requirement(value = {"DSI-164"}, partial = true)
  void invoiceFieldsAreProposedAndAnUnavailableServiceNeverBlocks() {
    UUID company = company();
    users.as("ai-acc", "ACCOUNTANT");
    assertThatThrownBy(() -> assistant.extractInvoice(company, "facture.txt", "bonjour".getBytes(
        StandardCharsets.UTF_8))).hasMessage("AI_DOCUMENT_INVALID");
    Map<String, Object> s = assistant.extractInvoice(company, "facture.pdf", "%PDF-1.4 test".getBytes(
        StandardCharsets.US_ASCII));
    @SuppressWarnings("unchecked")
    Map<String, Object> fields = (Map<String, Object>) s.get("result");
    assertThat(fields).containsEntry("invoice_number", "FA-2026-118").containsEntry("confidence", 1.0);
    assertThat(assistant.reject((UUID) s.get("id"), "Facture déjà saisie").get("status")).isEqualTo("REJECTED");
    assertThat(assistant.list(company, "EXTRACTION", null, 0, 20).totalElements()).isEqualTo(1);
    // the service is down: the assistant says so, nothing is stored
    UP.set(false);
    assertThat(assistant.status()).containsEntry("available", false);
    assertThatThrownBy(() -> assistant.extractInvoice(company, "facture.pdf", "%PDF-1.4 x".getBytes(
        StandardCharsets.US_ASCII))).hasMessage("AI_UNAVAILABLE");
    assertThat(assistant.list(company, null, null, 0, 20).totalElements()).isEqualTo(1);
  }
}
