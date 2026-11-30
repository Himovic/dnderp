package dz.dnd.erp.finance.internal.ledger;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface PostingSchemeRepository extends JpaRepository<PostingScheme, UUID> {
  java.util.List<PostingScheme> findByEventType(String eventType);
  java.util.List<PostingScheme> findAllByOrderByEventType();
}
