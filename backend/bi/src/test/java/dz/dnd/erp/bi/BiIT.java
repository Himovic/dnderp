package dz.dnd.erp.bi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.bi.internal.DashboardService;
import dz.dnd.erp.bi.internal.DashboardService.ExportRequest;
import dz.dnd.erp.bi.internal.KpiAdminService;
import dz.dnd.erp.bi.internal.KpiAdminService.Settings;
import dz.dnd.erp.bi.internal.SnapshotService;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@Import(BiIT.TestKpis.class)
class BiIT extends BiIntegrationTest {

  /** Test provider: values set by the tests per company; revenue broken down by customer with source rows. */
  @TestConfiguration
  static class TestKpis {
    static final Map<String, BigDecimal> VALUES = new ConcurrentHashMap<>();

    @Bean
    KpiProvider testKpiProvider() {
      return new KpiProvider() {
        @Override
        public List<Definition> definitions() {
          return List.of(
              new Definition("SAL_REVENUE", "SALES", Unit.AMOUNT, true, new BigDecimal("1000"), new BigDecimal("500"),
                  List.of("CUSTOMER"), false, "Chiffre d'affaires", "Revenue", "رقم الأعمال"),
              new Definition("MNT_MTTR", "MAINTENANCE", Unit.HOURS, false, new BigDecimal("4"), new BigDecimal("8"),
                  List.of("EQUIPMENT"), false, "MTTR", "MTTR", "MTTR"),
              new Definition("PAY_MASS", "HR", Unit.AMOUNT, false, null, null, List.of(), true, "Masse salariale",
                  "Payroll", "كتلة الأجور"));
        }

        @Override
        public BigDecimal value(String code, Query q) {
          BigDecimal v = VALUES.get(q.companyId() + code + q.from().withDayOfMonth(1));
          if (v != null && q.filteredOn("CUSTOMER")) {
            return "C1".equals(q.dimensionValue()) ? v.multiply(new BigDecimal("0.6")) : v.multiply(
                new BigDecimal("0.4"));
          }
          return v;
        }

        @Override
        public List<Point> breakdown(String code, String dimension, Query q) {
          BigDecimal v = value(code, new Query(q.companyId(), q.from(), q.to(), null, null));
          return v == null ? List.of() : List.of(new Point("C1", "Client 1", v.multiply(new BigDecimal("0.6"))),
              new Point("C2", "Client 2; Sud", v.multiply(new BigDecimal("0.4"))));
        }

        @Override
        public PageResponse<Map<String, Object>> details(String code, Query q, int page, int size) {
          List<Map<String, Object>> rows = new ArrayList<>();
          int total = 2500;
          for (int i = page * size; i < Math.min(total, (page + 1) * size); i++) {
            rows.add(Map.of("number", "FAC-" + i, "amount", BigDecimal.ONE, "link", "/sales/invoices/" + i));
          }
          return new PageResponse<>(rows, page, size, total, (total + size - 1) / size);
        }
      };
    }
  }

  @Autowired
  KpiAdminService admin;
  @Autowired
  SnapshotService snapshots;
  @Autowired
  DashboardService dashboards;
  @Autowired
  JdbcTemplate jdbc;

  private static final LocalDate MONTH = LocalDate.now().withDayOfMonth(1);

  private static void set(UUID company, String code, LocalDate month, String value) {
    TestKpis.VALUES.put(company + code + month, new BigDecimal(value));
  }

  @Test
  @Requirement({"BI-137", "BI-139", "BI-144", "EXT-0355", "EXT-0361", "EXT-0379", "EXT-0380", "EXT-0381"})
  @Requirement(value = {"SCE-036", "D08", "BI-142", "EXT-0373"}, partial = true)
  void dashboardCardsComeFromTheMonthlySnapshotsAndDrillDownToTheSourceDocuments() {
    UUID company = UUID.randomUUID();
    set(company, "SAL_REVENUE", MONTH, "2500");
    set(company, "SAL_REVENUE", MONTH.minusMonths(1), "2100");
    set(company, "MNT_MTTR", MONTH, "3.5");
    users.as("bi-direction", "EXECUTIVE");
    assertThat(dashboards.dashboards()).extracting(d -> d.get("code")).contains("DG", "SALES", "MAINTENANCE", "HR");
    Map<String, Object> dg = dashboards.dashboard(company, "SALES", MONTH);
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> cards = (List<Map<String, Object>>) dg.get("cards");
    Map<String, Object> revenue = cards.stream().filter(c -> "SAL_REVENUE".equals(c.get("code"))).findFirst()
        .orElseThrow();
    assertThat((BigDecimal) revenue.get("value")).isEqualByComparingTo("2500");
    assertThat(revenue.get("level")).isEqualTo("OK");

    // drill-down: breakdown by customer, filter on one customer, source documents paginated
    Map<String, Object> drill = dashboards.drill(company, "SAL_REVENUE", MONTH, LocalDate.now(), "CUSTOMER", null,
        null);
    @SuppressWarnings("unchecked")
    List<KpiProvider.Point> bars = (List<KpiProvider.Point>) drill.get("breakdown");
    assertThat(bars).extracting(KpiProvider.Point::key).containsExactly("C1", "C2");
    assertThat((BigDecimal) dashboards.drill(company, "SAL_REVENUE", MONTH, LocalDate.now(), null, "CUSTOMER", "C1")
        .get("value")).isEqualByComparingTo("1500");
    assertThat(dashboards.details(company, "SAL_REVENUE", MONTH, LocalDate.now(), "CUSTOMER", "C1", 1, 50)
        .content()).hasSize(50);
    assertThatThrownBy(() -> dashboards.drill(company, "SAL_REVENUE", MONTH, LocalDate.now(), "ITEM", null, null))
        .hasMessageContaining("BI_DIMENSION_UNKNOWN");

    // a dashboard is reserved to its read permission
    users.as("bi-magasinier", "STOREKEEPER");
    assertThatThrownBy(() -> dashboards.dashboard(company, "SALES", MONTH)).isInstanceOf(BusinessException.class)
        .hasMessageContaining("ACCESS_DENIED");
    assertThatThrownBy(() -> dashboards.drill(company, "SAL_REVENUE", MONTH, LocalDate.now(), null, null, null))
        .hasMessageContaining("ACCESS_DENIED");
  }

  @Test
  @Requirement({"BI-147", "EXT-0388", "EXT-0389", "EXT-0390", "EXT-0357", "EXT-0360", "EXT-0366", "EXT-0369",
      "EXT-0372", "EXT-0378"})
  void monthlyHistoryIsFingerprintedAndAFrozenMonthCannotBeRecomputed() {
    UUID company = UUID.randomUUID();
    LocalDate previous = MONTH.minusMonths(1);
    set(company, "SAL_REVENUE", previous, "1800");
    users.as("bi-cdg", "MANAGEMENT_CONTROLLER");
    snapshots.computeNow(company, previous, null, null);
    assertThat(snapshots.history(company, "SAL_REVENUE", previous, previous)).singleElement()
        .satisfies(s -> assertThat((BigDecimal) s.get("value")).isEqualByComparingTo("1800"));
    // recomputable while not frozen
    set(company, "SAL_REVENUE", previous, "1900");
    snapshots.computeNow(company, previous, "SAL_REVENUE", null);
    assertThat(snapshots.verify(company)).isEmpty();
    assertThat(snapshots.freeze(company, previous)).isGreaterThanOrEqualTo(1);
    // violation: the frozen month is immutable
    set(company, "SAL_REVENUE", previous, "2000");
    assertThatThrownBy(() -> snapshots.computeNow(company, previous, "SAL_REVENUE", null))
        .hasMessageContaining("BI_SNAPSHOT_FROZEN");
    assertThat((BigDecimal) snapshots.history(company, "SAL_REVENUE", previous, previous).get(0).get("value"))
        .isEqualByComparingTo("1900");
    // the current month cannot be frozen
    assertThatThrownBy(() -> snapshots.freeze(company, MONTH)).hasMessageContaining("BI_MONTH_NOT_ENDED");
    // tampering is detected by the fingerprint
    jdbc.update("UPDATE bi.snapshot SET value = 1 WHERE company_id = ? AND kpi_code = 'SAL_REVENUE'", company);
    assertThat(snapshots.verify(company)).hasSize(1);
  }

  @Test
  @Requirement({"BI-146", "EXT-0382", "EXT-0383", "EXT-0384", "EXT-0374", "EXT-0365", "EXT-0368", "EXT-0377"})
  void thresholdCrossingRaisesAnAlertAcknowledgedWithAnAnalysisAndClosedBackToNormal() {
    UUID company = UUID.randomUUID();
    set(company, "MNT_MTTR", MONTH, "9.5");
    users.as("bi-cdg2", "MANAGEMENT_CONTROLLER");
    snapshots.computeNow(company, MONTH, "MNT_MTTR", null);
    PageResponse<Map<String, Object>> alerts = snapshots.alertsOf(company, "OPEN", 0, 20);
    assertThat(alerts.content()).singleElement().satisfies(a -> {
      assertThat(a.get("kpi_code")).isEqualTo("MNT_MTTR");
      assertThat(a.get("level")).isEqualTo("ALERT");
    });
    UUID alert = (UUID) alerts.content().get(0).get("id");
    // violation: no analysis
    assertThatThrownBy(() -> snapshots.acknowledge(alert, "vu")).hasMessageContaining("BI_ALERT_COMMENT_REQUIRED");
    assertThat(snapshots.acknowledge(alert, "Panne compresseur CF02, pièce commandée").get("status"))
        .isEqualTo("ACKNOWLEDGED");
    // still in alert: no duplicate
    snapshots.computeNow(company, MONTH, "MNT_MTTR", null);
    assertThat(snapshots.alertsOf(company, null, 0, 20).content()).hasSize(1);
    // back to normal: closed
    set(company, "MNT_MTTR", MONTH, "2");
    snapshots.computeNow(company, MONTH, "MNT_MTTR", null);
    assertThat(snapshots.alertsOf(company, "CLOSED", 0, 20).content()).hasSize(1);
  }

  @Test
  @Requirement({"EXT-0356", "EXT-0358", "EXT-0359", "EXT-0364", "EXT-0370", "EXT-0371", "EXT-0376", "EXT-0367"})
  void kpiThresholdChangesApplyOnlyOnceValidatedByAnotherUser() {
    UUID company = UUID.randomUUID();
    users.as("bi-cdg3", "MANAGEMENT_CONTROLLER");
    Map<String, Object> change = admin.requestChange(company, "SAL_REVENUE", new Settings(new BigDecimal("3000"),
        new BigDecimal("2000"), new BigDecimal("5000"), true, false, "KEY_USER_SALES"), "Objectif commercial 2027");
    // not applied before validation
    assertThat((BigDecimal) admin.kpis(company).stream().filter(k -> "SAL_REVENUE".equals(k.get("code"))).findFirst()
        .orElseThrow().get("warn_threshold")).isEqualByComparingTo("1000");
    UUID id = (UUID) change.get("id");
    // violation: the requester cannot validate (and has no validation right)
    assertThatThrownBy(() -> admin.decide(id, true, "ok")).isInstanceOf(BusinessException.class);
    users.as("bi-both", "MANAGEMENT_CONTROLLER", "KEY_USER_FINANCE");
    Map<String, Object> own = admin.requestChange(company, "SAL_REVENUE", new Settings(new BigDecimal("1"), null, null,
        true, false, null), "Essai de contournement");
    assertThatThrownBy(() -> admin.decide((UUID) own.get("id"), true, "ok")).hasMessageContaining(
        "SOD_BI_KPI_CHANGE");
    users.as("bi-daf", "KEY_USER_FINANCE");
    assertThat(admin.decide(id, true, "Validé en comité").get("status")).isEqualTo("APPROVED");
    Map<String, Object> k = admin.kpis(company).stream().filter(x -> "SAL_REVENUE".equals(x.get("code"))).findFirst()
        .orElseThrow();
    assertThat((BigDecimal) k.get("warn_threshold")).isEqualByComparingTo("3000");
    assertThat(k.get("owner_role")).isEqualTo("KEY_USER_SALES");
    assertThatThrownBy(() -> admin.decide(id, true, "bis")).hasMessageContaining("BI_CHANGE_NOT_PENDING");
  }

  @Test
  @Requirement({"BI-145", "EXT-0385", "EXT-0386", "EXT-0387", "EXT-0391", "EXT-0392", "EXT-0393", "EXT-0362"})
  void exportsAreControlledWatermarkedAndLoggedAndConfidentialKpisReserved() {
    UUID company = UUID.randomUUID();
    set(company, "SAL_REVENUE", MONTH, "2500");
    set(company, "PAY_MASS", MONTH, "4500000");
    users.as("bi-cdg4", "MANAGEMENT_CONTROLLER");
    String csv = dashboards.export(company, "SAL_REVENUE", new ExportRequest("DETAILS", MONTH, LocalDate.now(), null,
        null, null, null));
    assertThat(csv).startsWith("# D&D ERP").contains("bi-cdg4").contains("FAC-2499");
    assertThat(csv.lines().count()).isEqualTo(2 + 2500);
    String bars = dashboards.export(company, "SAL_REVENUE", new ExportRequest("BREAKDOWN", MONTH, LocalDate.now(),
        "CUSTOMER", null, null, null));
    assertThat(bars).contains("\"Client 2; Sud\"");
    // violation: confidential KPI without purpose
    assertThatThrownBy(() -> dashboards.export(company, "PAY_MASS", new ExportRequest("HISTORY", MONTH,
        LocalDate.now(), null, null, null, " "))).hasMessageContaining("BI_EXPORT_PURPOSE_REQUIRED");
    assertThat(dashboards.export(company, "PAY_MASS", new ExportRequest("HISTORY", MONTH, LocalDate.now(), null, null,
        null, "Revue budgétaire du comité de direction"))).contains("CONFIDENTIEL");
    assertThat(dashboards.exports(company, 0, 20).content()).hasSize(3)
        .allSatisfy(e -> assertThat(e.get("sha256")).isNotNull());
    // violation: no export right; confidential KPI hidden from a domain manager without the right
    users.as("bi-commercial", "SALES_REP");
    assertThatThrownBy(() -> dashboards.export(company, "SAL_REVENUE", new ExportRequest("DETAILS", MONTH,
        LocalDate.now(), null, null, null, null))).hasMessageContaining("ACCESS_DENIED");
    users.as("bi-ku-rh", "KEY_USER_HR");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> hr = (List<Map<String, Object>>) dashboards.dashboard(company, "HR", MONTH).get("cards");
    assertThat(hr).filteredOn(c -> "PAY_MASS".equals(c.get("code"))).singleElement()
        .satisfies(c -> {
          assertThat(c.get("masked")).isEqualTo(true);
          assertThat(c).doesNotContainKey("value");
        });
    assertThatThrownBy(() -> dashboards.drill(company, "PAY_MASS", MONTH, LocalDate.now(), null, null, null))
        .hasMessageContaining("ACCESS_DENIED");
  }

  @Test
  @Requirement({"BI-148", "EXT-0394", "EXT-0395", "EXT-0396", "EXT-0397", "EXT-0398", "EXT-0399"})
  void biConnectorServesTheStarModelPaginatedAndDashboardsStayFastOnALargeHistory() {
    UUID company = UUID.randomUUID();
    users.as("bi-admin", "ERP_ADMIN");
    assertThat(dashboards.feedKpis(company)).extracting(k -> k.get("kpi_code")).contains("SAL_REVENUE")
        .doesNotContain("PAY_MASS");
    // 10 years × 3 KPIs of history
    for (int m = 1; m <= 120; m++) {
      for (String code : List.of("SAL_REVENUE", "MNT_MTTR", "PAY_MASS")) {
        jdbc.update("INSERT INTO bi.snapshot (id, company_id, kpi_code, period, period_end, value, level, duration_ms, "
            + "computed_by, computed_at, hash) VALUES (?, ?, ?, ?, ?, ?, 'OK', 1, 'test', now(), 'x')",
            UUID.randomUUID(),
            company, code, MONTH.minusMonths(m), MONTH.minusMonths(m - 1L).minusDays(1), BigDecimal.valueOf(m));
      }
    }
    PageResponse<Map<String, Object>> page = dashboards.feedSnapshots(company, null, 0, 100);
    assertThat(page.totalElements()).isEqualTo(240);
    assertThat(page.content()).hasSize(100).noneMatch(s -> "PAY_MASS".equals(s.get("kpi_code")));
    assertThat(dashboards.feedSnapshots(company, MONTH.minusMonths(12), 0, 100).totalElements()).isEqualTo(24);
    // violation: the feed needs its own right
    users.as("bi-commercial2", "SALES_REP");
    assertThatThrownBy(() -> dashboards.feedKpis(company)).hasMessageContaining("ACCESS_DENIED");

    set(company, "SAL_REVENUE", MONTH, "2500");
    users.as("bi-direction2", "EXECUTIVE");
    long start = System.nanoTime();
    dashboards.dashboard(company, "SALES", MONTH);
    dashboards.dashboard(company, "SALES", MONTH);
    long ms = (System.nanoTime() - start) / 1_000_000;
    assertThat(ms).isLessThan(2000);
    assertThat(snapshots.history(company, "SAL_REVENUE", MONTH.minusMonths(11), MONTH)).hasSize(12)
        .allSatisfy(s -> assertThat(((Number) s.get("duration_ms")).intValue()).isLessThan(2000));
  }
}
