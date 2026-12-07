package dz.dnd.erp.platform.internal.console;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.testsupport.Requirement;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class AdminExportsIT extends PlatformIntegrationTest {

  @Autowired
  ConsoleService console;
  @Autowired
  JdbcTemplate jdbc;

  @Test
  @Requirement("DSI-166")
  void administrationExportsAreReservedToTheConsoleAndLogged() {
    String admin = unique("exp-admin");
    users.as(admin, "ERP_ADMIN");
    assertThat(console.adminExports()).contains("users", "assignments", "permissions", "sod-rules", "parameters",
        "control-rules", "job-runs");
    String users = new String(console.adminExport("users"), StandardCharsets.UTF_8);
    assertThat(users).contains("username;display_name").contains(admin);
    String assignments = new String(console.adminExport("assignments"), StandardCharsets.UTF_8);
    assertThat(assignments).contains(admin + ";ERP_ADMIN");
    assertThat(new String(console.adminExport("sod-rules"), StandardCharsets.UTF_8)).contains("permission_a");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM platform.export_log WHERE actor = ? AND object_type LIKE "
        + "'admin-%'", Long.class, admin)).isEqualTo(3);
    assertThatThrownBy(() -> console.adminExport("passwords")).hasMessageContaining("NOT_FOUND");
    // violation: a business user has no access to the administration exports
    this.users.as(unique("exp-clerk"), "STOREKEEPER");
    assertThatThrownBy(() -> console.adminExport("users")).hasMessage("ACCESS_DENIED");
  }
}
