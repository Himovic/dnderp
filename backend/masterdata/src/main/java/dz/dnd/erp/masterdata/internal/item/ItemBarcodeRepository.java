package dz.dnd.erp.masterdata.internal.item;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ItemBarcodeRepository extends JpaRepository<ItemBarcode, UUID> {
  List<ItemBarcode> findByItemId(UUID itemId);

  Optional<ItemBarcode> findByCode(String code);
}
