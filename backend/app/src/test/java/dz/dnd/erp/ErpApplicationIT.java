package dz.dnd.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Full application boot: every module schema migrated, OpenAPI exported. */
@SpringBootTest
@AutoConfigureMockMvc
@org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability
@Import(PostgresTestConfiguration.class)
class ErpApplicationIT {

  @Autowired
  MockMvc mvc;

  @Autowired
  JdbcTemplate jdbc;

  @Test
  void everyModuleOwnsItsSchema() {
    var schemas = jdbc.queryForList(
        "select schema_name from information_schema.schemata", String.class);
    assertThat(schemas).contains("platform", "masterdata");
  }

  @Test
  @Requirement(value = {"EXT-0415", "EXT-0442", "DSI-168"}, partial = true)
  void exportsOpenApiDocument() throws Exception {
    var body = mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.openapi").value(org.hamcrest.Matchers.startsWith("3.")))
        .andReturn().getResponse().getContentAsString();
    Path out = Path.of("target/openapi/dd-erp.json");
    Files.createDirectories(out.getParent());
    Files.writeString(out, body);
  }

  @Test
  @Requirement(value = "EXT-0418", partial = true)
  void exposesPrometheusMetrics() throws Exception {
    mvc.perform(get("/actuator/prometheus")).andExpect(status().isOk());
  }
}
