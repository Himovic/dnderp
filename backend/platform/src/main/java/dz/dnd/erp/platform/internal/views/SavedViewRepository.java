package dz.dnd.erp.platform.internal.views;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface SavedViewRepository extends JpaRepository<SavedView, UUID> {
  @Query("select v from SavedView v where v.listKey = :listKey and (v.owner = :owner or v.shared = true)"
      + " order by v.name")
  List<SavedView> visible(String listKey, String owner);
}
