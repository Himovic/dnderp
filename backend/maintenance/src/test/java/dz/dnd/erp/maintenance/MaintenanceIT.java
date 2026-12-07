package dz.dnd.erp.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.inventory.InventoryIntegrationTest;
import dz.dnd.erp.inventory.StockService;
import dz.dnd.erp.maintenance.internal.ContractService;
import dz.dnd.erp.maintenance.internal.ContractService.ContractCommand;
import dz.dnd.erp.maintenance.internal.EquipmentService;
import dz.dnd.erp.maintenance.internal.EquipmentService.EquipmentCommand;
import dz.dnd.erp.maintenance.internal.MaintenanceQueries;
import dz.dnd.erp.maintenance.internal.StopService;
import dz.dnd.erp.maintenance.internal.StopService.StopCommand;
import dz.dnd.erp.maintenance.internal.WorkOrderService;
import dz.dnd.erp.maintenance.internal.WorkOrderService.Assignment;
import dz.dnd.erp.masterdata.internal.item.Item;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class MaintenanceIT extends InventoryIntegrationTest {

  @Autowired
  EquipmentService equipment;
  @Autowired
  WorkOrderService workorders;
  @Autowired
  MaintenanceQueries queries;
  @Autowired
  ContractService contracts;
  @Autowired
  StopService stops;

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Map<String, Object> m, String key) {
    return (List<Map<String, Object>>) m.get(key);
  }

  private String role(String... patterns) {
    String code = "TEST_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
    UUID role = UUID.randomUUID();
    jdbc.update("INSERT INTO platform.app_role (id, code, label_fr, system_role, created_at, created_by, updated_at, "
        + "updated_by) VALUES (?, ?, ?, FALSE, now(), 'test', now(), 'test')", role, code, code);
    for (String p : patterns) {
      jdbc.update("INSERT INTO platform.role_permission (role_id, pattern) VALUES (?, ?)", role, p);
    }
    return code;
  }

  /** Saw blade: spare part in pieces, 10 in stock at 2 000 DA. */
  private UUID blade() {
    users.as(unique("buyer-md"), "BUYER");
    Item it = items.create(site.company(), unique("LAME"), new Item.Attributes("Lame de scie à ruban", null, null,
        "SPARE_PART", "PCE", "PCE", "KG", false, null, null, "DRY", null, null, null, null, false, "FIFO", "TVA19",
        "PIECE"), List.of(), List.of());
    items.submit(it.getId());
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    items.validateItem(it.getId());
    stock.receive(new StockService.Receipt(site.company(), it.getId(), null, null, null, site.loc("CF01-02"),
        BigDecimal.TEN, null, new BigDecimal("20000"), "31", "AVAILABLE", "OPENING", "test", null, "Opening",
        unique("op")));
    users.clear();
    return it.getId();
  }

  /** Refrigeration repair service (purchased through a requisition). */
  private UUID service() {
    users.as(unique("buyer-md"), "BUYER");
    Item it = items.create(site.company(), unique("SRV"), new Item.Attributes("Dépannage frigorifique", null, null,
        "SERVICE", "PCE", "PCE", "KG", false, null, null, "DRY", null, null, null, null, false, "FIFO", "TVA19",
        "MATIERE"), List.of(), List.of());
    items.submit(it.getId());
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    items.validateItem(it.getId());
    users.clear();
    return it.getId();
  }

  private UUID node(String code, UUID parent, String kind, String criticality) {
    return equipment.createEquipment(site.company(), new EquipmentCommand(unique(code), code, parent, kind,
        criticality, "PROD", null, null, null, LocalDate.now().minusYears(3), null, null));
  }

  @Test
  @Requirement({"D06", "SCE-030", "SCE-032", "MAI-110", "MAI-111", "MAI-112", "MAI-113", "MAI-115", "MAI-116",
      "MAI-117", "MAI-118", "MAI-120", "EXT-0268", "EXT-0269", "EXT-0270", "EXT-0271", "EXT-0272", "EXT-0273",
      "EXT-0274", "EXT-0275", "EXT-0276", "EXT-0277", "EXT-0278", "EXT-0279", "EXT-0280", "EXT-0281", "EXT-0282",
      "EXT-0286", "EXT-0287", "EXT-0288", "EXT-0289", "EXT-0290", "EXT-0291", "EXT-0292", "EXT-0293", "EXT-0294",
      "EXT-0298", "EXT-0299", "EXT-0300"})
  void preventiveWorkOrdersAreGeneratedByCalendarAndCounterAndRunWithPermitStoreIssuesAcceptanceAndClosing() {
    newSite("5000000", "1000000");
    UUID blade = blade();
    users.as(unique("ku-mnt"), "KEY_USER_MAINTENANCE");
    UUID plant = node("USINE", null, "SITE", "C");
    UUID line = node("LIGNE-DEC", plant, "LINE", "B");
    UUID saw = node("SCIE-01", line, "EQUIPMENT", "A");
    node("MOTEUR", saw, "COMPONENT", "A");
    assertThat(equipment.tree(site.company())).extracting(e -> ((Number) e.get("depth")).intValue())
        .containsExactly(0, 1, 2, 3);
    UUID counter = equipment.addCounter(saw, "H", "h");
    workorders.setReorderPoint(site.company(), blade, new BigDecimal("9"), new BigDecimal("20"), "PROD");
    equipment.createPlan(site.company(), new EquipmentService.PlanCommand(unique("GR"), "Graissage et contrôle "
        + "lame", saw, "CALENDAR", 30, LocalDate.now(), null, null, null, new BigDecimal("2"), "Graisser les paliers, "
        + "contrôler la tension de lame", List.of(new EquipmentService.PlanPart(blade, new BigDecimal("2")))));
    equipment.createPlan(site.company(), new EquipmentService.PlanCommand(unique("REV"), "Révision 500 h", saw,
        "COUNTER", null, null, counter, new BigDecimal("500"), null, new BigDecimal("4"), "Révision complète du "
        + "moteur et des guides", List.of()));

    // SCE-030: calendar plan due within the horizon → one OT, generated once
    String manager = unique("resp-mnt");
    users.as(manager, "MAINTENANCE_MANAGER");
    List<UUID> created = equipment.generateDue(site.company());
    assertThat(created).hasSize(1);
    assertThat(equipment.generateDue(site.company())).isEmpty();
    // SCE-030: counter plan → OT when the reading reaches 500 h; readings never decrease
    String tech = unique("tech");
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    equipment.read(counter, new BigDecimal("300"));
    equipment.read(counter, new BigDecimal("520"));
    assertThatThrownBy(() -> equipment.read(counter, new BigDecimal("510"))).hasMessage("MNT_COUNTER_DECREASING");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM maintenance.workorder WHERE equipment_id = ? AND kind = "
        + "'PREVENTIVE'", Long.class, saw)).isEqualTo(2);
    UUID wo = created.get(0);
    UUID counterWo = jdbc.queryForObject("SELECT id FROM maintenance.workorder WHERE equipment_id = ? AND id <> ?",
        UUID.class, saw, wo);

    // planning: technician assigned, parts reserved FEFO (SCE-032)
    users.as(manager, "MAINTENANCE_MANAGER");
    Map<String, Object> o = workorders.release(wo, List.of(new Assignment(tech, LocalDate.now(), new BigDecimal(
        "2"))));
    assertThat(o.get("status")).isEqualTo("RELEASED");
    assertThat(stock.available(site.company(), blade).get(0).reservedPrimary()).isEqualByComparingTo("2");
    // PCI 2: critical equipment → permit and lockout before starting
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    assertThatThrownBy(() -> workorders.start(wo)).hasMessage("MNT_PERMIT_REQUIRED");
    users.as(manager, "MAINTENANCE_MANAGER");
    workorders.validatePermit(wo, "PT-2026-118", true);
    // PCI 2: the permit validator is never the only executor
    workorders.release(counterWo, List.of(new Assignment(manager, LocalDate.now(), new BigDecimal("4"))));
    workorders.validatePermit(counterWo, "PT-2026-119", true);
    assertThatThrownBy(() -> workorders.start(counterWo)).hasMessage("SOD_MNT_PERMIT");
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    assertThat(workorders.start(wo).get("status")).isEqualTo("IN_PROGRESS");

    // PCI 3: no store self-service; the storekeeper issues against the work order, posted to 615
    UUID part = (UUID) list(workorders.get(wo), "parts").get(0).get("id");
    assertThatThrownBy(() -> workorders.issuePart(part, new BigDecimal("2"))).hasMessage("ACCESS_DENIED");
    users.as(actors.storekeeper(), "STOREKEEPER");
    assertThatThrownBy(() -> workorders.issuePart((UUID) jdbc.queryForObject("SELECT id FROM maintenance.wo_part "
        + "WHERE workorder_id = ? LIMIT 1", UUID.class, wo), new BigDecimal("50"))).hasMessage("MNT_PART_SHORTAGE");
    workorders.issuePart(part, new BigDecimal("2"));
    assertThat(books(site.company(), "615")).isEqualByComparingTo("4000");
    // SCE-032: below the reorder point (8 < 9) a purchase requisition is proposed
    assertThat(jdbc.queryForObject("SELECT count(*) FROM purchasing.requisition r JOIN purchasing.requisition_line l "
        + "ON l.requisition_id = r.id WHERE l.item_id = ?", Long.class, blade)).isEqualTo(1);

    // PCI 4: actual hours, report and parts before submission; valuation frozen
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    assertThatThrownBy(() -> workorders.submit(wo, "Graissage fait, tension de lame contrôlée", null))
        .hasMessage("MNT_REPORT_INCOMPLETE");
    String both = unique("both");
    users.ensure(both, role("maintenance:acceptance:validate", "maintenance:workorder:*"));
    workorders.recordLabour(wo, tech, LocalDate.now(), new BigDecimal("1.5"));
    workorders.recordLabour(wo, both, LocalDate.now(), new BigDecimal("0.5"));
    o = workorders.submit(wo, "Graissage des paliers fait, lame remplacée, tension contrôlée", null);
    assertThat(o.get("status")).isEqualTo("SUBMITTED");
    assertThat((BigDecimal) o.get("total_cost")).isEqualByComparingTo("6400");
    assertThatThrownBy(() -> workorders.recordLabour(wo, tech, LocalDate.now(), BigDecimal.ONE))
        .hasMessage("MNT_STATUS_INVALID");

    // PCI 5: acceptance by production, never by an executor
    users.as(both);
    assertThatThrownBy(() -> workorders.accept(wo, true, true, "ok")).hasMessage("SOD_MNT_ACCEPTANCE");
    users.as(unique("chef-atelier"), "PRODUCTION_LEAD");
    o = workorders.accept(wo, true, true, "Essai à vide puis en charge conformes, consignation levée");
    assertThat(o.get("status")).isEqualTo("ACCEPTED");
    // PCI 6: closing by the GMAO administrator, not by an executor
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    assertThatThrownBy(() -> workorders.close(wo)).hasMessage("ACCESS_DENIED");
    users.as(unique("ku-mnt"), "KEY_USER_MAINTENANCE");
    assertThat(workorders.close(wo).get("status")).isEqualTo("CLOSED");

    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    assertThat(queries.costs(site.company(), null, null)).anySatisfy(c -> assertThat((BigDecimal) c.get("total"))
        .isEqualByComparingTo("6400"));
    users.as(manager, "MAINTENANCE_MANAGER");
    assertThat((BigDecimal) queries.kpis(site.company(), null, null).get("preventive_on_time_pct"))
        .isEqualByComparingTo("50");
    // the load of open work orders only (the closed one is no longer planned)
    assertThat(queries.planning(site.company(), null, null)).extracting(p -> p.get("technician"))
        .containsExactly(manager);
  }

  @Test
  @Requirement({"SCE-031", "MAI-114", "MAI-119", "MAI-121", "EXT-0283", "EXT-0284", "EXT-0285", "EXT-0295",
      "EXT-0296", "EXT-0297", "EXT-0301", "EXT-0302", "EXT-0303", "EXT-0304", "EXT-0305", "EXT-0306", "EXT-0307",
      "EXT-0308", "EXT-0309", "EXT-0310", "EXT-0311", "EXT-0312"})
  void correctiveRequestBecomesAWorkOrderWithContractorServicesAndFeedsMttrAndMtbf() {
    newSite("5000000", "1000000");
    users.as(unique("ku-mnt"), "KEY_USER_MAINTENANCE");
    UUID compressor = node("COMP-FROID", null, "EQUIPMENT", "B");
    UUID supplier = supplier(site.company(), "Froid industriel");

    // PCI 0: qualified request with criticality; the equipment is down
    String lead = unique("lead");
    users.as(lead, "PRODUCTION_LEAD");
    assertThatThrownBy(() -> workorders.request(site.company(), compressor, "En panne", "STOP", true))
        .hasMessage("MNT_REQUEST_DESCRIPTION_REQUIRED");
    UUID di = workorders.request(site.company(), compressor, "Compresseur à l’arrêt, alarme haute pression", "STOP",
        true);
    assertThat(equipment.equipment(compressor).get("status")).isEqualTo("DOWN");
    assertThatThrownBy(() -> workorders.convert(di, null)).hasMessage("ACCESS_DENIED");
    // PCI 0: the requester does not turn his own request into a work order
    String manager = unique("resp-mnt");
    users.as(manager, "MAINTENANCE_MANAGER");
    UUID own = workorders.request(site.company(), compressor, "Bruit anormal du ventilateur du condenseur", "DEGRADED",
        false);
    assertThatThrownBy(() -> workorders.convert(own, null)).hasMessage("SOD_MNT_REQUEST_TO_WORKORDER");
    UUID wo = workorders.convert(di, LocalDate.now());
    String tech = unique("tech");
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    // PCI 1: diagnosis with the equipment history
    Map<String, Object> o = workorders.diagnose(wo, "Pressostat HP défectueux, fuite sur la vanne de détente");
    assertThat(o).containsKey("history");
    users.as(manager, "MAINTENANCE_MANAGER");
    workorders.release(wo, List.of(new Assignment(tech, LocalDate.now(), new BigDecimal("3"))));
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    workorders.start(wo);
    // PCI 1: above the commitment threshold the service needs an approved purchase requisition
    assertThatThrownBy(() -> workorders.addExternal(wo, supplier, "Remplacement vanne de détente par le frigoriste",
        new BigDecimal("800000"), null)).hasMessage("MNT_SUBCONTRACT_THRESHOLD");
    UUID da = approvedRequisition(site.company(), requisition(service(), "1", null, "800000"));
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    workorders.addExternal(wo, supplier, "Remplacement vanne de détente par le frigoriste", new BigDecimal("800000"),
        da);
    o = workorders.addExternal(wo, supplier, "Recharge de fluide frigorigène", new BigDecimal("50000"), null);
    List<Map<String, Object>> ext = list(o, "externals");
    assertThat(ext.get(0).get("requisition_number")).isNotNull();
    assertThat(ext.get(1).get("requisition_id")).isNull();
    // PCI 4: contractor report validated by maintenance management, never by whoever entered it
    workorders.reportExternal((UUID) ext.get(0).get("id"), "Vanne remplacée, essais d’étanchéité conformes");
    assertThatThrownBy(() -> workorders.validateExternal((UUID) ext.get(0).get("id"))).hasMessage("ACCESS_DENIED");
    // the role-level rule SOD_MNT_4 forbids holding both duties; disabled only to provision the account, the
    // execution rule must still refuse
    String both = unique("both");
    jdbc.update("UPDATE platform.sod_rule SET active = FALSE WHERE code = 'SOD_MNT_4'");
    try {
      users.as(both, role("maintenance:contractorreport:*", "maintenance:workorder:read"));
    } finally {
      jdbc.update("UPDATE platform.sod_rule SET active = TRUE WHERE code = 'SOD_MNT_4'");
    }
    workorders.reportExternal((UUID) ext.get(1).get("id"), "Recharge de 12 kg de R404A, pression nominale");
    assertThatThrownBy(() -> workorders.validateExternal((UUID) ext.get(1).get("id")))
        .hasMessage("SOD_MNT_CONTRACTOR_REPORT");
    users.as(manager, "MAINTENANCE_MANAGER");
    workorders.validateExternal((UUID) ext.get(0).get("id"));
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    workorders.recordLabour(wo, tech, LocalDate.now(), new BigDecimal("3"));
    o = workorders.submit(wo, "Pressostat remplacé, vanne changée par le prestataire, redémarrage contrôlé", null);
    assertThat((BigDecimal) o.get("total_cost")).isEqualByComparingTo("853600");
    users.as(lead, "PRODUCTION_LEAD");
    workorders.accept(wo, true, true, "Température de la chambre revenue à 2 °C");
    assertThat(equipment.equipment(compressor).get("status")).isEqualTo("ACTIVE");
    // PCI 6: no closing while an external service is not validated
    String ku = unique("ku-mnt");
    users.as(ku, "KEY_USER_MAINTENANCE");
    assertThatThrownBy(() -> workorders.close(wo)).hasMessage("MNT_VALUATION_INCOMPLETE");
    users.as(manager, "MAINTENANCE_MANAGER");
    workorders.validateExternal((UUID) ext.get(1).get("id"));
    users.as(ku, "KEY_USER_MAINTENANCE");
    assertThat(workorders.close(wo).get("status")).isEqualTo("CLOSED");

    // PCI 7: reliability for management control
    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    assertThat(queries.reliability(site.company(), null, null)).filteredOn(r -> r.get("id").equals(compressor))
        .singleElement().satisfies(r -> {
          assertThat(((Number) r.get("failures")).intValue()).isEqualTo(1);
          assertThat(r.get("mttr_hours")).isNotNull();
          assertThat(r.get("mtbf_hours")).isNotNull();
        });
  }

  /** A corrective work order in progress on the equipment (request by production, converted and released). */
  private UUID workOrderInProgress(UUID equipmentId, String manager, String tech) {
    users.as(unique("lead"), "PRODUCTION_LEAD");
    UUID di = workorders.request(site.company(), equipmentId, "Fuite d’huile sur le groupe hydraulique", "DEGRADED",
        false);
    users.as(manager, "MAINTENANCE_MANAGER");
    UUID wo = workorders.convert(di, LocalDate.now());
    workorders.release(wo, List.of(new Assignment(tech, LocalDate.now(), new BigDecimal("2"))));
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    workorders.start(wo);
    return wo;
  }

  @Test
  @Requirement("MAI-122")
  void contractorContractIsValidatedByAnotherUserAndConsumedWithinItsCeilingScopeAndValidity() {
    newSite("5000000", "1000000");
    users.as(unique("ku-mnt"), "KEY_USER_MAINTENANCE");
    UUID press = node("PRESSE", null, "EQUIPMENT", "B");
    UUID other = node("CONVOYEUR", null, "EQUIPMENT", "C");
    UUID contractor = supplier(site.company(), "Hydraulique Services");
    UUID otherSupplier = supplier(site.company(), "Autre prestataire");
    String manager = unique("resp-mnt");
    users.as(manager, "MAINTENANCE_MANAGER");
    String code = unique("CT");
    assertThatThrownBy(() -> contracts.create(site.company(), new ContractCommand(code, contractor, "LEASING",
        "Maintenance des groupes hydrauliques", LocalDate.now().minusDays(1), LocalDate.now().plusDays(20),
        new BigDecimal("100000"), 4, 30, List.of(press)))).hasMessage("MNT_CONTRACT_KIND_UNKNOWN");
    assertThatThrownBy(() -> contracts.create(site.company(), new ContractCommand(code, contractor, "MAINTENANCE",
        "Maintenance des groupes hydrauliques", LocalDate.now(), LocalDate.now().minusDays(1), null, null, null,
        List.of()))).hasMessage("MNT_CONTRACT_INVALID");
    UUID contract = contracts.create(site.company(), new ContractCommand(code, contractor, "MAINTENANCE",
        "Maintenance des groupes hydrauliques", LocalDate.now().minusDays(1), LocalDate.now().plusDays(20),
        new BigDecimal("100000"), 4, 30, List.of(press)));
    UUID scoped = contracts.create(site.company(), new ContractCommand(unique("CT"), contractor, "MAINTENANCE",
        "Maintenance du convoyeur seulement", LocalDate.now().minusDays(1), LocalDate.now().plusDays(200), null, null,
        30, List.of(other)));
    UUID draft = contracts.create(site.company(), new ContractCommand(unique("CT"), contractor, "ON_CALL",
        "Astreinte week-end non encore validée", LocalDate.now().minusDays(1), LocalDate.now().plusDays(200), null, 2,
        30, List.of()));

    // the author does not validate his own contract (SoD), the GMAO key user does
    assertThatThrownBy(() -> contracts.validate(contract)).hasMessage("ACCESS_DENIED");
    String both = unique("both");
    users.as(both, role("maintenance:contract:*"));
    UUID own = contracts.create(site.company(), new ContractCommand(unique("CT"), contractor, "CLEANING",
        "Nettoyage des échangeurs du tunnel", LocalDate.now(), LocalDate.now().plusDays(90), null, null, 15, null));
    assertThatThrownBy(() -> contracts.validate(own)).hasMessage("SOD_MNT_CONTRACT_APPROVAL");
    users.as(unique("ku-mnt"), "KEY_USER_MAINTENANCE");
    Map<String, Object> c = contracts.validate(contract);
    assertThat(c.get("status")).isEqualTo("ACTIVE");
    assertThat(c.get("state")).isEqualTo("EXPIRING");
    contracts.validate(scoped);

    // consumption by the work orders: in force, same supplier, covered equipment, within the ceiling
    String tech = unique("tech");
    UUID wo = workOrderInProgress(press, manager, tech);
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    assertThatThrownBy(() -> workorders.addExternal(wo, contractor, "Remplacement du joint de vérin", new BigDecimal(
        "10000"), null, draft)).hasMessage("MNT_CONTRACT_NOT_ACTIVE");
    assertThatThrownBy(() -> workorders.addExternal(wo, otherSupplier, "Remplacement du joint de vérin",
        new BigDecimal("10000"), null, contract)).hasMessage("MNT_CONTRACT_SUPPLIER_MISMATCH");
    assertThatThrownBy(() -> workorders.addExternal(wo, contractor, "Remplacement du joint de vérin", new BigDecimal(
        "10000"), null, scoped)).hasMessage("MNT_CONTRACT_EQUIPMENT_NOT_COVERED");
    Map<String, Object> o = workorders.addExternal(wo, contractor, "Remplacement du joint de vérin",
        new BigDecimal("60000"), null, contract);
    assertThat(list(o, "externals").get(0).get("contract_id")).isEqualTo(contract);
    assertThatThrownBy(() -> workorders.addExternal(wo, contractor, "Révision complète de la centrale",
        new BigDecimal("50000"), null, contract)).hasMessage("MNT_CONTRACT_CEILING");
    workorders.reportExternal((UUID) list(o, "externals").get(0).get("id"), "Joint remplacé, essais en pression OK");

    users.as(manager, "MAINTENANCE_MANAGER");
    c = contracts.get(contract);
    assertThat((BigDecimal) c.get("consumed")).isEqualByComparingTo("60000");
    assertThat((BigDecimal) c.get("remaining")).isEqualByComparingTo("40000");
    assertThat(list(c, "services")).singleElement().satisfies(x -> assertThat(x.get("late")).isEqualTo(false));
    assertThat(list(c, "equipment")).singleElement().satisfies(x -> assertThat(x.get("id")).isEqualTo(press));
    assertThat(contracts.list(site.company(), "ACTIVE", contractor, 0, 10).totalElements()).isEqualTo(2);

    // expiry notice once at the notice period
    contracts.notifyExpiring();
    assertThat(jdbc.queryForObject("SELECT expiry_notified_at IS NOT NULL FROM maintenance.contract WHERE id = ?",
        Boolean.class, contract)).isTrue();
    assertThat(jdbc.queryForObject("SELECT expiry_notified_at IS NULL FROM maintenance.contract WHERE id = ?",
        Boolean.class, scoped)).isTrue();

    // termination with a reason; a terminated contract is no longer consumed
    assertThatThrownBy(() -> contracts.terminate(contract, "fin")).hasMessage("MNT_REASON_REQUIRED");
    assertThat(contracts.terminate(contract, "Résiliation pour non-respect des délais d’intervention")
        .get("status")).isEqualTo("TERMINATED");
    users.as(tech, "MAINTENANCE_TECHNICIAN");
    assertThatThrownBy(() -> workorders.addExternal(wo, contractor, "Contrôle des flexibles", new BigDecimal("1000"),
        null, contract)).hasMessage("MNT_CONTRACT_NOT_ACTIVE");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM platform.audit_log WHERE entity_type = 'Contract' AND "
        + "entity_id = ?", Integer.class, code)).isGreaterThanOrEqualTo(3);
  }

  @Test
  @Requirement("MAI-123")
  void plannedStopIsApprovedByProductionAndTheRegisterMergesPlannedAndUnplannedStops() {
    newSite("5000000", "1000000");
    users.as(unique("ku-mnt"), "KEY_USER_MAINTENANCE");
    UUID tunnel = node("TUNNEL", null, "EQUIPMENT", "A");
    String manager = unique("resp-mnt");
    users.as(manager, "MAINTENANCE_MANAGER");
    OffsetDateTime start = OffsetDateTime.now().plusDays(1).withHour(6).withMinute(0);
    assertThatThrownBy(() -> stops.plan(site.company(), new StopCommand(tunnel, "HOLIDAY", "Dégivrage et révision du "
        + "tunnel", start, start.plusHours(8), null))).hasMessage("MNT_STOP_CAUSE_UNKNOWN");
    assertThatThrownBy(() -> stops.plan(site.company(), new StopCommand(tunnel, "PREVENTIVE", "Dégivrage et révision "
        + "du tunnel", start, start.minusHours(1), null))).hasMessage("MNT_STOP_INVALID");
    UUID stop = stops.plan(site.company(), new StopCommand(tunnel, "PREVENTIVE", "Dégivrage et révision du tunnel",
        start, start.plusHours(8), null));
    // no two stops of the same equipment over the same period
    assertThatThrownBy(() -> stops.plan(site.company(), new StopCommand(tunnel, "CLEANING", "Nettoyage approfondi du "
        + "tunnel", start.plusHours(4), start.plusHours(10), null))).hasMessage("MNT_STOP_OVERLAP");
    // not started before the approval by production; the requester cannot approve
    assertThatThrownBy(() -> stops.start(stop)).hasMessage("MNT_STOP_NOT_APPROVED");
    assertThatThrownBy(() -> stops.approve(stop)).hasMessage("ACCESS_DENIED");
    users.as(unique("both"), role("maintenance:stop:*", "maintenance:equipment:read"));
    UUID own = stops.plan(site.company(), new StopCommand(tunnel, "CLEANING", "Nettoyage approfondi du tunnel",
        start.plusDays(3), start.plusDays(3).plusHours(4), null));
    assertThatThrownBy(() -> stops.approve(own)).hasMessage("SOD_MNT_STOP_APPROVAL");
    String lead = unique("lead");
    users.as(lead, "PRODUCTION_LEAD");
    assertThat(stops.approve(stop).get("status")).isEqualTo("APPROVED");

    users.as(manager, "MAINTENANCE_MANAGER");
    assertThat(stops.start(stop).get("equipment_status")).isEqualTo("DOWN");
    // a breakdown during the stop: the equipment stays down at the end of the planned stop
    users.as(lead, "PRODUCTION_LEAD");
    UUID di = workorders.request(site.company(), tunnel, "Ventilateur de l’évaporateur bloqué au redémarrage",
        "STOP", true);
    users.as(manager, "MAINTENANCE_MANAGER");
    workorders.convert(di, LocalDate.now());
    Map<String, Object> ended = stops.end(stop, "Révision terminée");
    assertThat(ended.get("status")).isEqualTo("ENDED");
    assertThat(ended.get("equipment_status")).isEqualTo("DOWN");
    assertThatThrownBy(() -> stops.cancel(own, "court")).hasMessage("MNT_REASON_REQUIRED");
    assertThat(stops.cancel(own, "Nettoyage reporté à la semaine suivante").get("status")).isEqualTo("CANCELLED");

    users.as(unique("cdg"), "PRODUCTION_LEAD");
    Map<String, Object> reg = stops.register(site.company(), LocalDate.now().minusDays(1), LocalDate.now().plusDays(1));
    List<Map<String, Object>> rows = list(reg, "stops");
    assertThat(rows).extracting(r -> r.get("kind")).containsExactlyInAnyOrder("PLANNED", "UNPLANNED");
    assertThat(rows).extracting(r -> r.get("cause")).containsExactlyInAnyOrder("PREVENTIVE", "BREAKDOWN");
    assertThat(stops.list(site.company(), null, 0, 10).totalElements()).isEqualTo(2);
    assertThat(stops.list(site.company(), "CANCELLED", 0, 10).totalElements()).isEqualTo(1);
  }
}
