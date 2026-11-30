package dz.dnd.erp.platform.internal.helpdesk.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.internal.common.Pages;
import dz.dnd.erp.platform.internal.helpdesk.HelpdeskService;
import dz.dnd.erp.platform.internal.helpdesk.Ticket;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
@RequestMapping("/api/v1/platform/helpdesk")
@Tag(name = "Platform - Helpdesk")
class HelpdeskController {

  record TicketCommand(String title, String description, String priority, String category) {
  }

  record TextCommand(String value) {
  }

  record TicketDto(UUID id, String number, String title, String description, String priority, String category,
      String status, String requester, String assignee, Instant createdAt, Instant slaDueAt, boolean escalated,
      Instant resolvedAt, String resolution) {
    static TicketDto of(Ticket t) {
      return new TicketDto(t.getId(), t.getNumber(), t.getTitle(), t.getDescription(), t.getPriority(),
          t.getCategory(), t.getStatus(), t.getRequester(), t.getAssignee(), t.getCreatedAt(), t.getSlaDueAt(),
          t.isEscalated(), t.getResolvedAt(), t.getResolution());
    }
  }

  private final HelpdeskService service;

  HelpdeskController(HelpdeskService service) {
    this.service = service;
  }

  @PostMapping("/tickets")
  @ResponseStatus(HttpStatus.CREATED)
  TicketDto open(@RequestBody TicketCommand cmd) {
    return TicketDto.of(service.open(cmd.title(), cmd.description(), cmd.priority(), cmd.category()));
  }

  @GetMapping("/tickets")
  PageResponse<TicketDto> list(@RequestParam(defaultValue = "false") boolean all,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    return PageResponse.of(service.list(all, Pages.of(page, size, Sort.unsorted())), TicketDto::of);
  }

  @PostMapping("/tickets/{id}/assign")
  TicketDto assign(@PathVariable UUID id, @RequestBody TextCommand cmd) {
    return TicketDto.of(service.assign(id, cmd.value()));
  }

  @PostMapping("/tickets/{id}/resolve")
  TicketDto resolve(@PathVariable UUID id, @RequestBody TextCommand cmd) {
    return TicketDto.of(service.resolve(id, cmd.value()));
  }

  @GetMapping("/statistics")
  Map<String, Object> statistics(@RequestParam(required = false) Instant from,
      @RequestParam(required = false) Instant to) {
    Instant end = to == null ? Instant.now() : to;
    return service.statistics(from == null ? end.minus(30, ChronoUnit.DAYS) : from, end);
  }
}
