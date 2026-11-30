package dz.dnd.erp.platform.internal.iam;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SodRuleRepository extends JpaRepository<SodRule, UUID> {
  List<SodRule> findByActiveTrue();

  List<SodRule> findAllByOrderByCode();

  Optional<SodRule> findByCode(String code);
}
