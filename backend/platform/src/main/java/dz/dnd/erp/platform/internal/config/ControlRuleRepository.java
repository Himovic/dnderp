package dz.dnd.erp.platform.internal.config;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ControlRuleRepository extends JpaRepository<ControlRule, UUID> {

  @Query("select r from ControlRule r where r.code = :code and (r.companyId = :company or r.companyId is null)"
      + " order by case when r.companyId is null then 1 else 0 end")
  List<ControlRule> candidates(String code, UUID company);

  boolean existsByCodeAndCompanyIdIsNull(String code);

  List<ControlRule> findAllByOrderByCode();
}
