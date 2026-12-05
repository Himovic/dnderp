package dz.dnd.erp.hr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.hr.internal.HrQueries;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class HrIT extends HrIntegrationTest {

  @Autowired
  HrQueries queries;
  @Autowired
  Employees employees;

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

  private static final byte[] PDF = "%PDF-1.4".getBytes(StandardCharsets.UTF_8);

  @Test
  @Requirement({"RH-124", "RH-125", "RH-132", "RH-133", "RH-134", "EXT-0313", "EXT-0314", "EXT-0315", "EXT-0316",
      "EXT-0317", "EXT-0318", "EXT-0319", "EXT-0320", "EXT-0321", "EXT-0322", "EXT-0323", "EXT-0324", "EXT-0343",
      "EXT-0344", "EXT-0345", "EXT-0346", "EXT-0347", "EXT-0348", "EXT-0349", "EXT-0350", "EXT-0351"})
  void hiringWithinThePlanAndGridIntegrationWithACompleteFileAndAnExitWithAccessesRevokedBySecurity() {
    newHrSite(2);
    // PCI 0: hiring within the headcount plan; the requester never decides
    users.as(hr.manager(), "PRODUCTION_LEAD");
    UUID first = org.requestHire(hr.company(), hr.position(), "Samir Haddad", new BigDecimal("50000"), "CDI",
        LocalDate.now().plusDays(15), "Remplacement d’un départ à la retraite en découpe");
    users.as(hr.drh(), "HR_MANAGER");
    UUID second = org.requestHire(hr.company(), hr.position(), "Nadia Ferhat", new BigDecimal("120000"), "CDI",
        LocalDate.now().plusDays(15), "Renfort de l’équipe pour le pic de fin d’année");
    assertThatThrownBy(() -> org.requestHire(hr.company(), hr.position(), "Hors plan", new BigDecimal("50000"),
        "CDI", LocalDate.now(), "Troisième recrutement non budgété au plan")).hasMessage("HR_POSITION_NOT_BUDGETED");
    assertThatThrownBy(() -> org.decideHire(second, true, null, unique("M"))).hasMessage("SOD_HR_HIRING");
    users.as(hr.manager(), "PRODUCTION_LEAD");
    assertThatThrownBy(() -> org.decideHire(first, true, null, unique("M"))).hasMessage("ACCESS_DENIED");
    String drh2 = unique("drh2");
    users.as(drh2, "HR_MANAGER");
    // out of the grid: only with a motivated derogation
    assertThatThrownBy(() -> org.decideHire(second, true, null, unique("M"))).hasMessage("HR_SALARY_OUT_OF_GRID");
    org.decideHire(second, false, "Salaire hors grille non accepté par la direction", null);
    users.as(hr.drh(), "HR_MANAGER");
    Map<String, Object> hired = org.decideHire(first, true, "Candidat retenu", unique("M"));
    UUID employee = (UUID) hired.get("employee_id");
    assertThat(org.employee(employee).get("status")).isEqualTo("DRAFT");

    // PCI 1: complete legal file, validated by another user than the creator of the file
    assertThatThrownBy(() -> org.validateIntegration(employee)).hasMessage("SOD_HR_INTEGRATION");
    users.as(drh2, "HR_MANAGER");
    assertThatThrownBy(() -> org.validateIntegration(employee)).hasMessage("HR_ONBOARDING_INCOMPLETE");
    users.as(hr.hrAdmin(), "KEY_USER_HR");
    for (String doc : new String[] {"DIPLOMA", "MEDICAL_FITNESS", "CNAS_AFFILIATION"}) {
      org.attach(employee, doc, doc, "piece.pdf", "application/pdf", PDF);
    }
    org.completeFile(employee, LocalDate.of(1995, 2, 1), "1095021600123", unique("CNAS"), "00799999000123456789",
        null);
    users.as(drh2, "HR_MANAGER");
    assertThat(org.validateIntegration(employee).get("status")).isEqualTo("ACTIVE");
    // career history
    users.as(hr.hrAdmin(), "KEY_USER_HR");
    assertThatThrownBy(() -> org.changeAssignment(employee, null, new BigDecimal("95000"), null,
        "Promotion chef d’équipe")).hasMessage("HR_SALARY_OUT_OF_GRID");
    Map<String, Object> e = org.changeAssignment(employee, null, new BigDecimal("60000"), null,
        "Augmentation à l’issue de la période d’essai");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> events = (List<Map<String, Object>>) e.get("events");
    assertThat(events).extracting(v -> v.get("kind")).contains("HIRE", "SALARY_CHANGE");

    // PCI 5: final settlement, discharge, accesses revoked by the security administration only
    Map<String, Object> exit = org.startExit(employee, LocalDate.now().plusDays(30), "DISMISSAL", new BigDecimal("6"));
    @SuppressWarnings("unchecked")
    Map<String, Object> stc = (Map<String, Object>) exit.get("exit");
    assertThat((BigDecimal) stc.get("leave_indemnity")).isEqualByComparingTo("12000");
    users.as(hr.drh(), "HR_MANAGER");
    assertThatThrownBy(() -> org.revokeAccess(employee)).hasMessage("ACCESS_DENIED");
    assertThatThrownBy(() -> org.closeExit(employee)).hasMessage("HR_EXIT_INCOMPLETE");
    users.as(unique("secadmin"), "SECURITY_ADMIN");
    org.revokeAccess(employee);
    users.as(hr.hrAdmin(), "KEY_USER_HR");
    org.discharge(employee, true, true, true, true);
    users.as(hr.drh(), "HR_MANAGER");
    assertThat(org.closeExit(employee).get("status")).isEqualTo("EXITED");
  }

  @Test
  @Requirement({"SCE-033", "RH-127", "RH-128", "EXT-0325", "EXT-0326", "EXT-0327", "EXT-0328", "EXT-0329",
      "EXT-0330"})
  void leaveIsRequestedApprovedByTheManagerCountedAndCarriedOver() {
    newHrSite(5);
    String emp = unique("salarie");
    users.ensure(emp, "EMPLOYEE");
    UUID employee = activeEmployee(emp, new BigDecimal("55000"), LocalDate.of(YEAR - 1, 1, 1));
    // year-end closing of the previous year: remaining balance carried over (capped)
    users.as(hr.hrAdmin(), "KEY_USER_HR");
    time.closeYear(hr.company(), YEAR - 1);
    assertThat((BigDecimal) time.balance(employee, YEAR).get("carried")).isEqualByComparingTo("30");
    // request by the employee (self-service), in working days
    users.as(emp);
    LocalDate start = LocalDate.of(YEAR, 3, 1).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
    Map<String, Object> req = time.request(employee, "ANNUAL", start, start.plusDays(4), "Congé familial");
    assertThat((BigDecimal) req.get("days")).isEqualByComparingTo("5");
    assertThatThrownBy(() -> time.request(employee, "ANNUAL", LocalDate.of(YEAR, 4, 1), LocalDate.of(YEAR, 7, 31),
        "Long congé")).hasMessage("HR_LEAVE_BALANCE_INSUFFICIENT");
    assertThatThrownBy(() -> time.decide((UUID) req.get("id"), true, null)).hasMessage("ACCESS_DENIED");
    // approval by the manager of the unit
    users.as(hr.manager(), "PRODUCTION_LEAD");
    assertThat(time.toDecide(hr.company())).extracting(r -> r.get("id")).contains(req.get("id"));
    assertThat(time.decide((UUID) req.get("id"), true, "Accordé").get("status")).isEqualTo("APPROVED");
    assertThat((BigDecimal) time.balance(employee, YEAR).get("taken")).isEqualByComparingTo("5");
    // a manager never approves his own leave
    users.as(hr.hrAdmin(), "KEY_USER_HR");
    UUID bossUnit = org.addOrgUnit(hr.company(), unique("DIR"), "Direction", null, hr.manager(), null);
    UUID bossPos = org.addPosition(hr.company(), unique("CHEF"), "Chef d’atelier", bossUnit, hr.grade(), 1);
    UUID boss = org.createEmployee(hr.company(), new dz.dnd.erp.hr.internal.OrganisationService.EmployeeCommand(
        unique("M"), "Rachid", "Atelier", null, null, unique("CNAS"), bossPos, new BigDecimal("80000"), "CDI",
        LocalDate.of(YEAR - 1, 1, 1), null, hr.manager(), "00799999000123456700"));
    for (String doc : new String[] {"DIPLOMA", "MEDICAL_FITNESS", "CNAS_AFFILIATION"}) {
      org.attach(boss, doc, doc, "piece.pdf", "application/pdf", PDF);
    }
    users.as(hr.drh(), "HR_MANAGER");
    org.validateIntegration(boss);
    users.as(hr.hrAdmin(), "KEY_USER_HR");
    Map<String, Object> own = time.request(boss, "EXCEPTIONAL", start, start, "Démarche administrative");
    jdbc.update("UPDATE hr.leave_request SET requested_by = ? WHERE id = ?", hr.manager(), own.get("id"));
    users.as(hr.manager(), "PRODUCTION_LEAD");
    assertThatThrownBy(() -> time.decide((UUID) own.get("id"), true, null)).hasMessage("SOD_HR_LEAVE_APPROVAL");
    // absences and unpaid days for the payroll
    users.as(hr.hrAdmin(), "KEY_USER_HR");
    LocalDate may = LocalDate.of(YEAR, 5, 1).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
    time.recordAbsence(employee, "UNJUSTIFIED", may, may.plusDays(1), "Absence non justifiée");
    assertThat(employees.unpaidDays(employee, may)).isEqualByComparingTo("2");
  }

  @Test
  @Requirement({"SCE-034", "SCE-035", "RH-126", "RH-129", "RH-130", "RH-131", "RH-135", "EXT-0331", "EXT-0332",
      "EXT-0333", "EXT-0334", "EXT-0335", "EXT-0336", "EXT-0337", "EXT-0338", "EXT-0339", "EXT-0340", "EXT-0341",
      "EXT-0342", "EXT-0352", "EXT-0353", "EXT-0354"})
  void skillGapsTrainingPaidWithAttendanceWithinBudgetAndCalibratedAppraisals() {
    newHrSite(5);
    UUID employee = activeEmployee(null, new BigDecimal("50000"), LocalDate.of(YEAR - 2, 6, 1));
    UUID other = activeEmployee(null, new BigDecimal("48000"), LocalDate.of(YEAR - 2, 6, 1));
    users.as(hr.hrAdmin(), "KEY_USER_HR");
    UUID haccp = talent.addSkill(hr.company(), unique("HACCP"), "Habilitation HACCP", "AUTHORIZATION", 12);
    UUID cutting = talent.addSkill(hr.company(), unique("DEC"), "Découpe bovine", "SKILL", null);
    talent.requireSkill(hr.position(), haccp, 2);
    talent.requireSkill(hr.position(), cutting, 3);
    talent.assess(employee, cutting, 2, LocalDate.now());
    // SCE-035: gaps between the position and the employee
    assertThat(talent.gaps(employee)).extracting(g -> ((Number) g.get("gap")).intValue()).containsExactly(2, 1);

    // SCE-034: need, session, attendance, evaluations
    UUID need = talent.addNeed(employee, haccp, "Habilitation HACCP requise pour le poste");
    UUID session = talent.planSession(hr.company(), "Formation HACCP niveau 2", haccp, null, LocalDate.now(),
        LocalDate.now(), new BigDecimal("14"), new BigDecimal("80000"), List.of(need));
    Map<String, Object> s = talent.attendance(session, employee, true, 4);
    assertThat(s.get("status")).isEqualTo("DONE");
    talent.coldEvaluation(session, employee, 5);
    assertThat(talent.gaps(employee)).filteredOn(g -> g.get("skill_id").equals(haccp))
        .extracting(g -> ((Number) g.get("gap")).intValue()).containsExactly(0);
    assertThat(talent.expiringAuthorizations(hr.company(), 400)).extracting(a -> a.get("employee_id"))
        .contains(employee);
    // PCI 3: payment only with the attendance sheet, within the budget, by another user than the organiser
    assertThatThrownBy(() -> talent.validatePayment(session)).hasMessage("ACCESS_DENIED");
    users.as(hr.drh(), "HR_MANAGER");
    assertThatThrownBy(() -> talent.validatePayment(session)).hasMessage("HR_ATTENDANCE_REQUIRED");
    users.as(hr.hrAdmin(), "KEY_USER_HR");
    talent.attachToSession(session, "ATTENDANCE_SHEET", "Feuille d’émargement", "presence.pdf", "application/pdf",
        PDF);
    parameter(hr.company(), "hr.training-budget", "50000");
    users.as(hr.drh(), "HR_MANAGER");
    assertThatThrownBy(() -> talent.validatePayment(session)).hasMessage("HR_TRAINING_BUDGET");
    jdbc.update("UPDATE platform.parameter SET param_value = '200000' WHERE param_key = 'hr.training-budget' AND "
        + "company_id = ?", hr.company());
    assertThat(talent.validatePayment(session).get("status")).isEqualTo("PAID");
    UUID own = talent.planSession(hr.company(), "Session interne", null, null, LocalDate.now(), LocalDate.now(),
        BigDecimal.ONE, BigDecimal.ZERO, List.of());
    talent.enrol(own, other);
    talent.attendance(own, other, true, 3);
    talent.attachToSession(own, "ATTENDANCE_SHEET", "Émargement", "p.pdf", "application/pdf", PDF);
    assertThatThrownBy(() -> talent.validatePayment(own)).hasMessage("SOD_HR_TRAINING_PAYMENT");

    // PCI 4: appraisals by the manager, calibrated by HR, envelope validated outside the evaluators
    UUID campaign = talent.openCampaign(hr.company(), YEAR);
    users.as(hr.manager(), "PRODUCTION_LEAD");
    talent.evaluate(campaign, employee, 5, "Excellent", new BigDecimal("6000"));
    users.as(hr.drh(), "HR_MANAGER");
    talent.evaluate(campaign, other, 3, "Conforme", new BigDecimal("2000"));
    assertThatThrownBy(() -> talent.calibrate(campaign, Map.of(employee, 4))).hasMessage("HR_CALIBRATION_REQUIRED");
    talent.calibrate(campaign, Map.of(employee, 4, other, 3));
    assertThatThrownBy(() -> talent.validateEnvelope(campaign, new BigDecimal("10000")))
        .hasMessage("SOD_HR_EVALUATION");
    users.as(unique("dg"), "EXECUTIVE");
    assertThatThrownBy(() -> talent.validateEnvelope(campaign, new BigDecimal("5000")))
        .hasMessage("HR_RAISE_ENVELOPE");
    assertThat(talent.validateEnvelope(campaign, new BigDecimal("10000")).get("status")).isEqualTo("CLOSED");
    users.as(hr.drh(), "HR_MANAGER");
    assertThat((BigDecimal) org.employee(employee).get("base_salary")).isEqualByComparingTo("56000");

    // RH-135: reporting
    Map<String, Object> report = queries.report(hr.company(), YEAR);
    assertThat(((Number) report.get("headcount")).intValue()).isEqualTo(2);
    assertThat((BigDecimal) report.get("training_hours")).isEqualByComparingTo("15");
  }
}
