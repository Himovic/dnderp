package dz.dnd.erp.masterdata.internal.partner;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PartnerRepository extends JpaRepository<Partner, UUID> {
  Optional<Partner> findByCompanyIdAndCode(UUID companyId, String code);

  List<Partner> findByCompanyIdAndNif(UUID companyId, String nif);

  List<Partner> findByCompanyIdAndRc(UUID companyId, String rc);

  @Query("select p from Partner p where p.companyId = :company and (:q = '' or lower(p.code) like lower(concat('%', :q,"
      + " '%')) or lower(p.legalName) like lower(concat('%', :q, '%')) or p.nif = :q) and (:role = '' or p.roles like"
      + " concat('%', :role, '%'))")
  Page<Partner> search(UUID company, String q, String role, Pageable pageable);

  @Query(value = "SELECT id FROM masterdata.partner WHERE company_id = :company AND id <> :exclude"
      + " AND similarity(legal_name, :name) >= :threshold ORDER BY similarity(legal_name, :name) DESC LIMIT 10",
      nativeQuery = true)
  List<UUID> similarNames(UUID company, String name, double threshold, UUID exclude);
}
