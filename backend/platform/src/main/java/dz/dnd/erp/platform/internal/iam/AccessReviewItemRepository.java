package dz.dnd.erp.platform.internal.iam;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AccessReviewItemRepository extends JpaRepository<AccessReviewItem, UUID> {
  List<AccessReviewItem> findByCampaignIdOrderByUsernameAscRoleCodeAsc(UUID campaignId);
}
