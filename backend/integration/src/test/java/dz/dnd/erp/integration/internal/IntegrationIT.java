package dz.dnd.erp.integration.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sun.net.httpserver.HttpServer;
import dz.dnd.erp.demo.DemoEvents;
import dz.dnd.erp.demo.DemoRowImportHandler;
import dz.dnd.erp.integration.IntegrationTestApplication;
import dz.dnd.erp.platform.api.ApiKeyResolver;
import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import dz.dnd.erp.testsupport.TestUsers;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(classes = IntegrationTestApplication.class)
@AutoConfigureMockMvc
@Import({PostgresTestConfiguration.class, TestUsers.class})
class IntegrationIT {

  @Autowired
  TestUsers users;
  @Autowired
  InterfaceService interfaces;
  @Autowired
  MessageService messages;
  @Autowired
  OutboundService outbound;
  @Autowired
  IntegrationMonitor monitor;
  @Autowired
  ApiClientService clients;
  @Autowired
  IntegrationKpis kpis;
  @Autowired
  JdbcTemplate jdbc;
  @Autowired
  ApplicationEventPublisher events;
  @Autowired
  PlatformTransactionManager tm;
  @Autowired
  MockMvc mvc;

  @AfterEach
  void logout() {
    users.clear();
  }

  static String unique(String prefix) {
    return prefix + "_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
  }

  static InterfaceService.Sheet inbound(String code) {
    return new InterfaceService.Sheet(code, "Import articles depuis le PIM", "PIM", "ERP", "Lignes article", "API",
        "IN",
        "import:demo.row", null, null, null, null, null, 500, "Clé API", "Rejet signalé, rejeu après correction", 3, 60,
        "KEY_USER_FINANCE");
  }

  static InterfaceService.Sheet outboundSheet(String code, String url, int maxAttempts) {
    return new InterfaceService.Sheet(code, "Expéditions vers le WMS", "ERP", "WMS", "Expéditions", "EVENT", "OUT",
        null, "demo.*", url, "DEMO_HOOK_SECRET", null, null, 100, "HMAC-SHA256", "Rejeu automatique puis manuel",
        maxAttempts, 1, "ERP_ADMIN");
  }

  /** Interface created by an administrator and validated by the security administrator. */
  Map<String, Object> active(InterfaceService.Sheet sheet) {
    users.as("int-admin", "ERP_ADMIN");
    UUID id = (UUID) interfaces.create(sheet).get("id");
    users.as("int-secadmin", "SECURITY_ADMIN");
    return interfaces.validate(id);
  }

  static String rows(String... codes) {
    StringBuilder b = new StringBuilder("{\"rows\":[");
    for (int i = 0; i < codes.length; i++) {
      b.append(i == 0 ? "" : ",").append("{\"code\":\"").append(codes[i]).append("\",\"label\":\"x\"}");
    }
    return b.append("]}").toString();
  }

  @Test
  @Requirement({"DSI-164"})
  @Requirement(value = "EXT-0416", partial = true)
  void interfaceSheetIsActiveOnlyOnceValidatedByAnotherUser() {
    String code = unique("PIM");
    users.as("int-admin", "ERP_ADMIN");
    assertThat(interfaces.handlerKeys()).contains("import:demo.row");
    assertThatThrownBy(() -> interfaces.create(new InterfaceService.Sheet(unique("WMS"), "x", "ERP", "WMS", null, "API",
        "OUT", null, null, "https://wms.example/hook", null, null, null, null, null, null, null, null, null)))
        .hasMessage("INT_EVENT_TYPES_REQUIRED");
    assertThatThrownBy(() -> interfaces.create(outboundSheet(unique("WMS"), "ftp://wms.example", 3)))
        .hasMessage("INT_ENDPOINT_INVALID");
    assertThatThrownBy(() -> interfaces.create(new InterfaceService.Sheet(unique("WMS"), "x", "ERP", "WMS", null,
        "API", "OUT", null, "demo.*", "https://wms.example/hook", "s3cr3t-value!", null, null, null, null, null, null,
        null, null))).as("a secret is referenced, never stored").hasMessage("INT_SECRET_REFERENCE_INVALID");
    Map<String, Object> created = interfaces.create(inbound(code));
    UUID id = (UUID) created.get("id");
    assertThat(created.get("status")).isEqualTo("PENDING");
    // traffic refused until validated
    assertThatThrownBy(() -> messages.receive(code, null, null, rows("A1"))).hasMessage("INT_INTERFACE_INACTIVE");
    // violation: the author cannot validate their own sheet
    assertThatThrownBy(() -> interfaces.validate(id)).hasMessage("SOD_INT_INTERFACE_CHANGE");
    users.as("int-secadmin", "SECURITY_ADMIN");
    assertThat(interfaces.validate(id).get("status")).isEqualTo("ACTIVE");
    // a change puts the interface back to validation
    users.as("int-admin", "ERP_ADMIN");
    assertThat(interfaces.update(id, inbound(code)).get("status")).isEqualTo("PENDING");
    assertThat(jdbc.queryForList("SELECT action FROM platform.audit_log WHERE module = 'integration' AND entity_id = ? "
        + "ORDER BY seq", String.class, id.toString())).containsSubsequence("CREATE", "VALIDATE", "UPDATE");
  }

  @Test
  @Requirement({"SCE-042"})
  @Requirement(value = {"DSI-164", "EXT-0420"}, partial = true)
  void failedInboundMessageIsJournaledAlertedCorrectedAndReplayedByAnotherUser() {
    String code = unique("PIM");
    users.ensure("int-ku-fin", "KEY_USER_FINANCE");
    active(inbound(code));
    users.as("int-admin", "ERP_ADMIN");
    String ok = unique("OK");
    Map<String, Object> first = messages.receive(code, null, "K-" + ok, rows(ok));
    assertThat(first.get("status")).isEqualTo("PROCESSED");
    assertThat((String) first.get("reference")).contains("CREATED");
    // idempotency: the same key is not processed twice
    Map<String, Object> again = messages.receive(code, null, "K-" + ok, rows(ok));
    assertThat(again.get("duplicate")).isEqualTo(true);
    assertThat(again.get("id")).isEqualTo(first.get("id"));
    assertThat(DemoRowImportHandler.CALLS.get(ok)).isEqualTo(1);
    // a processed message cannot be replayed
    assertThatThrownBy(() -> messages.replay((UUID) first.get("id"))).hasMessage("INT_REPLAY_NOT_ALLOWED");

    // detection: the business rejection is journaled, an incident is raised and the owner role is notified
    String bad = "BAD" + ok;
    Map<String, Object> failed = messages.receive(code, null, "K-" + bad, rows(bad));
    UUID id = (UUID) failed.get("id");
    assertThat(failed.get("status")).isEqualTo("FAILED");
    assertThat((String) failed.get("last_error")).contains("INT_ROW_REJECTED");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM integration.incident WHERE message_id = ? AND kind = "
        + "'MESSAGE_FAILED' AND status = 'OPEN'", Long.class, id)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM platform.notification WHERE link = ?", Long.class,
        "/integration/messages/" + id)).isPositive();

    // correction: motivated, fingerprints kept
    assertThatThrownBy(() -> messages.fix(id, rows(ok + "B"), "court")).hasMessage("INT_FIX_REASON_REQUIRED");
    String fixed = ok + "B";
    Map<String, Object> corrected = messages.fix(id, rows(fixed), "Code article corrigé selon le PIM");
    assertThat(corrected.get("fixed_by")).isEqualTo("int-admin");
    // violation: the corrector cannot replay their own correction
    assertThatThrownBy(() -> messages.replay(id)).hasMessage("SOD_INT_PAYLOAD_FIX");
    users.as("int-ku-fin", "KEY_USER_FINANCE");
    assertThat(messages.replay(id).get("status")).isEqualTo("PROCESSED");
    assertThat(DemoRowImportHandler.PROCESSED).contains(fixed);
    Map<String, Object> detail = messages.detail(id);
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> history = (List<Map<String, Object>>) detail.get("events");
    assertThat(history).extracting(e -> e.get("action")).containsSubsequence("RECEIVED", "FAILED", "FIX", "REPLAY",
        "PROCESSED");
    assertThat(history.stream().filter(e -> "FIX".equals(e.get("action"))).findFirst().orElseThrow().get("detail"))
        .asString().contains("sha256").contains(bad);
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> incidents = (List<Map<String, Object>>) detail.get("incidents");
    assertThat(incidents).singleElement().satisfies(i -> assertThat(i.get("status")).isEqualTo("RESOLVED"));

    // discard: motivated, closes the incident
    users.as("int-admin", "ERP_ADMIN");
    UUID other = (UUID) messages.receive(code, null, null, rows("BAD2" + ok)).get("id");
    users.as("int-ku-fin", "KEY_USER_FINANCE");
    assertThatThrownBy(() -> messages.discard(other, "")).hasMessage("INT_DISCARD_REASON_REQUIRED");
    assertThat(messages.discard(other, "Article supprimé du PIM, sans objet").get("status")).isEqualTo("DISCARDED");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM integration.incident WHERE message_id = ? AND status = 'OPEN'",
        Long.class, other)).isZero();
    // group replay reports each message
    assertThat(messages.replayAll(List.of(id, other))).extracting(r -> r.get("status")).containsOnly("REFUSED");
    PageResponse<Map<String, Object>> journal = messages.list(code, null, null, 0, 50);
    assertThat(journal.totalElements()).isEqualTo(3);
  }

  /** Local HTTP endpoint answering with the scripted statuses (last one repeated). */
  record Endpoint(HttpServer server, List<Map<String, String>> calls) {
    String url() {
      return "http://localhost:" + server.getAddress().getPort() + "/hook";
    }
  }

  static Endpoint endpoint(int... statuses) throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    List<Map<String, String>> calls = new CopyOnWriteArrayList<>();
    AtomicInteger n = new AtomicInteger();
    server.createContext("/hook", ex -> {
      String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      calls.add(Map.of("body", body, "event", String.valueOf(ex.getRequestHeaders().getFirst("X-DDERP-Event")),
          "signature", String.valueOf(ex.getRequestHeaders().getFirst("X-DDERP-Signature"))));
      int status = statuses[Math.min(n.getAndIncrement(), statuses.length - 1)];
      byte[] answer = (status < 300 ? "ok" : "indisponible").getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(status, answer.length);
      ex.getResponseBody().write(answer);
      ex.close();
    });
    server.start();
    return new Endpoint(server, calls);
  }

  void publish(Object event, boolean commit) {
    TransactionTemplate tx = new TransactionTemplate(tm);
    tx.executeWithoutResult(s -> {
      events.publishEvent(event);
      if (!commit) {
        s.setRollbackOnly();
      }
    });
  }

  List<Map<String, Object>> outboundOf(String code) {
    return jdbc.queryForList("SELECT * FROM integration.message WHERE interface_code = ? ORDER BY created_at", code);
  }

  @Test
  @Requirement(value = {"DSI-164", "SCE-042", "EXT-0420"}, partial = true)
  void domainEventsAreDeliveredSignedWithRetriesThenDeadAndReplayed() throws Exception {
    Endpoint wms = endpoint(500, 200);
    outbound.environment(name -> "DEMO_HOOK_SECRET".equals(name) ? "demo-secret" : null);
    try {
      String code = unique("WMS");
      active(outboundSheet(code, wms.url(), 3));
      users.clear();
      // outbox: a rolled back document produces no message
      publish(new DemoEvents.Shipped("BL-ROLLBACK", "C1"), false);
      assertThat(outboundOf(code)).isEmpty();
      publish(new DemoEvents.Shipped("BL-001", "C1"), true);
      List<Map<String, Object>> journal = outboundOf(code);
      assertThat(journal).singleElement().satisfies(m -> {
        assertThat(m.get("event_type")).isEqualTo("demo.Shipped");
        assertThat((String) m.get("payload")).contains("BL-001");
      });
      UUID id = (UUID) journal.get(0).get("id");
      // first attempt fails (HTTP 500): retry planned, incident raised
      outbound.deliverDue();
      Map<String, Object> m = outboundOf(code).get(0);
      assertThat(m.get("status")).isEqualTo("FAILED");
      assertThat(m.get("attempts")).isEqualTo(1);
      assertThat((String) m.get("last_error")).contains("HTTP 500");
      assertThat(m.get("next_attempt_at")).isNotNull();
      assertThat(jdbc.queryForObject("SELECT count(*) FROM integration.incident WHERE message_id = ? AND status = "
          + "'OPEN'", Long.class, id)).isEqualTo(1);
      // not due yet: nothing sent
      jdbc.update("UPDATE integration.message SET next_attempt_at = now() + interval '1 hour' WHERE id = ?", id);
      outbound.deliverDue();
      assertThat(wms.calls()).hasSize(1);
      // second attempt succeeds: signed, delivered, incident closed
      jdbc.update("UPDATE integration.message SET next_attempt_at = now() WHERE id = ?", id);
      outbound.deliverDue();
      assertThat(outboundOf(code).get(0).get("status")).isEqualTo("PROCESSED");
      Map<String, String> call = wms.calls().get(1);
      assertThat(call.get("event")).isEqualTo("demo.Shipped");
      assertThat(call.get("signature")).isEqualTo("sha256=" + OutboundService.hmac("demo-secret", call.get("body")));
      assertThat(jdbc.queryForObject("SELECT count(*) FROM integration.incident WHERE message_id = ? AND status = "
          + "'OPEN'", Long.class, id)).isZero();
    } finally {
      wms.server().stop(0);
    }

    Endpoint down = endpoint(503, 503, 200);
    try {
      String code = unique("WMS");
      active(outboundSheet(code, down.url(), 2));
      users.clear();
      publish(new DemoEvents.Shipped("BL-002", "C2"), true);
      UUID id = (UUID) outboundOf(code).get(0).get("id");
      outbound.deliverDue();
      jdbc.update("UPDATE integration.message SET next_attempt_at = now() WHERE id = ?", id);
      outbound.deliverDue();
      Map<String, Object> dead = outboundOf(code).get(0);
      assertThat(dead.get("status")).isEqualTo("DEAD");
      assertThat(jdbc.queryForObject("SELECT count(*) FROM integration.incident WHERE message_id = ? AND kind = "
          + "'MESSAGE_DEAD' AND status = 'OPEN'", Long.class, id)).isEqualTo(1);
      // manual replay once the target is back
      users.as("int-ku-sales", "KEY_USER_SALES");
      assertThat(messages.replay(id).get("status")).isEqualTo("RECEIVED");
      outbound.deliverDue();
      assertThat(outboundOf(code).get(0).get("status")).isEqualTo("PROCESSED");
      assertThat(down.calls()).hasSize(3);
    } finally {
      down.server().stop(0);
      outbound.environment(System::getenv);
    }
  }

  @Test
  @Requirement({"DSI-165", "EXT-0418", "EXT-0419"})
  @Requirement(value = "EXT-0420", partial = true)
  void supervisionDetectsBlockedMessagesAndSilentInterfacesAndClosesThemWhenTrafficResumes() {
    String code = unique("PIM");
    InterfaceService.Sheet s = inbound(code);
    Map<String, Object> itf = active(new InterfaceService.Sheet(s.code(), s.name(), s.sourceSystem(), s.targetSystem(),
        s.dataDescription(), s.mode(), s.direction(), s.handlerKey(), s.eventTypes(), s.endpointUrl(), s.secretEnv(),
        s.companyId(), 5, s.volumePerDay(), s.securityNotes(), s.errorHandling(), s.maxAttempts(),
        s.retryDelaySeconds(), s.ownerRole()));
    users.as("int-admin", "ERP_ADMIN");
    UUID stuck = (UUID) messages.receive(code, null, null, rows(unique("S"))).get("id");
    jdbc.update("UPDATE integration.message SET status = 'PROCESSING', updated_at = now() - interval '1 hour' WHERE "
        + "id = ?", stuck);
    jdbc.update("UPDATE integration.message SET created_at = now() - interval '1 hour' WHERE interface_id = ?",
        itf.get("id"));
    jdbc.update("UPDATE integration.interface_def SET validated_at = now() - interval '1 hour' WHERE id = ?",
        itf.get("id"));
    monitor.check();
    assertThat(messages.message(stuck).get("status")).isEqualTo("FAILED");
    assertThat(jdbc.queryForList("SELECT kind FROM integration.incident WHERE interface_code = ? AND status = 'OPEN'",
        String.class, code)).containsExactlyInAnyOrder("MESSAGE_STUCK", "INTERFACE_SILENT");
    // detection is idempotent: no duplicate incident
    monitor.check();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM integration.incident WHERE interface_code = ? AND status = "
        + "'OPEN'", Long.class, code)).isEqualTo(2);
    users.as("int-secadmin", "SECURITY_ADMIN");
    Map<String, Object> board = monitor.board();
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> rows = (List<Map<String, Object>>) board.get("interfaces");
    assertThat(rows).filteredOn(r -> code.equals(r.get("code"))).singleElement().satisfies(r -> {
      assertThat(r.get("health")).isEqualTo("ALERT");
      assertThat(((Number) r.get("open_incidents")).longValue()).isEqualTo(2);
      assertThat(((Number) r.get("backlog")).longValue()).isEqualTo(1);
    });
    // traffic resumes: the silent interface incident is closed
    users.as("int-admin", "ERP_ADMIN");
    messages.receive(code, null, null, rows(unique("R")));
    monitor.check();
    assertThat(jdbc.queryForList("SELECT kind FROM integration.incident WHERE interface_code = ? AND status = 'OPEN'",
        String.class, code)).containsExactly("MESSAGE_STUCK");
    // KPI of the DSI dashboard
    UUID company = UUID.randomUUID();
    KpiProvider.Query q = new KpiProvider.Query(company, LocalDate.now().minusDays(1), LocalDate.now(), null, null);
    assertThat(kpis.value("INT_MESSAGES", q)).isGreaterThanOrEqualTo(BigDecimal.ONE);
    assertThat(kpis.value("INT_ERROR_RATE", q)).isNotNull();
    assertThat(kpis.breakdown("INT_MESSAGES", "INTERFACE", q)).extracting(KpiProvider.Point::key).contains(code);
    KpiProvider.Query filtered = new KpiProvider.Query(company, q.from(), q.to(), "INTERFACE", code);
    assertThat(kpis.details("INT_ERROR_RATE", filtered, 0, 20).content()).isNotEmpty()
        .allSatisfy(r -> assertThat((String) r.get("link")).startsWith("/integration/messages/"));
  }

  @Test
  @Requirement("EXT-0420")
  void monitoringKeepsThePassesTheIncidentHistoryAndTheHourlyHealthOfEveryInterface() {
    String code = unique("MON");
    InterfaceService.Sheet s = inbound(code);
    Map<String, Object> itf = active(new InterfaceService.Sheet(s.code(), s.name(), s.sourceSystem(), s.targetSystem(),
        s.dataDescription(), s.mode(), s.direction(), s.handlerKey(), s.eventTypes(), s.endpointUrl(), s.secretEnv(),
        s.companyId(), 5, s.volumePerDay(), s.securityNotes(), s.errorHandling(), s.maxAttempts(),
        s.retryDelaySeconds(), s.ownerRole()));
    jdbc.update("UPDATE integration.interface_def SET validated_at = now() - interval '1 hour' WHERE id = ?",
        itf.get("id"));
    users.as("int-admin", "ERP_ADMIN");
    long runsBefore = jdbc.queryForObject("SELECT count(*) FROM integration.monitor_run", Long.class);
    monitor.check();
    // the interface is silent: incident open, hourly health in alert
    users.as("int-secadmin", "SECURITY_ADMIN");
    assertThat(monitor.health(code, 0, 10).content()).singleElement()
        .satisfies(h -> assertThat(h.get("health")).isEqualTo("ALERT"));
    // traffic resumes: the incident is resolved, the health of the hour is updated, both passes are logged
    users.as("int-admin", "ERP_ADMIN");
    messages.receive(code, null, null, rows(unique("R")));
    monitor.check();
    users.as("int-secadmin", "SECURITY_ADMIN");
    PageResponse<Map<String, Object>> incidents = monitor.incidents(code, null, null, LocalDate.now(),
        LocalDate.now(), 0, 10);
    assertThat(incidents.content()).singleElement().satisfies(i -> {
      assertThat(i.get("kind")).isEqualTo("INTERFACE_SILENT");
      assertThat(i.get("status")).isEqualTo("RESOLVED");
      assertThat(i.get("resolved_by")).isEqualTo("system");
      assertThat(i.get("resolved_at")).isNotNull();
      assertThat(((Number) i.get("duration_minutes")).longValue()).isGreaterThanOrEqualTo(0);
    });
    assertThat(monitor.incidents(code, null, "OPEN", null, null, 0, 10).totalElements()).isZero();
    assertThat(monitor.health(code, 0, 10).content()).singleElement().satisfies(h -> {
      assertThat(h.get("health")).isEqualTo("OK");
      assertThat(((Number) h.get("messages")).longValue()).isGreaterThanOrEqualTo(1);
    });
    PageResponse<Map<String, Object>> runs = monitor.runs(0, 2);
    assertThat(runs.totalElements()).isGreaterThanOrEqualTo(runsBefore + 2);
    assertThat(runs.content().get(0).get("triggered_by")).isEqualTo("int-admin");
    assertThat(((Number) runs.content().get(0).get("resolved")).intValue()).isGreaterThanOrEqualTo(1);
    // the history is reserved to the supervision right
    users.as("int-mag", "STOREKEEPER");
    assertThatThrownBy(() -> monitor.incidents(null, null, null, null, null, 0, 10)).hasMessage("ACCESS_DENIED");
    assertThatThrownBy(() -> monitor.runs(0, 10)).hasMessage("ACCESS_DENIED");
  }

  @Test
  @Requirement({"EXT-0415", "EXT-0416", "EXT-0417"})
  void apiClientKeyIsBoundedApprovedByAnotherUserRotatedRevokedAndEveryCallLogged() throws Exception {
    String clientId = "pim-" + UUID.randomUUID().toString().substring(0, 6);
    users.as("int-admin", "ERP_ADMIN");
    assertThatThrownBy(() -> clients.create(new ApiClientService.ClientCommand(clientId, "PIM", null, "AUDITOR", null,
        null))).hasMessage("INT_API_CLIENT_EXPIRY");
    assertThatThrownBy(() -> clients.create(new ApiClientService.ClientCommand(clientId, "PIM", null, "AUDITOR", 5000,
        null))).hasMessage("INT_API_CLIENT_EXPIRY");
    assertThatThrownBy(() -> clients.create(new ApiClientService.ClientCommand(clientId, "PIM", null, "ERP_ADMIN", 30,
        null))).hasMessage("INT_API_CLIENT_ROLE_FORBIDDEN");
    Map<String, Object> created = clients.create(new ApiClientService.ClientCommand(clientId, "PIM", null, "AUDITOR",
        90, 3));
    UUID id = (UUID) created.get("id");
    String key = (String) created.get("apiKey");
    assertThat(key).startsWith("dderp_");
    assertThat(jdbc.queryForObject("SELECT key_hash FROM integration.api_client WHERE id = ?", String.class, id))
        .as("only the fingerprint is stored").isEqualTo(MessageService.sha256(key)).isNotEqualTo(key);
    assertThat(clients.resolve(key)).as("pending key refused").isEmpty();
    assertThatThrownBy(() -> clients.approve(id)).hasMessage("SOD_INT_API_CLIENT");
    users.as("int-secadmin", "SECURITY_ADMIN");
    clients.approve(id);
    Optional<ApiKeyResolver.ApiPrincipal> principal = clients.resolve(key);
    assertThat(principal).hasValueSatisfying(p -> {
      assertThat(p.username()).isEqualTo("api-" + clientId);
      assertThat(p.roles()).containsExactly("AUDITOR");
    });
    users.clear();

    // HTTP: the key authenticates as the technical account (its role's permissions), every call is logged
    mvc.perform(get("/api/v1/integration/monitoring").header("X-Api-Key", key)).andExpect(status().isOk());
    mvc.perform(get("/api/v1/platform/me").header("X-Api-Key", key)).andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("api-" + clientId));
    mvc.perform(get("/api/v1/integration/monitoring").header("X-Api-Key", key))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/integration/monitoring").header("X-Api-Key", key))
        .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("API_RATE_LIMITED"));
    mvc.perform(get("/api/v1/integration/monitoring").header("X-Api-Key", "dderp_unknown"))
        .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("API_KEY_INVALID"));
    users.as("int-secadmin", "SECURITY_ADMIN");
    assertThat(clients.calls(id, 0, 50).content()).extracting(c -> c.get("status")).contains(200, 429);

    // rotation: the old key stops at once
    users.as("int-admin", "ERP_ADMIN");
    String rotated = (String) clients.rotate(id).get("apiKey");
    assertThat(clients.resolve(key)).isEmpty();
    assertThat(clients.resolve(rotated)).isPresent();
    // expiry and revocation
    jdbc.update("UPDATE integration.api_client SET expires_at = now() - interval '1 minute' WHERE id = ?", id);
    assertThat(clients.resolve(rotated)).isEmpty();
    jdbc.update("UPDATE integration.api_client SET expires_at = now() + interval '1 day' WHERE id = ?", id);
    users.as("int-secadmin", "SECURITY_ADMIN");
    assertThatThrownBy(() -> clients.revoke(id, "")).hasMessage("INT_REASON_REQUIRED");
    assertThat(clients.revoke(id, "Fin du contrat PIM").get("status")).isEqualTo("REVOKED");
    assertThat(clients.resolve(rotated)).isEmpty();
    assertThat(jdbc.queryForList("SELECT action FROM platform.audit_log WHERE module = 'integration' AND entity_id = ? "
        + "ORDER BY seq", String.class, clientId)).containsSubsequence("CREATE", "APPROVE", "ROTATE", "REVOKE");
  }
}
