package dz.dnd.erp;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.KpiProvider.Definition;
import dz.dnd.erp.platform.api.KpiProvider.Query;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Every KPI published by every business module computes, breaks down by each of its dimensions (and filters on it)
 * and lists its source rows on the demo data set: the SQL of the providers runs against the real module schemas.
 */
@SpringBootTest(properties = "erp.seed.locations=classpath:seed")
@Import(PostgresTestConfiguration.class)
class BiProvidersIT {

  @Autowired
  List<KpiProvider> providers;

  @Autowired
  JdbcTemplate jdbc;

  @Test
  @Requirement(value = {"BI-137", "BI-138", "BI-139", "BI-140", "BI-141", "BI-142", "BI-143", "BI-144"},
      partial = true)
  void everyKpiOfEveryModuleComputesBreaksDownAndDrillsDownOnTheDemoData() {
    UUID company = jdbc.queryForObject("SELECT id FROM platform.company ORDER BY code LIMIT 1", UUID.class);
    LocalDate to = LocalDate.now();
    LocalDate from = to.minusYears(1).withDayOfMonth(1);
    Set<String> codes = new HashSet<>();
    Set<String> domains = new HashSet<>();
    for (KpiProvider p : providers) {
      for (Definition d : p.definitions()) {
        assertThat(codes.add(d.code())).as("duplicate KPI " + d.code()).isTrue();
        domains.add(d.domain());
        Query q = new Query(company, from, to, null, null);
        p.value(d.code(), q);
        assertThat(p.details(d.code(), q, 0, 5).content()).as(d.code()).hasSizeLessThanOrEqualTo(5);
        for (String dim : d.dimensions()) {
          List<KpiProvider.Point> points = p.breakdown(d.code(), dim, q);
          assertThat(points).as(d.code() + "/" + dim).isNotNull();
          String key = points.isEmpty() ? UUID.randomUUID().toString() : points.get(0).key();
          Query filtered = new Query(company, from, to, dim, key);
          p.value(d.code(), filtered);
          p.details(d.code(), filtered, 0, 5);
        }
      }
    }
    assertThat(codes).hasSizeGreaterThanOrEqualTo(40);
    assertThat(domains).contains("SALES", "FINANCE", "PURCHASING", "WMS", "PRODUCTION", "QUALITY", "MAINTENANCE",
        "HR", "DSI");
    // every KPI of the delivered dashboards is published by a module
    assertThat(jdbc.queryForList("SELECT DISTINCT kpi_code FROM bi.dashboard_kpi", String.class))
        .allSatisfy(c -> assertThat(codes).contains(c));
  }
}
