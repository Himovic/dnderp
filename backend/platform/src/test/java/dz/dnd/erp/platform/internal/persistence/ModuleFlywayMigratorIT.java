package dz.dnd.erp.platform.internal.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class ModuleFlywayMigratorIT {

  @Autowired
  JdbcTemplate jdbc;

  @Test
  void platformSchemaIsMigratedWithItsOwnHistoryTable() {
    Integer applied = jdbc.queryForObject(
        "select count(*) from platform.flyway_schema_history where success", Integer.class);
    assertThat(applied).isGreaterThanOrEqualTo(1);
    Integer outbox = jdbc.queryForObject(
        "select count(*) from information_schema.tables "
            + "where table_schema = 'platform' and table_name = 'event_publication'",
        Integer.class);
    assertThat(outbox).isEqualTo(1);
  }
}
