package dz.dnd.erp.platform.internal.views;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface FavoriteRepository extends JpaRepository<Favorite, UUID> {
  List<Favorite> findByOwnerOrderByLabel(String owner);
}
