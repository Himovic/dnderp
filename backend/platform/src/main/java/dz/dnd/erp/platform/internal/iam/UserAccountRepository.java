package dz.dnd.erp.platform.internal.iam;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {
  Optional<UserAccount> findByUsername(String username);

  @Query("select u from UserAccount u where lower(u.username) like lower(concat('%', :q, '%'))"
      + " or lower(u.displayName) like lower(concat('%', :q, '%'))")
  Page<UserAccount> search(String q, Pageable pageable);
}
