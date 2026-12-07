package dz.dnd.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.bi.internal.DashboardService;
import dz.dnd.erp.bi.internal.KpiAdminService;
import dz.dnd.erp.platform.api.KpiProvider;
import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.testsupport.PostgresTestConfiguration;
import dz.dnd.erp.testsupport.Requirement;
import dz.dnd.erp.testsupport.TestUsers;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Maintenance dashboard (BI-142, EXT-0373) on real maintenance data: the cards are configured (KPIs, order, drill-down
 * dimension), the KPI thresholds are changed through a validated request, and the values computed by the maintenance
 * module (MTTR, MTBF, availability, preventive on time, cost) drill down to the work orders.
 */
@SpringBootTest
@Import({PostgresTestConfiguration.class, TestUsers.class})
class MaintenanceDashboardIT {

  @Autowired
  DashboardService dashboards;

  @Autowired
  KpiAdminService kpis;

  @Autowired
  TestUsers users;

  @Autowired
  JdbcTemplate jdbc;

  private UUID equipment(UUID company, String code) {
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO maintenance.equipment (id, company_id, code, name, kind, created_by, created_at) VALUES "
        + "(?, ?, ?, ?, 'EQUIPMENT', 'test', now())", id, company, code, "Équipement " + code);
    return id;
  }

  private void workorder(UUID company, UUID equipment, String kind, String status, LocalDateTime downStart,
      int downHours, LocalDate due, LocalDateTime accepted, String cost) {
    jdbc.update("INSERT INTO maintenance.workorder (id, company_id, number, kind, equipment_id, title, planned_date, "
        + "status, downtime_start, downtime_end, due_date, accepted_at, submitted_at, total_cost, created_by, "
        + "created_at) VALUES (?, ?, ?, ?, ?, 'OT test', ?, ?, ?, ?, ?, ?, ?, ?, 'test', now())", UUID.randomUUID(),
        company, "OT-" + UUID.randomUUID().toString().substring(0, 8), kind, equipment, due == null
            ? downStart.toLocalDate() : due, status, downStart == null ? null : Timestamp.valueOf(downStart),
        downStart == null ? null : Timestamp.valueOf(downStart.plusHours(downHours)), due,
        accepted == null ? null : Timestamp.valueOf(accepted), accepted == null ? null
            : Timestamp.valueOf(accepted.minusHours(1)), new BigDecimal(cost));
  }

  @Test
  @Requirement({"BI-142", "EXT-0373"})
  void maintenanceDashboardIsConfiguredAndComputedOnTheWorkOrders() {
    UUID company = UUID.randomUUID();
    LocalDate month = LocalDate.now().minusMonths(1).withDayOfMonth(1);
    UUID e1 = equipment(company, "EQ-" + UUID.randomUUID().toString().substring(0, 6));
    UUID e2 = equipment(company, "EQ-" + UUID.randomUUID().toString().substring(0, 6));
    // two breakdowns (4 h and 2 h), two preventive orders (one on time, one late)
    workorder(company, e1, "CORRECTIVE", "CLOSED", month.plusDays(1).atTime(8, 0), 4, null,
        month.plusDays(2).atTime(10, 0), "50000");
    workorder(company, e2, "CORRECTIVE", "ACCEPTED", month.plusDays(5).atTime(14, 0), 2, null,
        month.plusDays(6).atTime(10, 0), "30000");
    workorder(company, e1, "PREVENTIVE", "CLOSED", null, 0, month.plusDays(9), month.plusDays(8).atTime(9, 0), "0");
    workorder(company, e2, "PREVENTIVE", "CLOSED", null, 0, month.plusDays(19), month.plusDays(21).atTime(9, 0),
        "0");

    // EXT-0373 configuration: cards, order and drill-down dimension (management control), controlled
    String cdg = "cdg-" + UUID.randomUUID().toString().substring(0, 8);
    users.as(cdg, "MANAGEMENT_CONTROLLER");
    List<Map<String, Object>> original = dashboards.cards("MAINTENANCE");
    List<DashboardService.Card> layout = List.of(new DashboardService.Card("MNT_COST", "EQUIPMENT"),
        new DashboardService.Card("MNT_MTTR", "EQUIPMENT"), new DashboardService.Card("MNT_AVAILABILITY", null),
        new DashboardService.Card("MNT_PREVENTIVE_ON_TIME", "EQUIPMENT"));
    assertThatThrownBy(() -> dashboards.configure("MAINTENANCE", layout, " ")).hasMessage("BI_CHANGE_REASON_REQUIRED");
    assertThatThrownBy(() -> dashboards.configure("MAINTENANCE", List.of(new DashboardService.Card("MNT_COST",
        "CUSTOMER")), "Axe client")).hasMessage("BI_DIMENSION_UNKNOWN");
    assertThatThrownBy(() -> dashboards.configure("MAINTENANCE", List.of(new DashboardService.Card("MNT_NOPE",
        null)), "Indicateur inconnu")).hasMessage("BI_KPI_UNKNOWN");
    assertThatThrownBy(() -> dashboards.configure("MAINTENANCE", List.of(new DashboardService.Card("MNT_COST", null),
        new DashboardService.Card("MNT_COST", null)), "Doublon")).hasMessage("BI_DASHBOARD_DUPLICATE");
    assertThat(dashboards.configure("MAINTENANCE", layout, "Comité maintenance : coûts en premier"))
        .extracting(c -> c.get("kpi_code"))
        .containsExactly("MNT_COST", "MNT_MTTR", "MNT_AVAILABILITY", "MNT_PREVENTIVE_ON_TIME");
    // thresholds of a KPI: requested by management control, applied once validated by the Direction
    Map<String, Object> change = kpis.requestChange(company, "MNT_MTTR", new KpiAdminService.Settings(
        new BigDecimal("2"), new BigDecimal("5"), new BigDecimal("1.5"), null, null, "MAINTENANCE_MANAGER"),
        "Objectif MTTR revu au comité maintenance");
    assertThatThrownBy(() -> kpis.decide((UUID) change.get("id"), true, "ok")).hasMessage("ACCESS_DENIED");
    users.as("dg-" + UUID.randomUUID().toString().substring(0, 8), "EXECUTIVE");
    kpis.decide((UUID) change.get("id"), true, "Validé");
    // the maintenance manager cannot change the layout
    String manager = "rm-" + UUID.randomUUID().toString().substring(0, 8);
    users.as(manager, "MAINTENANCE_MANAGER");
    assertThatThrownBy(() -> dashboards.configure("MAINTENANCE", layout, "Ordre")).hasMessage("ACCESS_DENIED");

    // BI-142 dashboard: values computed by the maintenance module for the month, levels from the thresholds
    Map<String, Object> board = dashboards.dashboard(company, "MAINTENANCE", month);
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> cards = (List<Map<String, Object>>) board.get("cards");
    assertThat(cards).extracting(c -> c.get("code"))
        .containsExactly("MNT_COST", "MNT_MTTR", "MNT_AVAILABILITY", "MNT_PREVENTIVE_ON_TIME");
    Map<String, Object> cost = cards.get(0);
    assertThat((BigDecimal) cost.get("value")).isEqualByComparingTo("80000");
    Map<String, Object> mttr = cards.get(1);
    assertThat((BigDecimal) mttr.get("value")).isEqualByComparingTo("3");
    assertThat(mttr.get("level")).as("3 h between the warning (2 h) and the alert (5 h)").isEqualTo("WARN");
    assertThat((BigDecimal) cards.get(2).get("value")).isLessThan(new BigDecimal("100")).isGreaterThan(
        new BigDecimal("99"));
    assertThat((BigDecimal) cards.get(3).get("value")).isEqualByComparingTo("50");
    // drill-down by equipment and source work orders
    LocalDate end = month.plusMonths(1).minusDays(1);
    @SuppressWarnings("unchecked")
    List<KpiProvider.Point> bars = (List<KpiProvider.Point>) dashboards.drill(company, "MNT_COST", month, end,
        "EQUIPMENT", null, null).get("breakdown");
    assertThat(bars).hasSize(2);
    assertThat(bars.get(0).value()).isEqualByComparingTo("50000");
    PageResponse<Map<String, Object>> orders = dashboards.details(company, "MNT_COST", month, end, "EQUIPMENT",
        bars.get(0).key(), 0, 20);
    assertThat(orders.content())
        .allSatisfy(o -> assertThat((String) o.get("link")).startsWith("/maintenance/workorders/"));
    assertThat(orders.content()).extracting(o -> (BigDecimal) o.get("total_cost"))
        .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class).contains(new BigDecimal("50000"));
    // the dashboard is reserved to its read permission
    users.as("mag-" + UUID.randomUUID().toString().substring(0, 8), "STOREKEEPER");
    assertThatThrownBy(() -> dashboards.dashboard(company, "MAINTENANCE", month)).hasMessage("ACCESS_DENIED");

    // restore the delivered layout
    users.as(cdg, "MANAGEMENT_CONTROLLER");
    dashboards.configure("MAINTENANCE", original.stream().map(c -> new DashboardService.Card(
        (String) c.get("kpi_code"), (String) c.get("default_dimension"))).toList(), "Retour à la maquette livrée");
  }
}
