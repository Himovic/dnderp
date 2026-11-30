package dz.dnd.erp.platform.internal.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.testsupport.Requirement;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class AuditChainIT extends PlatformIntegrationTest {

  @Autowired
  AuditTrail audit;
  @Autowired
  AuditVerifier verifier;
  @Autowired
  AuditQueryService query;
  @Autowired
  JdbcTemplate jdbc;
  @Autowired
  PlatformTransactionManager tx;

  @Test
  @Requirement({"DSI-161", "EXT-0412", "EXT-0414"})
  @Requirement(value = {"FIN-007", "EXT-0042"}, partial = true)
  void everyEntryIsChainedAndTheChainVerifies() {
    users.as(unique("auditor"), "AUDITOR");
    String id = unique("doc");
    new TransactionTemplate(tx).executeWithoutResult(s -> {
      audit.record("test", "Price", id, "UPDATE", Map.of("price", "100.00"), Map.of("price", "120.00"), "hausse", null);
      audit.record("test", "Price", id, "UPDATE", Map.of("price", "120.00"), Map.of("price", "110.00"), null, null);
    });
    PageResponse<AuditQueryService.Entry> found = query.search(
        new AuditQueryService.Filter("test", "Price", id, null, null, null, null), 0, 10);
    assertThat(found.content()).hasSize(2);
    assertThat(found.content().get(1).diff()).contains("100.00").contains("120.00").contains("before");
    assertThat(found.content().get(0).actor()).startsWith("auditor");
    assertThat(verifier.verify().valid()).isTrue();
  }

  @Test
  @Requirement({"EXT-0413", "DSI-161"})
  void auditLogIsAppendOnly() {
    new TransactionTemplate(tx).executeWithoutResult(s ->
        audit.record("test", "X", unique("x"), "CREATE", null, Map.of("a", 1), null, null));
    assertThatThrownBy(() -> jdbc.update("UPDATE platform.audit_log SET actor = 'mallory'"))
        .hasMessageContaining("append-only");
    assertThatThrownBy(() -> jdbc.update("DELETE FROM platform.audit_log"))
        .hasMessageContaining("append-only");
  }

  @Test
  @Requirement({"EXT-0413", "DSI-161"})
  void tamperingByADatabaseAdministratorIsDetected() {
    new TransactionTemplate(tx).executeWithoutResult(s ->
        audit.record("test", "Bank", unique("rib"), "UPDATE", Map.of("rib", "A"), Map.of("rib", "B"), null, null));
    TransactionTemplate rollback = new TransactionTemplate(tx);
    AuditVerifier.Result tampered = rollback.execute(status -> {
      jdbc.execute("ALTER TABLE platform.audit_log DISABLE TRIGGER audit_log_no_update");
      jdbc.update("UPDATE platform.audit_log SET after_state = '{\"rib\":\"MALLORY\"}'::jsonb "
          + "WHERE seq = (SELECT max(seq) FROM platform.audit_log)");
      AuditVerifier.Result r = verifier.verify();
      status.setRollbackOnly();
      return r;
    });
    assertThat(tampered.valid()).isFalse();
    assertThat(tampered.message()).contains("Contenu modifié");
    assertThat(verifier.verify().valid()).as("rolled back").isTrue();
  }
}
