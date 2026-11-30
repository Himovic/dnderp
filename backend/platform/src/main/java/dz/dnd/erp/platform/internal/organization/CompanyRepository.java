package dz.dnd.erp.platform.internal.organization;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface CompanyRepository extends JpaRepository<Company, UUID> {
  Optional<Company> findByCode(String code);
}
