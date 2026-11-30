package dz.dnd.erp.masterdata.internal.item;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ItemFamilyRepository extends JpaRepository<ItemFamily, UUID> {
  Optional<ItemFamily> findByCompanyIdAndCode(UUID companyId, String code);

  List<ItemFamily> findByCompanyIdOrderByPath(UUID companyId);

  List<ItemFamily> findByCompanyIdAndPathStartingWith(UUID companyId, String path);
}
