package dz.dnd.erp.platform.internal.notification;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface NotificationRepository extends JpaRepository<Notification, UUID> {
  Page<Notification> findByRecipientOrderByCreatedAtDesc(String recipient, Pageable pageable);

  long countByRecipientAndReadAtIsNull(String recipient);
}
