package dz.dnd.erp.masterdata.internal.uom;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface UomConversionRepository extends JpaRepository<UomConversion, UUID> {
  List<UomConversion> findByItemIdIsNull();

  List<UomConversion> findByItemId(UUID itemId);
}
