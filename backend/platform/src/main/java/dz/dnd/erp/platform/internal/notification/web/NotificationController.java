package dz.dnd.erp.platform.internal.notification.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.internal.common.Pages;
import dz.dnd.erp.platform.internal.notification.Notification;
import dz.dnd.erp.platform.internal.notification.NotificationService;
import dz.dnd.erp.platform.internal.notification.WebhookSubscription;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "Platform - Notifications")
class NotificationController {

  record NotificationDto(UUID id, String category, String title, String body, String link, Instant createdAt,
      Instant readAt) {
    static NotificationDto of(Notification n) {
      return new NotificationDto(n.getId(), n.getCategory(), n.getTitle(), n.getBody(), n.getLink(),
          n.getCreatedAt(), n.getReadAt());
    }
  }

  record WebhookCommand(String name, String url, String eventTypes, String secret) {
  }

  record WebhookDto(UUID id, String name, String url, String eventTypes, boolean active) {
    static WebhookDto of(WebhookSubscription w) {
      return new WebhookDto(w.getId(), w.getName(), w.getUrl(), w.getEventTypes(), w.isActive());
    }
  }

  private final NotificationService service;

  NotificationController(NotificationService service) {
    this.service = service;
  }

  @GetMapping("/notifications")
  PageResponse<NotificationDto> mine(@RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return PageResponse.of(service.mine(Pages.of(page, size, Sort.unsorted())), NotificationDto::of);
  }

  @GetMapping("/notifications/unread-count")
  Map<String, Long> unread() {
    return Map.of("unread", service.unread());
  }

  @PostMapping("/notifications/{id}/read")
  void read(@PathVariable UUID id) {
    service.markRead(id);
  }

  @GetMapping("/webhooks")
  List<WebhookDto> webhooks() {
    return service.subscriptions().stream().map(WebhookDto::of).toList();
  }

  @PostMapping("/webhooks")
  @ResponseStatus(HttpStatus.CREATED)
  WebhookDto subscribe(@RequestBody WebhookCommand cmd) {
    return WebhookDto.of(service.subscribe(cmd.name(), cmd.url(), cmd.eventTypes(), cmd.secret()));
  }
}
