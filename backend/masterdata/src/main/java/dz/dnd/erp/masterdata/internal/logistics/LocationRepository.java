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

  @org.springframework.data.jpa.repository.Query("SELECT l FROM Location l WHERE l.code = :code AND l.zoneId IN "
      + "(SELECT z.id FROM StorageZone z WHERE z.warehouseId IN (SELECT w.id FROM Warehouse w WHERE w.companyId = "
      + ":companyId))")
  java.util.List<Location> findByCompanyAndCode(@org.springframework.data.repository.query.Param("companyId")
      UUID companyId, @org.springframework.data.repository.query.Param("code") String code);

  java.util.List<Location> findByZoneIdIn(Collection<UUID> zoneIds);
}
