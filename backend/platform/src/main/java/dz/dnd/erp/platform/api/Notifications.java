package dz.dnd.erp.platform.api;

/** In-app notifications, e-mail (when SMTP is configured) and webhooks. */
public interface Notifications {

  void notifyUser(String username, String category, String title, String body, String link);

  void notifyRole(String roleCode, String category, String title, String body, String link);

  /** Publishes a business event to the subscribed webhooks (signed with HMAC-SHA256). */
  void publishWebhook(String eventType, Object payload);
}
