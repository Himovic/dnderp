package dz.dnd.erp.masterdata.internal.logistics;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface WarehouseRepository extends JpaRepository<Warehouse, UUID> {
  Optional<Warehouse> findByCompanyIdAndCode(UUID companyId, String code);

  List<Warehouse> findByCompanyIdOrderByCode(UUID companyId);
}
