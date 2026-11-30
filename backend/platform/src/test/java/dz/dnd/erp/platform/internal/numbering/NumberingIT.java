package dz.dnd.erp.platform.internal.numbering;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.platform.api.NumberingService;
import dz.dnd.erp.platform.internal.organization.Company;
import dz.dnd.erp.platform.internal.organization.OrganizationService;
import dz.dnd.erp.testsupport.Requirement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class NumberingIT extends PlatformIntegrationTest {

  @Autowired
  NumberingService numbering;
  @Autowired
  NumberingServiceImpl admin;
  @Autowired
  OrganizationService organization;
  @Autowired
  PlatformTransactionManager tx;

  private UUID company() {
    users.as(unique("admin"), "ERP_ADMIN");
    Company c = organization.createCompany(new OrganizationService.CompanyCommand(unique("CO"), "Société test",
        null, null, null, null, true));
    return c.getId();
  }

  @Test
  @Requirement(value = {"EXT-0007", "EXT-0008"}, partial = true)
  void formatIsParameterisable() {
    UUID company = company();
    admin.save(company, "INVOICE", "FA-{YYYY}-{SEQ:6}", "YEARLY", false, true);
    TransactionTemplate t = new TransactionTemplate(tx);
    assertThat((String) t.execute(s -> numbering.next(company, "INVOICE", LocalDate.of(2026, 3, 1))))
        .isEqualTo("FA-2026-000001");
    assertThat((String) t.execute(s -> numbering.next(company, "INVOICE", LocalDate.of(2027, 1, 2))))
        .as("yearly reset").isEqualTo("FA-2027-000001");
    admin.save(company, "DELIVERY", "BL-{SITE}-{YY}{MM}-{SEQ:4}", "MONTHLY", true, true);
    assertThat((String) t.execute(s -> numbering.next(company, "DELIVERY", LocalDate.of(2026, 11, 30), "CORSO")))
        .isEqualTo("BL-CORSO-2611-0001");
  }

  @Test
  @Requirement(value = "EXT-0008", partial = true)
  void concurrentAllocationsAreGaplessAndRollbackReleasesTheNumber() throws Exception {
    UUID company = company();
    TransactionTemplate t = new TransactionTemplate(tx);
    // A rolled-back document does not consume its number.
    t.executeWithoutResult(s -> {
      numbering.next(company, "INVOICE", LocalDate.of(2026, 5, 1));
      s.setRollbackOnly();
    });
    ExecutorService pool = Executors.newFixedThreadPool(8);
    List<Callable<String>> calls = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      calls.add(() -> t.execute(s -> numbering.next(company, "INVOICE", LocalDate.of(2026, 5, 1))));
    }
    List<String> numbers = new ArrayList<>();
    for (Future<String> f : pool.invokeAll(calls)) {
      numbers.add(f.get());
    }
    pool.shutdown();
    List<Integer> seq = new ArrayList<>(numbers.stream()
        .map(n -> Integer.parseInt(n.substring(n.lastIndexOf('-') + 1))).toList());
    Collections.sort(seq);
    List<Integer> expected = new ArrayList<>();
    for (int i = 1; i <= 40; i++) {
      expected.add(i);
    }
    assertThat(seq).isEqualTo(expected);
  }
}
