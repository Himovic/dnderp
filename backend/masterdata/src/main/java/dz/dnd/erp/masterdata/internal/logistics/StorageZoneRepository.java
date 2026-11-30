package dz.dnd.erp.masterdata.internal.logistics;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface StorageZoneRepository extends JpaRepository<StorageZone, UUID> {
  List<StorageZone> findByWarehouseIdOrderByCode(UUID warehouseId);

  Optional<StorageZone> findByWarehouseIdAndCode(UUID warehouseId, String code);
}
