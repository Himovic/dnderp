package dz.dnd.erp.quality;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.inventory.InventoryIntegrationTest;
import dz.dnd.erp.quality.internal.CapaService;
import dz.dnd.erp.quality.internal.HaccpService;
import dz.dnd.erp.quality.internal.InspectionService;
import dz.dnd.erp.quality.internal.InspectionService.Characteristic;
import dz.dnd.erp.quality.internal.InspectionService.Result;
import dz.dnd.erp.quality.internal.NonConformityService;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class QualityIT extends InventoryIntegrationTest {

  @Autowired
  InspectionService inspections;
  @Autowired
  NonConformityService ncs;
  @Autowired
  CapaService capas;
  @Autowired
  HaccpService haccp;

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

  private UUID receiptLine(UUID lot) {
    return jdbc.queryForObject("SELECT CAST(source_id AS UUID) FROM inventory.movement WHERE lot_id = ? AND "
        + "movement_type = 'RECEIPT'", UUID.class, lot);
  }

  /** Active receipt control plan for the carcass: core temperature (instrument) and pH (instrument + reagent). */
  private UUID receiptPlan(UUID carcass, UUID thermometer) {
    users.as(unique("ku-qa"), "KEY_USER_QUALITY");
    UUID plan = inspections.createPlan(site.company(), unique("PC"), "Réception carcasses", carcass, "RECEIPT", 2,
        List.of(new Characteristic("Température à cœur", "MEASURE", "°C", new BigDecimal("-1"), new BigDecimal("4"),
            "Sonde", true, false, true),
            new Characteristic("pH", "MEASURE", null, new BigDecimal("5.4"), new BigDecimal("6.2"), "pH-mètre", true,
                true, true),
            new Characteristic("Aspect et odeur", "ATTRIBUTE", null, null, null, "Visuel", false, false, false)));
    assertThatThrownBy(() -> inspections.validatePlan(plan)).hasMessage("SOD_QUA_PLAN_APPROVAL");
    users.as(unique("rq"), "QUALITY_MANAGER");
    inspections.validatePlan(plan);
    return plan;
  }

  @Test
  @Requirement({"SCE-027", "QUA-098", "QUA-101", "QUA-102", "QUA-107", "EXT-0226", "EXT-0227", "EXT-0228", "EXT-0229",
      "EXT-0230", "EXT-0231", "EXT-0232", "EXT-0233", "EXT-0234", "EXT-0235", "EXT-0236", "EXT-0237"})
  void receiptInspectionFollowsThePlanWithCalibratedInstrumentsAndGatesTheRelease() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    users.as(unique("ku-qa"), "KEY_USER_QUALITY");
    UUID thermo = inspections.addInstrument(site.company(), unique("SONDE"), "Sonde de température", LocalDate.now(),
        365);
    UUID oldMeter = inspections.addInstrument(site.company(), unique("PH"), "pH-mètre", LocalDate.now().minusYears(2),
        365);
    UUID plan = receiptPlan(carcass, thermo);
    String lotNumber = unique("RC");
    UUID lot = receiveCarcasses(carcass, supplier(site.company(), "Abattoir"), lotNumber, 2, "560",
        LocalDate.now().plusDays(8), false);

    // an inspection lot is opened automatically for the received lot
    UUID insp = jdbc.queryForObject("SELECT id FROM quality.inspection WHERE lot_id = ?", UUID.class, lot);
    assertThat(jdbc.queryForObject("SELECT plan_id FROM quality.inspection WHERE id = ?", UUID.class, insp))
        .isEqualTo(plan);

    // PCI 2: the receipt cannot be accepted while the inspection is not accepted
    users.as(actors.quality());
    assertThatThrownBy(() -> receipts.qualityDecision(receiptLine(lot), true, null))
        .hasMessage("QUA_INSPECTION_NOT_ACCEPTED");

    // PCI 0: sampling by quality, never by the storekeeper
    users.as(actors.storekeeper());
    assertThatThrownBy(() -> inspections.sample(insp)).hasMessage("ACCESS_DENIED");
    String tech = unique("tech");
    users.as(tech, "QUALITY_TECHNICIAN");
    inspections.sample(insp);
    Map<String, Object> i = inspections.inspection(insp);
    UUID temp = (UUID) list(i, "characteristics").get(0).get("id");
    UUID ph = (UUID) list(i, "characteristics").get(1).get("id");
    UUID aspect = (UUID) list(i, "characteristics").get(2).get("id");
    // PCI 0: calibrated instruments and traced reagents
    assertThatThrownBy(() -> inspections.record(insp, List.of(new Result(ph, new BigDecimal("5.8"), null, oldMeter,
        "R-1")))).hasMessage("QUA_INSTRUMENT_CALIBRATION_OVERDUE");
    assertThatThrownBy(() -> inspections.record(insp, List.of(new Result(ph, new BigDecimal("5.8"), null, thermo,
        null)))).hasMessage("QUA_REAGENT_REQUIRED");
    i = inspections.record(insp, List.of(new Result(temp, new BigDecimal("6.5"), null, thermo, null),
        new Result(ph, new BigDecimal("5.8"), null, thermo, "TAMPON-24-118"),
        new Result(aspect, null, true, null, null)));
    // PCI 1: conformity computed against the validated tolerances
    assertThat(i.get("status")).isEqualTo("MEASURED");
    assertThat(i.get("conform")).isEqualTo(false);
    String rq = unique("rq");
    users.as(rq, "QUALITY_MANAGER");
    assertThatThrownBy(() -> inspections.decide(insp, true, "ok")).hasMessage("QUA_RESULTS_OUT_OF_TOLERANCE");
    // PCI 1: the analyst cannot grant a derogation (no right, and SoD when holding both duties)
    users.as(tech, "QUALITY_TECHNICIAN");
    assertThatThrownBy(() -> inspections.derogate(insp, "Écart de 2 °C mesuré juste après déchargement"))
        .hasMessage("ACCESS_DENIED");
    // the role-level rule SOD_Q2R_1 forbids holding both duties; disabled only to provision the account, the
    // execution rule must still refuse
    String both = unique("both");
    jdbc.update("UPDATE platform.sod_rule SET active = FALSE WHERE code = 'SOD_Q2R_1'");
    try {
      users.as(both, role("quality:result:create", "quality:derogation:validate", "quality:*:read",
          "quality:sample:create", "quality:inspection:create"));
    } finally {
      jdbc.update("UPDATE platform.sod_rule SET active = TRUE WHERE code = 'SOD_Q2R_1'");
    }
    UUID insp2 = inspections.createInspection(lot, plan);
    inspections.sample(insp2);
    inspections.record(insp2, List.of(new Result(temp, new BigDecimal("6.5"), null, thermo, null),
        new Result(ph, new BigDecimal("5.8"), null, thermo, "TAMPON-24-118"),
        new Result(aspect, null, true, null, null)));
    assertThatThrownBy(() -> inspections.derogate(insp2, "Écart de 2 °C mesuré juste après déchargement"))
        .hasMessage("SOD_Q2R_DEROGATION");
    users.as(rq, "QUALITY_MANAGER");
    assertThat(inspections.derogate(insp, "Écart de 2 °C mesuré juste après déchargement, recontrôle conforme à "
        + "4 h").get("status")).isEqualTo("DEROGATION");
    inspections.derogate(insp2, "Second contrôle identique, même dérogation documentée par l’AQ");

    // the lot can now be accepted at receipt (PCI 2) and is released
    users.as(actors.quality());
    receipts.qualityDecision(receiptLine(lot), true, null);
    assertThat(stock.lot(lot).orElseThrow().status()).isEqualTo("AVAILABLE");
  }

  @Test
  @Requirement("QUA-099")
  void productionControlPlanInspectsEveryOutputLotAndGatesItsRelease() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    users.as(unique("ku-qa"), "KEY_USER_QUALITY");
    UUID thermo = inspections.addInstrument(site.company(), unique("SONDE"), "Sonde", LocalDate.now(), 365);
    UUID plan = inspections.createPlan(site.company(), unique("PP"), "Contrôle sortie découpe", carcass, "PRODUCTION",
        1, List.of(new Characteristic("Température produit", "MEASURE", "°C", new BigDecimal("0"), new BigDecimal("4"),
            "Sonde", true, false, true)));
    // the plan is not applied before its validation by another user
    String draftLot = unique("OF");
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    UUID notInspected = productionOutput(carcass, draftLot);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM quality.inspection WHERE lot_id = ?", Integer.class,
        notInspected)).isZero();
    users.as(unique("rq"), "QUALITY_MANAGER");
    assertThat(inspections.validatePlan(plan).get("status")).isEqualTo("ACTIVE");

    // a production output opens an inspection lot; a purchase receipt of the same item does not (receipt plans only)
    users.as(unique("ku-stock"), "KEY_USER_INVENTORY");
    UUID lot = productionOutput(carcass, unique("OF"));
    UUID insp = jdbc.queryForObject("SELECT id FROM quality.inspection WHERE lot_id = ?", UUID.class, lot);
    assertThat(jdbc.queryForObject("SELECT origin FROM quality.inspection WHERE id = ?", String.class, insp))
        .isEqualTo("PRODUCTION");
    UUID bought = receiveCarcasses(carcass, supplier(site.company(), "Abattoir"), unique("RC"), 1, "280",
        LocalDate.now().plusDays(8), false);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM quality.inspection WHERE lot_id = ?", Integer.class, bought))
        .isZero();

    // the output lot cannot be released while its inspection is not accepted
    users.as(unique("q1"), "KEY_USER_QUALITY");
    lots.release(lot, "Premier visa");
    users.as(unique("q2"), "QUALITY_MANAGER");
    assertThatThrownBy(() -> lots.release(lot, "Second visa")).hasMessage("QUA_INSPECTION_NOT_ACCEPTED");

    String tech = unique("tech");
    users.as(tech, "QUALITY_TECHNICIAN");
    inspections.sample(insp);
    UUID temp = (UUID) list(inspections.inspection(insp), "characteristics").get(0).get("id");
    assertThat(inspections.record(insp, List.of(new Result(temp, new BigDecimal("2.1"), null, thermo, null)))
        .get("conform")).isEqualTo(true);
    users.as(unique("rq"), "QUALITY_MANAGER");
    assertThat(inspections.decide(insp, true, "Conforme").get("status")).isEqualTo("ACCEPTED");
    assertThat(lots.release(lot, "Second visa")).isEqualTo("AVAILABLE");
  }

  private UUID productionOutput(UUID item, String lotNumber) {
    return stock.receive(new dz.dnd.erp.inventory.StockService.Receipt(site.company(), item, lotNumber,
        LocalDate.now().plusDays(6), LocalDate.now(), site.loc("QUAR-01"), BigDecimal.ONE, new BigDecimal("280"),
        BigDecimal.ZERO, "31", "QUARANTINE", "PRODUCTION", "OF-TEST", null, "ProductionOrder", unique("of")));
  }

  @Test
  @Requirement({"SCE-028", "D05", "QUA-103", "QUA-104", "QUA-105", "QUA-109", "EXT-0238", "EXT-0239", "EXT-0240",
      "EXT-0241", "EXT-0242", "EXT-0243", "EXT-0244", "EXT-0245", "EXT-0246", "EXT-0250", "EXT-0251", "EXT-0252"})
  void nonConformityIsolatesTheLotItsFateIsDecidedByAnotherUserAndTheCapaIsCheckedForEffectiveness() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID lot = receiveCarcasses(carcass, supplier(site.company(), "Abattoir"), unique("NC"), 2, "560",
        LocalDate.now().plusDays(8), true);
    String tech = unique("tech");
    users.as(tech, "QUALITY_TECHNICIAN");
    UUID nc = ncs.declare(site.company(), "INTERNAL", null, lot, "Odeur anormale à l’ouverture de la chambre",
        "Constat lors de la tournée d’hygiène", "MAJOR");
    // PCI 3: automatic blocking and isolation in the NC zone
    assertThat(stock.lot(lot).orElseThrow().status()).isEqualTo("NC");
    assertThat(qty(lot, site.loc("NC-01"))).isEqualByComparingTo("2");
    // PCI 3: the declarer does not decide the fate of the lot
    String bothQa = unique("bothqa");
    users.as(bothQa, role("quality:nonconformity:*"));
    UUID nc2 = ncs.declare(site.company(), "INTERNAL", null, null, "Étiquetage illisible sur palette",
        "Constat interne", "MINOR");
    assertThatThrownBy(() -> ncs.decide(nc2, "USE_AS_IS", "Réétiquetage simple")).hasMessage(
        "SOD_Q2R_ISOLATION_DECISION");
    String rq = unique("rq");
    users.as(rq, "QUALITY_MANAGER");
    Map<String, Object> decided = ncs.decide(nc, "DOWNGRADE", "Déclassement en transformation (haché cuit)");
    assertThat(decided.get("status")).isEqualTo("DECIDED");
    assertThat(stock.lot(lot).orElseThrow().status()).as("back in quarantine for a normal release")
        .isEqualTo("QUARANTINE");
    assertThatThrownBy(() -> ncs.close(nc)).hasMessage("QUA_NC_CAPA_REQUIRED");

    // PCI 5: structured analysis and plan validated by another user than the owner (who holds both duties here)
    String owner = unique("owner");
    users.as(owner, role("quality:capa:*"));
    users.as(rq, "QUALITY_MANAGER");
    UUID capa = capas.create(site.company(), "CORRECTIVE", nc, null, "Maîtrise de la température de la chambre 1",
        owner);
    users.as(owner);
    assertThatThrownBy(() -> capas.analyse(capa, null, "Porte mal fermée", List.of()))
        .hasMessage("QUA_CAPA_METHOD_REQUIRED");
    Map<String, Object> c = capas.analyse(capa, "FIVE_WHY", "Joint de porte usé : la porte ne se referme pas "
        + "automatiquement", List.of(new CapaService.Action("Remplacer le joint de porte", owner,
            LocalDate.now().plusDays(7)), new CapaService.Action("Ajouter une alarme porte ouverte", owner,
            LocalDate.now().plusDays(14))));
    assertThatThrownBy(() -> capas.validatePlan(capa)).hasMessage("SOD_Q2R_CAPA_PLAN");
    users.as(rq, "QUALITY_MANAGER");
    capas.validatePlan(capa);
    users.as(owner);
    for (Map<String, Object> a : list(c, "actions")) {
      c = capas.completeAction((UUID) a.get("id"), "Bon de travail exécuté et photo jointe");
    }
    assertThat(c.get("status")).isEqualTo("IMPLEMENTED");
    // PCI 6: effectiveness checked after N + 3 months only, by quality, never by the owner
    users.as(rq, "QUALITY_MANAGER");
    assertThatThrownBy(() -> capas.checkEffectiveness(capa, true, "Aucune récidive constatée"))
        .hasMessage("QUA_CAPA_EFFECTIVENESS_TOO_EARLY");
    jdbc.update("UPDATE quality.capa SET effectiveness_due = current_date - 1 WHERE id = ?", capa);
    users.as(owner);
    assertThatThrownBy(() -> capas.checkEffectiveness(capa, true, "Aucune récidive constatée"))
        .hasMessage("SOD_Q2R_CAPA_EFFECTIVENESS");
    users.as(rq, "QUALITY_MANAGER");
    assertThat(capas.checkEffectiveness(capa, true, "Aucune récidive sur 3 mois de relevés").get("status"))
        .isEqualTo("CLOSED");
    assertThat(ncs.close(nc).get("status")).isEqualTo("CLOSED");
  }

  @Test
  @Requirement({"QUA-103", "EXT-0241", "EXT-0242"})
  void scrapIsValidatedByManagementControlThenByTheDirectionAboveTheThresholdAndPosted() {
    newSite("5000000", "1000000");
    UUID carcass = carcass(site.company());
    UUID lot = receiveCarcasses(carcass, supplier(site.company(), "Abattoir"), unique("SC"), 2, "560",
        LocalDate.now().plusDays(8), true);
    BigDecimal before = books(site.company(), "31");
    users.as(unique("tech"), "QUALITY_TECHNICIAN");
    UUID nc = ncs.declare(site.company(), "INTERNAL", null, lot, "Contamination par corps étranger",
        "Morceaux de plastique", "CRITICAL");
    users.as(unique("rq"), "QUALITY_MANAGER");
    Map<String, Object> d = ncs.decide(nc, "SCRAP", "Destruction obligatoire (risque sanitaire)");
    assertThat(d.get("status")).isEqualTo("FINANCE_PENDING");
    assertThat((BigDecimal) d.get("value_estimate")).isEqualByComparingTo("5600");
    // the quality manager cannot validate the financial impact
    assertThatThrownBy(() -> ncs.validateFinance(nc, "PROD", "ok")).hasMessage("ACCESS_DENIED");
    // above the (company) threshold the Direction must approve
    threshold(site.company(), "QUA_NC_SCRAP_EXECUTIVE", "1000");
    users.as(unique("cdg"), "MANAGEMENT_CONTROLLER");
    assertThat(ncs.validateFinance(nc, "PROD", "Impact validé").get("status")).isEqualTo("EXECUTIVE_PENDING");
    assertThat(stock.lot(lot).orElseThrow().status()).isEqualTo("NC");
    assertThatThrownBy(() -> ncs.validateExecutive(nc, "ok")).hasMessage("ACCESS_DENIED");
    users.as(unique("dg"), "EXECUTIVE");
    Map<String, Object> done = ncs.validateExecutive(nc, "Destruction autorisée");
    assertThat((BigDecimal) done.get("scrap_value")).isEqualByComparingTo("5600");
    assertThat(qty(lot, site.loc("NC-01"))).isEqualByComparingTo("0");
    assertThat(books(site.company(), "31")).isEqualByComparingTo(before.subtract(new BigDecimal("5600")));
  }

  @Test
  @Requirement({"SCE-029", "QUA-106", "EXT-0247", "EXT-0248", "EXT-0249", "EXT-0256", "EXT-0257", "EXT-0258"})
  void auditFindingsGetCorrectiveActionsAndTheAuditClosesWithEvidenceOnly() {
    newSite("5000000", "1000000");
    String rq = unique("rq");
    users.as(rq, "QUALITY_MANAGER");
    UUID audit = capas.planAudit(site.company(), "HACCP", "Chambres froides et quai d’expédition", null,
        LocalDate.now(), rq);
    String owner = unique("chef-cf");
    Map<String, Object> a = capas.addFinding(audit, "MAJOR", "PRP 7.2", "Relevés de température non signés sur 3 jours",
        owner);
    capas.addFinding(audit, "OBSERVATION", null, "Affichage des consignes à rafraîchir", null);
    UUID capa = (UUID) list(a, "findings").get(0).get("capa_id");
    assertThat(capa).isNotNull();
    capas.report(audit, "Audit HACCP du site : 1 écart majeur, 1 observation, plan d’actions en cours.");
    assertThatThrownBy(() -> capas.closeAudit(audit)).hasMessage("QUA_AUDIT_EVIDENCE_REQUIRED");
    capas.attachEvidence(audit, "Feuille de présence", "presence.pdf", "application/pdf",
        "%PDF-1.4 evidence".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> capas.closeAudit(audit)).hasMessage("QUA_AUDIT_OPEN_FINDINGS");
    users.as(owner, "QUALITY_TECHNICIAN");
    capas.analyse(capa, "ISHIKAWA", "Méthode : la signature n’est pas exigée par le formulaire papier actuel",
        List.of(new CapaService.Action("Saisie des relevés dans l’ERP avec signature électronique", owner, null)));
    users.as(rq, "QUALITY_MANAGER");
    capas.validatePlan(capa);
    assertThat(capas.closeAudit(audit).get("status")).isEqualTo("CLOSED");

    // quality documents: approval by another user, previous version obsolete
    users.as(unique("ku-qa"), "KEY_USER_QUALITY");
    UUID v1 = haccp.createDocument(site.company(), "PRO-HYG-01", "Procédure de nettoyage", "PROCEDURE", 12,
        "nettoyage.pdf", "application/pdf", "%PDF v1".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> haccp.approveDocument(v1)).hasMessage("ACCESS_DENIED");
    users.as(rq, "QUALITY_MANAGER");
    haccp.approveDocument(v1);
    UUID v2 = haccp.createDocument(site.company(), "PRO-HYG-01", "Procédure de nettoyage", "PROCEDURE", 12,
        "nettoyage.pdf", "application/pdf", "%PDF v2".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> haccp.approveDocument(v2)).hasMessage("SOD_QUA_DOCUMENT_APPROVAL");
    users.as(unique("rq2"), "QUALITY_MANAGER");
    haccp.approveDocument(v2);
    assertThat(haccp.documents(site.company())).filteredOn(d -> d.get("id").equals(v1))
        .extracting(d -> d.get("status")).containsExactly("OBSOLETE");
  }

  @Test
  @Requirement({"QUA-108", "EXT-0253", "EXT-0254", "EXT-0255", "EXT-0259", "EXT-0260", "EXT-0261", "EXT-0262",
      "EXT-0263", "EXT-0264", "EXT-0265", "EXT-0266", "EXT-0267"})
  void haccpDeviationOpensANonConformityAndRecordsAreVerifiedByQuality() {
    newSite("5000000", "1000000");
    users.as(unique("ku-qa"), "KEY_USER_QUALITY");
    UUID ccp = haccp.createCcp(site.company(), new HaccpService.CcpCommand(unique("CCP"), "Cuisson du haché",
        "Survie de Listeria / E. coli", "Température à cœur", "°C", new BigDecimal("72"), null, 60, null,
        "Prolonger la cuisson et recontrôler ; isoler le lot si non atteint"));
    users.as(unique("op"), "PRODUCTION_LEAD");
    assertThatThrownBy(() -> haccp.record(ccp, new BigDecimal("75"), null, null, null)).hasMessage(
        "QUA_STATUS_INVALID");
    users.as(unique("rq"), "QUALITY_MANAGER");
    haccp.validateCcp(ccp);
    String op = unique("op");
    users.as(op, role("quality:haccp:create", "quality:haccp:validate", "quality:haccp:read"));
    Map<String, Object> ok = haccp.record(ccp, new BigDecimal("75.2"), null, "L-1", null);
    assertThat(ok.get("within_limits")).isEqualTo(true);
    assertThatThrownBy(() -> haccp.record(ccp, new BigDecimal("68"), null, "L-2", null))
        .hasMessage("QUA_CORRECTIVE_ACTION_REQUIRED");
    Map<String, Object> ko = haccp.record(ccp, new BigDecimal("68"), null, "L-2",
        "Cuisson prolongée de 4 minutes puis 74 °C");
    assertThat(ko.get("within_limits")).isEqualTo(false);
    UUID nc = (UUID) ko.get("nonconformity_id");
    assertThat(jdbc.queryForObject("SELECT source FROM quality.nonconformity WHERE id = ?", String.class, nc))
        .isEqualTo("HACCP");
    // verification by quality, never by the operator
    users.as(op);
    assertThatThrownBy(() -> haccp.verify(List.of((UUID) ok.get("id")))).hasMessage("SOD_HACCP_VERIFICATION");
    users.as(unique("rq"), "QUALITY_MANAGER");
    assertThat(haccp.verify(List.of((UUID) ok.get("id"), (UUID) ko.get("id")))).isEqualTo(2);
    Map<String, Object> k = haccp.kpis(site.company(), null, null);
    assertThat(((Number) k.get("haccp_deviations")).intValue()).isEqualTo(1);
    assertThat(((Number) k.get("haccp_unverified")).intValue()).isZero();
    assertThat(((Number) k.get("nc_declared")).intValue()).isEqualTo(1);
  }
}
