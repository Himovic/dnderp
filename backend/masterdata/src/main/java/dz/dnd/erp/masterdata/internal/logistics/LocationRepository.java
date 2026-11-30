package dz.dnd.erp.masterdata.internal.logistics;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface LocationRepository extends JpaRepository<Location, UUID> {
  Page<Location> findByZoneIdInOrderByCode(Collection<UUID> zoneIds, Pageable pageable);

  Optional<Location> findByZoneIdAndCode(UUID zoneId, String code);

  java.util.List<Location> findByZoneIdIn(Collection<UUID> zoneIds);
}
