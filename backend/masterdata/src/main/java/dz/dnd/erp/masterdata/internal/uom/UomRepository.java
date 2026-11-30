package dz.dnd.erp.masterdata.internal.uom;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface UomRepository extends JpaRepository<Uom, UUID> {
  Optional<Uom> findByCode(String code);

  List<Uom> findAllByOrderByCode();
}
