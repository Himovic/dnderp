package dz.dnd.erp.platform.internal.helpdesk;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface TicketRepository extends JpaRepository<Ticket, UUID> {
  Page<Ticket> findByRequesterOrderByCreatedAtDesc(String requester, Pageable pageable);

  Page<Ticket> findAllByOrderByCreatedAtDesc(Pageable pageable);

  List<Ticket> findByEscalatedFalseAndSlaDueAtBeforeAndStatusIn(Instant now, List<String> statuses);
}
