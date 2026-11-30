package dz.dnd.erp.platform.internal.notification;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.Errors;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

/** In-app notifications, optional SMTP e-mail and signed webhooks. */
@Service
@Transactional
public class NotificationService implements Notifications {

  private static final Logger LOG = LoggerFactory.getLogger(NotificationService.class);

  private final NotificationRepository notifications;
  private final WebhookSubscriptionRepository webhooks;
  private final AccessControl access;
  private final ObjectProvider<JavaMailSender> mail;
  private final JdbcTemplate jdbc;
  private final Actors actors;
  private final ObjectMapper json;
  private final boolean mailEnabled;
  private final String mailFrom;

  NotificationService(NotificationRepository notifications, WebhookSubscriptionRepository webhooks,
      AccessControl access, ObjectProvider<JavaMailSender> mail, JdbcTemplate jdbc, Actors actors, ObjectMapper json,
      @Value("${erp.mail.enabled:false}") boolean mailEnabled,
      @Value("${erp.mail.from:erp@dd-erp.local}") String mailFrom) {
    this.notifications = notifications;
    this.webhooks = webhooks;
    this.access = access;
    this.mail = mail;
    this.jdbc = jdbc;
    this.actors = actors;
    this.json = json;
    this.mailEnabled = mailEnabled;
    this.mailFrom = mailFrom;
  }

  @Override
  public void notifyUser(String username, String category, String title, String body, String link) {
    if (username == null) {
      return;
    }
    Notification n = notifications.save(new Notification(username, category, title, body, link));
    if (mailEnabled) {
      sendMail(n);
    }
  }

  @Override
  public void notifyRole(String roleCode, String category, String title, String body, String link) {
    for (String user : access.usersWithRole(roleCode)) {
      notifyUser(user, category, title, body, link);
    }
  }

  private void sendMail(Notification n) {
    JavaMailSender sender = mail.getIfAvailable();
    if (sender == null) {
      return;
    }
    String email = jdbc.query("SELECT email FROM platform.user_account WHERE username = ?",
        rs -> rs.next() ? rs.getString(1) : null, n.getRecipient());
    if (email == null) {
      return;
    }
    try {
      SimpleMailMessage msg = new SimpleMailMessage();
      msg.setFrom(mailFrom);
      msg.setTo(email);
      msg.setSubject("[D&D ERP] " + n.getTitle());
      msg.setText((n.getBody() == null ? "" : n.getBody()) + (n.getLink() == null ? "" : "\n\n" + n.getLink()));
      sender.send(msg);
      n.markEmailed();
    } catch (org.springframework.mail.MailException e) {
      LOG.warn("Mail to {} failed: {}", n.getRecipient(), e.getMessage());
    }
  }

  @Override
  @Async
  @Transactional(readOnly = true)
  public void publishWebhook(String eventType, Object payload) {
    String body;
    try {
      body = json.writeValueAsString(java.util.Map.of("type", eventType, "payload", payload));
    } catch (JsonProcessingException e) {
      LOG.warn("Webhook payload not serialisable: {}", e.getMessage());
      return;
    }
    for (WebhookSubscription s : webhooks.findByActiveTrue()) {
      if (!s.accepts(eventType)) {
        continue;
      }
      try {
        RestClient.create().post().uri(s.getUrl()).header("Content-Type", "application/json")
            .header("X-DDERP-Event", eventType).header("X-DDERP-Signature", "sha256=" + hmac(s.getSecret(), body))
            .body(body).retrieve().toBodilessEntity();
      } catch (org.springframework.web.client.RestClientException e) {
        LOG.warn("Webhook {} failed: {}", s.getName(), e.getMessage());
      }
    }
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

  // ---- user inbox ----

  @Transactional(readOnly = true)
  public Page<Notification> mine(Pageable pageable) {
    return notifications.findByRecipientOrderByCreatedAtDesc(actors.current(), pageable);
  }

  @Transactional(readOnly = true)
  public long unread() {
    return notifications.countByRecipientAndReadAtIsNull(actors.current());
  }

  public void markRead(UUID id) {
    Notification n = notifications.findById(id).orElseThrow(() -> Errors.notFound("Notification", id));
    if (!n.getRecipient().equals(actors.current())) {
      throw Errors.forbidden("ACCESS_DENIED", "notification");
    }
    n.markRead();
  }

  // ---- webhooks administration ----

  public WebhookSubscription subscribe(String name, String url, String eventTypes, String secret) {
    access.require("platform:notification:admin");
    return webhooks.save(new WebhookSubscription(name, url, eventTypes, secret));
  }

  @Transactional(readOnly = true)
  public java.util.List<WebhookSubscription> subscriptions() {
    access.require("platform:notification:read");
    return webhooks.findAll();
  }
}
