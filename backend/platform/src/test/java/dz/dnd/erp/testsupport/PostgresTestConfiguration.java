package dz.dnd.erp.testsupport;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** PostgreSQL 16 Testcontainer wired as the application DataSource. */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfiguration {

  public static final DockerImageName IMAGE = DockerImageName.parse("postgres:16-alpine");

  @Bean
  @ServiceConnection
  PostgreSQLContainer<?> postgresContainer() {
    return new PostgreSQLContainer<>(IMAGE)
        .withDatabaseName("dd_erp")
        .withUsername("dd_erp")
        .withPassword("dd_erp");
  }
}
