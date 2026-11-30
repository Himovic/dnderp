package dz.dnd.erp.platform.internal.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.WorkflowCompleted;
import dz.dnd.erp.platform.api.WorkflowService;
import dz.dnd.erp.platform.api.WorkflowService.InstanceView;
import dz.dnd.erp.platform.api.WorkflowService.StartRequest;
import dz.dnd.erp.platform.internal.workflow.WorkflowEngine.StepCommand;
import dz.dnd.erp.testsupport.Requirement;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RecordApplicationEvents
class WorkflowIT extends PlatformIntegrationTest {

  @Autowired
  WorkflowEngine engine;
  @Autowired
  ApplicationEvents events;
  @Autowired
  PlatformTransactionManager tx;

  String type;
  String requester;
  String manager;
  String dfc;
  String dg;

  /** Purchase requisition circuit: manager always, DFC from 500 000 DA, DG from 2 000 000 DA. */
  @BeforeEach
  void circuit() {
    type = unique("DA");
    requester = unique("req");
    manager = unique("mgr");
    dfc = unique("dfc");
    dg = unique("dg");
    users.ensure(requester, "BUYER");
    users.ensure(manager, "MANAGEMENT_CONTROLLER");
    users.ensure(dfc, "KEY_USER_FINANCE");
    users.ensure(dg, "EXECUTIVE");
    users.as(unique("admin"), "ERP_ADMIN");
    engine.saveDefinition(null, type, "Approbation DA", true, List.of(
        new StepCommand(1, "N+1", "MANAGEMENT_CONTROLLER", null, null, null, null, 24, "EXECUTIVE"),
        new StepCommand(2, "DFC", "KEY_USER_FINANCE", new BigDecimal("500000"), null, null, null, null, null),
        new StepCommand(3, "DG", "EXECUTIVE", new BigDecimal("2000000"), null, null, null, null, null)));
  }

  private InstanceView submit(String amount) {
    users.as(requester);
    return new TransactionTemplate(tx).execute(s -> engine.start(new StartRequest(null, type,
        UUID.randomUUID().toString(), "DA test", new BigDecimal(amount), Map.of("family", "EMBALLAGE"))));
  }

  private InstanceView approveAs(String user, InstanceView view) {
    users.as(user);
    UUID task = engine.find(type, view.documentId()).orElseThrow().tasks().stream()
        .filter(t -> "PENDING".equals(t.status())).findFirst().orElseThrow().taskId();
    return engine.approve(task, "ok");
  }

  @Test
  @Requirement(value = {"ACH-020", "EXT-0049", "EXT-0050", "SCE-001", "FIN-009"}, partial = true)
  void smallAmountOnlyNeedsTheManager() {
    InstanceView view = submit("300000");
    assertThat(view.tasks()).extracting(WorkflowService.TaskView::stepName).containsExactly("N+1");
    InstanceView done = approveAs(manager, view);
    assertThat(done.status()).isEqualTo(WorkflowService.Status.APPROVED);
    assertThat(events.stream(WorkflowCompleted.class).filter(e -> e.documentId().equals(view.documentId())))
        .singleElement().extracting(WorkflowCompleted::outcome).isEqualTo(WorkflowService.Status.APPROVED);
  }

  @Test
  @Requirement(value = {"ACH-020", "EXT-0049", "EXT-0050", "SCE-001", "FIN-009"}, partial = true)
  void thresholdsAddTheDfcThenTheDg() {
    InstanceView mid = submit("1200000");
    mid = approveAs(manager, mid);
    assertThat(mid.status()).isEqualTo(WorkflowService.Status.PENDING);
    mid = approveAs(dfc, mid);
    assertThat(mid.status()).isEqualTo(WorkflowService.Status.APPROVED);
    assertThat(mid.tasks()).extracting(WorkflowService.TaskView::stepName).containsExactly("N+1", "DFC");

    InstanceView big = submit("3000000");
    big = approveAs(manager, big);
    big = approveAs(dfc, big);
    big = approveAs(dg, big);
    assertThat(big.status()).isEqualTo(WorkflowService.Status.APPROVED);
    assertThat(big.tasks()).hasSize(3).allSatisfy(t -> assertThat(t.decidedBy()).isNotBlank());
  }

  @Test
  @Requirement(value = "EXT-0050", partial = true)
  @Requirement("EXT-0404")
  void requesterCannotApproveTheirOwnRequestEvenWithTheRole() {
    String selfApprover = unique("self");
    users.ensure(selfApprover, "MANAGEMENT_CONTROLLER");
    users.as(selfApprover);
    InstanceView view = new TransactionTemplate(tx).execute(s -> engine.start(new StartRequest(null, type,
        UUID.randomUUID().toString(), "DA", new BigDecimal("1000"), Map.of())));
    assertThatThrownBy(() -> engine.approve(view.tasks().get(0).taskId(), "moi"))
        .isInstanceOf(BusinessException.class).hasMessage("SOD_WF_SELF_APPROVAL");
  }

  @Test
  @Requirement(value = {"EXT-0050", "EXT-0051"}, partial = true)
  void userWithoutTheRoleCannotApprove() {
    InstanceView view = submit("1000");
    users.as(dg);
    assertThatThrownBy(() -> engine.approve(view.tasks().get(0).taskId(), "ok"))
        .isInstanceOf(BusinessException.class).hasMessage("WORKFLOW_NOT_APPROVER");
  }

  @Test
  @Requirement(value = {"EXT-0050", "EXT-0051"}, partial = true)
  void rejectionNeedsAReasonAndEndsTheCircuit() {
    InstanceView view = submit("900000");
    users.as(manager);
    UUID task = view.tasks().get(0).taskId();
    assertThatThrownBy(() -> engine.reject(task, " ")).hasMessage("WORKFLOW_REJECT_REASON_REQUIRED");
    InstanceView rejected = engine.reject(task, "Budget épuisé");
    assertThat(rejected.status()).isEqualTo(WorkflowService.Status.REJECTED);
  }

  @Test
  @Requirement(value = {"EXT-0050", "EXT-0051"}, partial = true)
  void datedDelegationAllowsTheDelegateToApprove() {
    String deputy = unique("deputy");
    users.ensure(deputy);
    users.as(manager);
    engine.delegate(deputy, "MANAGEMENT_CONTROLLER", LocalDate.now(), LocalDate.now().plusDays(7), "Congés");
    InstanceView view = submit("1000");
    users.as(deputy);
    assertThat(engine.inbox(PageRequest.of(0, 50)).getContent())
        .anyMatch(i -> i.documentId().equals(view.documentId()));
    InstanceView done = engine.approve(view.tasks().get(0).taskId(), "par délégation");
    assertThat(done.status()).isEqualTo(WorkflowService.Status.APPROVED);
  }

  @Test
  @Requirement(value = {"EXT-0050", "EXT-0051"}, partial = true)
  void overdueTasksAreEscalated() {
    InstanceView view = submit("1000");
    int escalated = engine.escalateOverdue(Instant.now().plus(25, ChronoUnit.HOURS));
    assertThat(escalated).isGreaterThanOrEqualTo(1);
    users.as(manager);
    assertThat(engine.inbox(PageRequest.of(0, 200)).getContent())
        .filteredOn(i -> i.documentId().equals(view.documentId())).singleElement()
        .extracting(WorkflowEngine.InboxItem::escalated).isEqualTo(true);
  }

  @Test
  @Requirement(value = {"EXT-0050", "EXT-0051"}, partial = true)
  void parallelStepsMustAllApprove() {
    String parallel = unique("PAR");
    users.as(unique("admin"), "ERP_ADMIN");
    engine.saveDefinition(null, parallel, "Double visa", true, List.of(
        new StepCommand(1, "Qualité", "QUALITY_MANAGER", null, null, null, null, null, null),
        new StepCommand(1, "Contrôle de gestion", "MANAGEMENT_CONTROLLER", null, null, null, null, null, null)));
    String qm = unique("qm");
    users.ensure(qm, "QUALITY_MANAGER");
    users.as(requester);
    String doc = UUID.randomUUID().toString();
    InstanceView view = new TransactionTemplate(tx).execute(s -> engine.start(new StartRequest(null, parallel, doc,
        "NC", BigDecimal.TEN, Map.of())));
    assertThat(view.tasks()).hasSize(2);
    users.as(qm);
    InstanceView after = engine.approve(view.tasks().stream().filter(t -> t.approverRole().equals("QUALITY_MANAGER"))
        .findFirst().orElseThrow().taskId(), "ok");
    assertThat(after.status()).isEqualTo(WorkflowService.Status.PENDING);
    users.as(manager);
    after = engine.approve(view.tasks().stream().filter(t -> t.approverRole().equals("MANAGEMENT_CONTROLLER"))
        .findFirst().orElseThrow().taskId(), "ok");
    assertThat(after.status()).isEqualTo(WorkflowService.Status.APPROVED);
  }
}
