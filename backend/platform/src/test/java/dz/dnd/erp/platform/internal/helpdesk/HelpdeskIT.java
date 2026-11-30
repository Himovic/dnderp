package dz.dnd.erp.platform.internal.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.testsupport.Requirement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class HelpdeskIT extends PlatformIntegrationTest {

  @Autowired
  HelpdeskService helpdesk;

  @Test
  @Requirement({"DSI-167", "EXT-0436", "EXT-0437", "EXT-0438"})
  void ticketsFollowSlaEscalationAndStatistics() {
    String requester = unique("user");
    users.as(requester, "STOREKEEPER");
    Ticket p1 = helpdesk.open("Scanner bloqué", "Impossible de valider les réceptions", "P1", "MOBILE");
    assertThat(p1.getNumber()).matches("TICKET-\\d{4}-\\d{6}");
    assertThat(p1.getSlaDueAt()).isBetween(Instant.now().plus(3, ChronoUnit.HOURS),
        Instant.now().plus(5, ChronoUnit.HOURS));
    assertThatThrownBy(() -> helpdesk.open("x", "y", "P9", null)).hasMessage("HELPDESK_PRIORITY_INVALID");

    assertThat(helpdesk.escalateOverdue(Instant.now().plus(5, ChronoUnit.HOURS))).isGreaterThanOrEqualTo(1);

    users.as(unique("admin"), "ERP_ADMIN");
    assertThatThrownBy(() -> helpdesk.resolve(p1.getId(), "")).hasMessage("HELPDESK_RESOLUTION_REQUIRED");
    Ticket resolved = helpdesk.resolve(p1.getId(), "Terminal redémarré, cache vidé");
    assertThat(resolved.getStatus()).isEqualTo("RESOLVED");
    Map<String, Object> stats = helpdesk.statistics(Instant.now().minus(1, ChronoUnit.DAYS),
        Instant.now().plus(1, ChronoUnit.DAYS));
    assertThat(stats).containsKeys("byPriority", "slaCompliancePct", "meanResolutionHours", "openP1P2");
  }
}
