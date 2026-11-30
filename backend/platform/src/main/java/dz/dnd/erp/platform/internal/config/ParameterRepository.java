package dz.dnd.erp.platform.internal.config;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ParameterRepository extends JpaRepository<Parameter, UUID> {

  @Query("select p from Parameter p where p.key = :key and (p.companyId = :company or p.companyId is null)"
      + " and p.validFrom <= :date order by case when p.companyId is null then 1 else 0 end, p.validFrom desc")
  List<Parameter> candidates(String key, UUID company, LocalDate date);

  boolean existsByKey(String key);

  List<Parameter> findAllByOrderByKeyAscValidFromDesc();
}
