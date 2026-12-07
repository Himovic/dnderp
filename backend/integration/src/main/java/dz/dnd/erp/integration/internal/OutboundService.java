package dz.dnd.erp.integration.internal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Outbound interfaces: every domain event of the ERP ({@code dz.dnd.erp..}) is journaled, in the transaction that
 * publishes it (outbox: no message for a rolled back document), for each ACTIVE outbound interface subscribed to its
 * type ({@code sales.InvoicePosted}, {@code sales.*}, {@code *}); a scheduled delivery posts it to the endpoint of the
 * interface, signed with HMAC-SHA256 when the interface references a secret of the environment, with retries at
 * increasing intervals until the maximum number of attempts (then DEAD, incident and notification).
 */
@Service
public class OutboundService {

  private static final Logger LOG = LoggerFactory.getLogger(OutboundService.class);
  private static final long MAX_BACKOFF_SECONDS = 86_400;

  private final JdbcTemplate jdbc;
  private final MessageService messages;
  private final ObjectMapper json;
  private final TransactionTemplate separate;
  private final HttpClient http;
  private final boolean enabled;
  private UnaryOperator<String> environment = System::getenv;

  OutboundService(JdbcTemplate jdbc, MessageService messages, ObjectMapper json, PlatformTransactionManager tm,
      @Value("${erp.integration.delivery-enabled:true}") boolean enabled) {
    this.jdbc = jdbc;
    this.messages = messages;
    this.json = json;
    this.separate = new TransactionTemplate(tm);
    this.separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    this.enabled = enabled;
  }

  /** Source of the secrets referenced by the interfaces (the process environment; replaced in tests). */
  void environment(UnaryOperator<String> source) {
    this.environment = source;
  }

  /** Type of a domain event: module and simple name ({@code sales.InvoicePosted}). */
  static String eventType(Object event) {
    String name = event.getClass().getName();
    String[] parts = name.substring("dz.dnd.erp.".length()).split("\\.");
    String simple = name.substring(name.lastIndexOf('$') + 1);
    simple = simple.substring(simple.lastIndexOf('.') + 1);
    return parts[0] + "." + simple;
  }

  static boolean subscribed(String eventTypes, String type) {
    String module = type.substring(0, type.indexOf('.'));
    return Arrays.stream(eventTypes.split("[,;\\s]+")).map(String::trim).anyMatch(t -> t.equals("*")
        || t.equals(type) || t.equals(module + ".*"));
  }

  /** Captures the domain events of the ERP for the subscribed outbound interfaces. */
  @EventListener
  public void capture(Object event) {
    if (!event.getClass().getName().startsWith("dz.dnd.erp.") || event.getClass().getName().startsWith(
        "dz.dnd.erp.integration.")) {
      return;
    }
    String type = eventType(event);
    List<Map<String, Object>> targets = jdbc.queryForList("SELECT * FROM integration.interface_def WHERE direction = "
        + "'OUT' AND status = 'ACTIVE'").stream().filter(i -> subscribed((String) i.get("event_types"), type)).toList();
    if (targets.isEmpty()) {
      return;
    }
    String payload;
    try {
      payload = json.writeValueAsString(Map.of("type", type, "occurredAt", Instant.now().toString(), "data", event));
    } catch (JsonProcessingException e) {
      LOG.warn("Event {} not serialisable for the outbound interfaces: {}", type, e.getMessage());
      return;
    }
    for (Map<String, Object> itf : targets) {
      messages.journal(itf, (UUID) itf.get("company_id"), null, type, payload);
    }
  }

  /** Delivery of the due outbound messages (also called by the supervision console). */
  @Scheduled(fixedDelayString = "${erp.integration.delivery-interval-ms:10000}",
      initialDelayString = "${erp.integration.delivery-initial-delay-ms:30000}")
  public void scheduledDelivery() {
    if (enabled) {
      deliverDue();
    }
  }

  public int deliverDue() {
    int delivered = 0;
    while (true) {
      List<UUID> batch = separate.execute(t -> jdbc.queryForList("SELECT id FROM integration.message WHERE direction = "
          + "'OUT' AND status IN ('RECEIVED', 'FAILED') AND next_attempt_at <= now() ORDER BY next_attempt_at LIMIT 50 "
          + "FOR UPDATE SKIP LOCKED", UUID.class));
      if (batch == null || batch.isEmpty()) {
        return delivered;
      }
      for (UUID id : batch) {
        deliver(id);
        delivered++;
      }
      if (batch.size() < 50) {
        return delivered;
      }
    }
  }

  /** One delivery attempt of an outbound message. */
  void deliver(UUID id) {
    Map<String, Object> m = separate.execute(t -> {
      List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM integration.message WHERE id = ? AND status "
          + "IN ('RECEIVED', 'FAILED') FOR UPDATE SKIP LOCKED", id);
      if (rows.isEmpty()) {
        return null;
      }
      jdbc.update("UPDATE integration.message SET status = 'PROCESSING', attempts = attempts + 1, updated_at = now() "
          + "WHERE id = ?", id);
      return rows.get(0);
    });
    if (m == null) {
      return;
    }
    Map<String, Object> itf = jdbc.queryForMap("SELECT * FROM integration.interface_def WHERE id = ?",
        m.get("interface_id"));
    int attempt = ((Number) m.get("attempts")).intValue() + 1;
    String error = null;
    int status = 0;
    try {
      String body = (String) m.get("payload");
      HttpRequest.Builder request = HttpRequest.newBuilder(URI.create((String) itf.get("endpoint_url")))
          .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
          .header("X-DDERP-Event", String.valueOf(m.get("event_type"))).header("X-DDERP-Message-Id", id.toString())
          .header("X-DDERP-Attempt", String.valueOf(attempt)).POST(HttpRequest.BodyPublishers.ofString(body));
      String secretName = (String) itf.get("secret_env");
      if (secretName != null && !secretName.isBlank()) {
        String secret = environment.apply(secretName);
        if (secret == null || secret.isBlank()) {
          throw new IllegalStateException("secret " + secretName + " absent de l'environnement");
        }
        request.header("X-DDERP-Signature", "sha256=" + hmac(secret, body));
      }
      HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
      status = response.statusCode();
      if (status < 200 || status >= 300) {
        String text = response.body() == null ? "" : response.body();
        error = "HTTP " + status + " " + (text.length() > 500 ? text.substring(0, 500) : text);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      error = "interrompu";
    } catch (java.io.IOException | RuntimeException e) {
      error = e.getClass().getSimpleName() + ": " + e.getMessage();
    }
    String failure = error;
    int code = status;
    separate.executeWithoutResult(t -> {
      if (failure == null) {
        jdbc.update("UPDATE integration.message SET status = 'PROCESSED', reference = ?, last_error = NULL, "
            + "processed_at = now(), next_attempt_at = NULL, updated_at = now() WHERE id = ?", "HTTP " + code, id);
        messages.event(id, "DELIVERED", "PROCESSED", "HTTP " + code);
        messages.resolveIncidents(id);
        return;
      }
      int max = ((Number) itf.get("max_attempts")).intValue();
      if (attempt >= max) {
        jdbc.update("UPDATE integration.message SET status = 'DEAD', last_error = ?, next_attempt_at = NULL, "
            + "updated_at = now() WHERE id = ?", failure, id);
        messages.event(id, "DEAD", "DEAD", failure);
        messages.raise((String) itf.get("code"), id, "MESSAGE_DEAD", "Échec définitif après " + attempt
            + " tentative(s) : " + failure);
      } else {
        long delay = Math.min(MAX_BACKOFF_SECONDS, ((Number) itf.get("retry_delay_seconds")).longValue()
            * (1L << Math.min(attempt - 1, 20)));
        jdbc.update("UPDATE integration.message SET status = 'FAILED', last_error = ?, next_attempt_at = ?, "
            + "updated_at = now() WHERE id = ?", failure, Timestamp.from(Instant.now().plusSeconds(delay)), id);
        messages.event(id, "ATTEMPT_FAILED", "FAILED", "Tentative " + attempt + "/" + max + " : " + failure);
        if (attempt == 1) {
          messages.raise((String) itf.get("code"), id, "MESSAGE_FAILED", failure);
        }
      }
    });
  }

  static String hmac(String secret, String body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException | InvalidKeyException e) {
      throw new IllegalStateException(e);
    }
  }
}
