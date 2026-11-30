package dz.dnd.erp.masterdata.internal.item;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ItemRepository extends JpaRepository<Item, UUID> {
  Optional<Item> findByCompanyIdAndCode(UUID companyId, String code);

  @Query("select i from Item i where i.companyId = :company"
      + " and (:q = '' or lower(i.code) like lower(concat('%', :q, '%'))"
      + " or lower(i.nameFr) like lower(concat('%', :q, '%'))) and (:status is null or i.status = :status)")
  Page<Item> search(UUID company, String q, Item.Status status, Pageable pageable);

  @Query("select i from Item i where i.companyId = :company"
      + " and (:q = '' or lower(i.code) like lower(concat('%', :q, '%'))"
      + " or lower(i.nameFr) like lower(concat('%', :q, '%'))) and (:status is null or i.status = :status)"
      + " and i.familyId in :familyIds")
  Page<Item> searchInFamilies(UUID company, String q, Item.Status status, Collection<UUID> familyIds,
      Pageable pageable);

  @Query(value = "SELECT id FROM masterdata.item WHERE company_id = :company AND id <> :exclude"
      + " AND similarity(name_fr, :name) >= :threshold ORDER BY similarity(name_fr, :name) DESC LIMIT 10",
      nativeQuery = true)
  List<UUID> similarNames(UUID company, String name, double threshold, UUID exclude);
}
