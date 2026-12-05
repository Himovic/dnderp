package dz.dnd.erp.hr.internal.web;

import dz.dnd.erp.hr.internal.HrQueries;
import dz.dnd.erp.hr.internal.OrganisationService;
import dz.dnd.erp.hr.internal.TalentService;
import dz.dnd.erp.hr.internal.TimeService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/hr")
@Tag(name = "HR", description = "Organisation, hiring, employee files, leave, training, skills, appraisals, exits")
class HrController {

  private final OrganisationService org;
  private final TimeService time;
  private final TalentService talent;
  private final HrQueries queries;

  HrController(OrganisationService org, TimeService time, TalentService talent, HrQueries queries) {
    this.org = org;
    this.time = time;
    this.talent = talent;
    this.queries = queries;
  }

  record Unit(String code, String name, UUID parentId, String managerUsername, String costCenter) {
  }

  record Grade(String code, String name, BigDecimal minSalary, BigDecimal maxSalary) {
  }

  record Position(String code, String title, UUID orgUnitId, UUID gradeId, int headcountBudget) {
  }

  record Headcount(int headcount, String reason) {
  }

  record Hire(UUID positionId, String candidateName, BigDecimal proposedSalary, String contractType,
      LocalDate startDate,
      String justification) {
  }

  record Decision(boolean approve, String comment, String matricule) {
  }

  record FileCommand(LocalDate birthDate, String nin, String cnasNumber, String bankRib, String username) {
  }

  record Assignment(UUID positionId, BigDecimal salary, LocalDate effective, String reason) {
  }

  record ExitCommand(LocalDate exitDate, String reason, BigDecimal leaveDays) {
  }

  record Discharge(boolean itReturned, boolean badgeReturned, boolean vehicleReturned, boolean signed) {
  }

  record Leave(String type, LocalDate start, LocalDate end, String reason) {
  }

  record LeaveDecision(boolean approve, String comment) {
  }

  record Absence(String kind, LocalDate start, LocalDate end, String comment) {
  }

  record Skill(String code, String name, String kind, Integer validityMonths) {
  }

  record Level(UUID skillId, int level, LocalDate obtainedOn) {
  }

  record Need(UUID employeeId, UUID skillId, String reason) {
  }

  record Session(String title, UUID skillId, UUID providerId, LocalDate start, LocalDate end, BigDecimal hours,
      BigDecimal cost, List<UUID> needs) {
  }

  record Attendance(UUID employeeId, boolean attended, Integer hotScore) {
  }

  record Evaluation(UUID employeeId, int score, String comment, BigDecimal proposedRaise) {
  }

  // ---- organisation and hiring (PCI 0)

  @GetMapping("/companies/{companyId}/organisation")
  Map<String, Object> organisation(@PathVariable UUID companyId) {
    return org.organisation(companyId);
  }

  @PostMapping("/companies/{companyId}/org-units")
  Map<String, Object> unit(@PathVariable UUID companyId, @RequestBody Unit u) {
    return Map.of("id", org.addOrgUnit(companyId, u.code(), u.name(), u.parentId(), u.managerUsername(),
        u.costCenter()));
  }

  @PostMapping("/companies/{companyId}/grades")
  Map<String, Object> grade(@PathVariable UUID companyId, @RequestBody Grade g) {
    return Map.of("id", org.addGrade(companyId, g.code(), g.name(), g.minSalary(), g.maxSalary()));
  }

  @PostMapping("/companies/{companyId}/positions")
  Map<String, Object> position(@PathVariable UUID companyId, @RequestBody Position p) {
    return Map.of("id", org.addPosition(companyId, p.code(), p.title(), p.orgUnitId(), p.gradeId(),
        p.headcountBudget()));
  }

  @PostMapping("/positions/{id}/headcount")
  void headcount(@PathVariable UUID id, @RequestBody Headcount h) {
    org.setHeadcount(id, h.headcount(), h.reason());
  }

  @GetMapping("/companies/{companyId}/hiring")
  PageResponse<Map<String, Object>> hiring(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return org.hiringRequests(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/hiring")
  @Operation(summary = "Hiring request within the headcount plan (PCI 0)")
  Map<String, Object> requestHire(@PathVariable UUID companyId, @RequestBody Hire h) {
    return Map.of("id", org.requestHire(companyId, h.positionId(), h.candidateName(), h.proposedSalary(),
        h.contractType(), h.startDate(), h.justification()));
  }

  @PostMapping("/hiring/{id}/decision")
  @Operation(summary = "HR decision, never by the requester; out-of-grid salary needs a motivated derogation")
  Map<String, Object> decideHire(@PathVariable UUID id, @RequestBody Decision d) {
    return org.decideHire(id, d.approve(), d.comment(), d.matricule());
  }

  // ---- employees (PCI 1, 5)

  @GetMapping("/companies/{companyId}/employees")
  PageResponse<Map<String, Object>> employees(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return org.employees(companyId, status, q, page, size);
  }

  @PostMapping("/companies/{companyId}/employees")
  Map<String, Object> createEmployee(@PathVariable UUID companyId, @RequestBody OrganisationService.EmployeeCommand c) {
    return org.employee(org.createEmployee(companyId, c));
  }

  @GetMapping("/employees/{id}")
  Map<String, Object> employee(@PathVariable UUID id) {
    return org.employee(id);
  }

  @PostMapping("/employees/{id}/file")
  Map<String, Object> file(@PathVariable UUID id, @RequestBody FileCommand f) {
    return org.completeFile(id, f.birthDate(), f.nin(), f.cnasNumber(), f.bankRib(), f.username());
  }

  @PostMapping(value = "/employees/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  Map<String, Object> attach(@PathVariable UUID id, @RequestParam String docType, @RequestParam String title,
      @RequestPart("file") MultipartFile file) throws IOException {
    return org.attach(id, docType, title, file.getOriginalFilename(), file.getContentType(), file.getBytes());
  }

  @PostMapping("/employees/{id}/integration")
  @Operation(summary = "Entry into payroll: complete legal file, another user than the creator (PCI 1)")
  Map<String, Object> integrate(@PathVariable UUID id) {
    return org.validateIntegration(id);
  }

  @PostMapping("/employees/{id}/assignment")
  Map<String, Object> assignment(@PathVariable UUID id, @RequestBody Assignment a) {
    return org.changeAssignment(id, a.positionId(), a.salary(), a.effective(), a.reason());
  }

  @PostMapping("/employees/{id}/exit")
  @Operation(summary = "Exit and final settlement (STC); the security administration is notified")
  Map<String, Object> startExit(@PathVariable UUID id, @RequestBody ExitCommand x) {
    return org.startExit(id, x.exitDate(), x.reason(), x.leaveDays());
  }

  @PostMapping("/employees/{id}/discharge")
  Map<String, Object> discharge(@PathVariable UUID id, @RequestBody Discharge d) {
    return org.discharge(id, d.itReturned(), d.badgeReturned(), d.vehicleReturned(), d.signed());
  }

  @PostMapping("/employees/{id}/access-revocation")
  @Operation(summary = "Revocation of the accesses by the security administration only (PCI 5)")
  Map<String, Object> revoke(@PathVariable UUID id) {
    return org.revokeAccess(id);
  }

  @PostMapping("/employees/{id}/exit/close")
  Map<String, Object> closeExit(@PathVariable UUID id) {
    return org.closeExit(id);
  }

  // ---- leave and absences (SCE-033)

  @GetMapping("/companies/{companyId}/me")
  @Operation(summary = "Self-service: my file, leave balance and requests")
  Map<String, Object> me(@PathVariable UUID companyId) {
    return time.self(companyId);
  }

  @GetMapping("/employees/{id}/leave")
  Map<String, Object> leave(@PathVariable UUID id, @RequestParam(required = false) Integer year) {
    int y = year == null ? LocalDate.now().getYear() : year;
    return Map.of("balance", time.balance(id, y), "requests", time.leaveOf(id));
  }

  @PostMapping("/employees/{id}/leave")
  Map<String, Object> requestLeave(@PathVariable UUID id, @RequestBody Leave l) {
    return time.request(id, l.type(), l.start(), l.end(), l.reason());
  }

  @GetMapping("/companies/{companyId}/leave")
  PageResponse<Map<String, Object>> leaveRequests(@PathVariable UUID companyId,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return queries.leaveRequests(companyId, status, page, size);
  }

  @GetMapping("/companies/{companyId}/leave/to-decide")
  List<Map<String, Object>> toDecide(@PathVariable UUID companyId) {
    return time.toDecide(companyId);
  }

  @PostMapping("/leave/{id}/decision")
  @Operation(summary = "Approval by the manager of the unit or HR, never by the requester")
  Map<String, Object> decideLeave(@PathVariable UUID id, @RequestBody LeaveDecision d) {
    return time.decide(id, d.approve(), d.comment());
  }

  @PostMapping("/companies/{companyId}/leave/close-year")
  @Operation(summary = "Year-end carry-over of the remaining balances (capped)")
  Map<String, Object> closeYear(@PathVariable UUID companyId, @RequestParam int year) {
    return Map.of("employees", time.closeYear(companyId, year));
  }

  @PostMapping("/employees/{id}/absences")
  Map<String, Object> absence(@PathVariable UUID id, @RequestBody Absence a) {
    return time.recordAbsence(id, a.kind(), a.start(), a.end(), a.comment());
  }

  // ---- skills, training, appraisals (SCE-034, SCE-035, PCI 3, 4)

  @PostMapping("/companies/{companyId}/skills")
  Map<String, Object> skill(@PathVariable UUID companyId, @RequestBody Skill s) {
    return Map.of("id", talent.addSkill(companyId, s.code(), s.name(), s.kind(), s.validityMonths()));
  }

  @PostMapping("/positions/{id}/skills")
  void requireSkill(@PathVariable UUID id, @RequestBody Level l) {
    talent.requireSkill(id, l.skillId(), l.level());
  }

  @PostMapping("/employees/{id}/skills")
  Map<String, Object> assess(@PathVariable UUID id, @RequestBody Level l) {
    talent.assess(id, l.skillId(), l.level(), l.obtainedOn());
    return org.employee(id);
  }

  @GetMapping("/employees/{id}/gaps")
  @Operation(summary = "Skills required by the position vs held (SCE-035)")
  List<Map<String, Object>> gaps(@PathVariable UUID id) {
    return talent.gaps(id);
  }

  @GetMapping("/companies/{companyId}/authorizations/expiring")
  List<Map<String, Object>> expiring(@PathVariable UUID companyId, @RequestParam(required = false) Integer days) {
    return talent.expiringAuthorizations(companyId, days);
  }

  @GetMapping("/companies/{companyId}/training")
  Map<String, Object> training(@PathVariable UUID companyId) {
    return talent.training(companyId);
  }

  @PostMapping("/training-needs")
  Map<String, Object> need(@RequestBody Need n) {
    return Map.of("id", talent.addNeed(n.employeeId(), n.skillId(), n.reason()));
  }

  @PostMapping("/companies/{companyId}/training-sessions")
  Map<String, Object> session(@PathVariable UUID companyId, @RequestBody Session s) {
    return talent.session(talent.planSession(companyId, s.title(), s.skillId(), s.providerId(), s.start(), s.end(),
        s.hours(), s.cost(), s.needs()));
  }

  @GetMapping("/training-sessions/{id}")
  Map<String, Object> getSession(@PathVariable UUID id) {
    return talent.session(id);
  }

  @PostMapping("/training-sessions/{id}/attendance")
  Map<String, Object> attendance(@PathVariable UUID id, @RequestBody Attendance a) {
    return talent.attendance(id, a.employeeId(), a.attended(), a.hotScore());
  }

  @PostMapping("/training-sessions/{id}/cold-evaluation")
  Map<String, Object> cold(@PathVariable UUID id, @RequestBody Attendance a) {
    return talent.coldEvaluation(id, a.employeeId(), a.hotScore() == null ? 0 : a.hotScore());
  }

  @PostMapping(value = "/training-sessions/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  Map<String, Object> sessionDocument(@PathVariable UUID id, @RequestParam String docType, @RequestParam String title,
      @RequestPart("file") MultipartFile file) throws IOException {
    return talent.attachToSession(id, docType, title, file.getOriginalFilename(), file.getContentType(),
        file.getBytes());
  }

  @PostMapping("/training-sessions/{id}/payment")
  @Operation(summary = "Provider payment: attendance sheet, budget, another user than the organiser (PCI 3)")
  Map<String, Object> pay(@PathVariable UUID id) {
    return talent.validatePayment(id);
  }

  @GetMapping("/companies/{companyId}/campaigns")
  List<Map<String, Object>> campaigns(@PathVariable UUID companyId) {
    return talent.campaigns(companyId);
  }

  @PostMapping("/companies/{companyId}/campaigns")
  Map<String, Object> openCampaign(@PathVariable UUID companyId, @RequestParam int year) {
    return talent.getCampaign(talent.openCampaign(companyId, year));
  }

  @GetMapping("/campaigns/{id}")
  Map<String, Object> campaign(@PathVariable UUID id) {
    return talent.getCampaign(id);
  }

  @PostMapping("/campaigns/{id}/evaluations")
  Map<String, Object> evaluate(@PathVariable UUID id, @RequestBody Evaluation e) {
    return talent.evaluate(id, e.employeeId(), e.score(), e.comment(), e.proposedRaise());
  }

  @PostMapping("/campaigns/{id}/calibration")
  @Operation(summary = "Calibration review of the scores by HR (PCI 4)")
  Map<String, Object> calibrate(@PathVariable UUID id, @RequestBody Map<UUID, Integer> scores) {
    return talent.calibrate(id, scores);
  }

  @PostMapping("/campaigns/{id}/envelope")
  @Operation(summary = "Raise envelope validated outside the evaluators; raises applied (PCI 4)")
  Map<String, Object> envelope(@PathVariable UUID id, @RequestParam BigDecimal amount) {
    return talent.validateEnvelope(id, amount);
  }

  @GetMapping("/companies/{companyId}/report")
  Map<String, Object> report(@PathVariable UUID companyId, @RequestParam(required = false) Integer year) {
    return queries.report(companyId, year == null ? LocalDate.now().getYear() : year);
  }
}
