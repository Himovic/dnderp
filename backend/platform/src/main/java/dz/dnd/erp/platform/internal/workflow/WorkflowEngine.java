package dz.dnd.erp.platform.internal.workflow;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.platform.api.WorkflowCompleted;
import dz.dnd.erp.platform.api.WorkflowService;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.Errors;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Approval engine: threshold-based sequential/parallel steps, dated delegations, escalation on delay,
 * simple electronic signature (identity + timestamp + SHA-256 fingerprint) and SoD (no self-approval).
 */
@Service
@Transactional
public class WorkflowEngine implements WorkflowService {

  private final WorkflowDefinitionRepository definitions;
  private final WorkflowInstanceRepository instances;
  private final WorkflowTaskRepository tasks;
  private final WorkflowDelegationRepository delegations;
  private final AccessControl access;
  private final SegregationOfDuties sod;
  private final AuditTrail audit;
  private final Notifications notifications;
  private final Parameters parameters;
  private final ApplicationEventPublisher events;
  private final Actors actors;

  WorkflowEngine(WorkflowDefinitionRepository definitions, WorkflowInstanceRepository instances,
      WorkflowTaskRepository tasks, WorkflowDelegationRepository delegations, AccessControl access,
      SegregationOfDuties sod, AuditTrail audit, Notifications notifications, Parameters parameters,
      ApplicationEventPublisher events, Actors actors) {
    this.definitions = definitions;
    this.instances = instances;
    this.tasks = tasks;
    this.delegations = delegations;
    this.access = access;
    this.sod = sod;
    this.audit = audit;
    this.notifications = notifications;
    this.parameters = parameters;
    this.events = events;
    this.actors = actors;
  }

  // ---------------------------------------------------------------- start

  @Override
  public InstanceView start(StartRequest req) {
    if (instances.existsByDocumentTypeAndDocumentIdAndStatus(req.documentType(), req.documentId(), Status.PENDING)) {
      throw Errors.conflict("WORKFLOW_ALREADY_PENDING", req.documentType(), req.documentId());
    }
    WorkflowDefinition definition = definitionFor(req.documentType(), req.companyId())
        .orElseThrow(() -> new BusinessException("WORKFLOW_NOT_CONFIGURED", req.documentType()));
    WorkflowInstance instance = instances.save(new WorkflowInstance(definition.getId(), req.companyId(),
        req.documentType(), req.documentId(), req.documentLabel(), req.amount(), req.attributes(),
        actors.current()));
    audit.record("platform", "WorkflowInstance", instance.getId().toString(), "START", null,
        Map.of("documentType", req.documentType(), "documentId", req.documentId(),
            "amount", String.valueOf(req.amount())), null, req.companyId());
    advance(instance, definition, 0);
    return view(instance);
  }

  private Optional<WorkflowDefinition> definitionFor(String documentType, java.util.UUID companyId) {
    List<WorkflowDefinition> candidates = definitions.findByDocumentTypeAndActiveTrue(documentType);
    return candidates.stream().filter(d -> companyId != null && companyId.equals(d.getCompanyId())).findFirst()
        .or(() -> candidates.stream().filter(d -> d.getCompanyId() == null).findFirst());
  }

  /** Opens the next sequence having applicable steps after {@code afterSequence}, or completes. */
  private void advance(WorkflowInstance instance, WorkflowDefinition definition, int afterSequence) {
    Integer next = definition.getSteps().stream()
        .filter(s -> s.getSequenceNo() > afterSequence)
        .filter(s -> s.appliesTo(instance.getAmount(), instance.getAttributes()))
        .map(WorkflowStep::getSequenceNo).min(Integer::compare).orElse(null);
    if (next == null) {
      complete(instance, Status.APPROVED, null);
      return;
    }
    instance.moveTo(next);
    int defaultHours = parameters.integer("workflow.escalation.default.hours", instance.getCompanyId(), 48);
    for (WorkflowStep step : definition.getSteps()) {
      if (step.getSequenceNo() == next && step.appliesTo(instance.getAmount(), instance.getAttributes())) {
        int hours = step.getEscalationHours() == null ? defaultHours : step.getEscalationHours();
        tasks.save(new WorkflowTask(instance.getId(), step, Instant.now().plus(Duration.ofHours(hours))));
        notifications.notifyRole(step.getApproverRole(), "WORKFLOW", "Document à valider : "
            + label(instance), step.getName(), "/inbox");
      }
    }
  }

  private void complete(WorkflowInstance instance, Status outcome, WorkflowTask lastTask) {
    instance.complete(outcome);
    audit.record("platform", "WorkflowInstance", instance.getId().toString(), outcome.name(), null,
        Map.of("documentType", instance.getDocumentType(), "documentId", instance.getDocumentId()), null,
        instance.getCompanyId());
    events.publishEvent(new WorkflowCompleted(instance.getId(), instance.getCompanyId(), instance.getDocumentType(),
        instance.getDocumentId(), outcome, lastTask == null ? null : lastTask.getDecidedBy(),
        lastTask == null ? null : lastTask.getComment()));
    notifications.notifyUser(instance.getInitiator(), "WORKFLOW",
        (outcome == Status.APPROVED ? "Approuvé : " : "Refusé : ") + label(instance),
        lastTask == null ? null : lastTask.getComment(), null);
  }

  private static String label(WorkflowInstance i) {
    return i.getDocumentLabel() != null ? i.getDocumentLabel() : i.getDocumentType() + " " + i.getDocumentId();
  }

  // ---------------------------------------------------------------- decide

  public InstanceView approve(UUID taskId, String comment) {
    return decide(taskId, true, comment);
  }

  public InstanceView reject(UUID taskId, String comment) {
    if (comment == null || comment.isBlank()) {
      throw new BusinessException("WORKFLOW_REJECT_REASON_REQUIRED");
    }
    return decide(taskId, false, comment);
  }

  private InstanceView decide(UUID taskId, boolean approve, String comment) {
    WorkflowTask task = tasks.findById(taskId).orElseThrow(() -> Errors.notFound("WorkflowTask", taskId));
    if (!task.isPending()) {
      throw Errors.conflict("WORKFLOW_TASK_NOT_PENDING", taskId);
    }
    WorkflowInstance instance = instances.findById(task.getInstanceId()).orElseThrow();
    String me = actors.current();
    String onBehalfOf = authorityFor(task.getApproverRole(), me);
    // No self-approval, neither directly nor through a delegation.
    sod.assertDistinct("WF_SELF_APPROVAL", instance.getInitiator(), me);
    if (onBehalfOf != null) {
      sod.assertDistinct("WF_SELF_APPROVAL", instance.getInitiator(), onBehalfOf);
    }
    String outcome = approve ? "APPROVED" : "REJECTED";
    String signature = sign(task, instance, outcome, me);
    task.decide(outcome, me, onBehalfOf, comment, signature);
    audit.record("platform", "WorkflowTask", task.getId().toString(), outcome, null,
        Map.of("instance", instance.getId().toString(), "step", task.getStepName(), "role", task.getApproverRole(),
            "onBehalfOf", String.valueOf(onBehalfOf), "signature", signature), comment, instance.getCompanyId());
    List<WorkflowTask> all = tasks.findByInstanceIdOrderBySequenceNoAscCreatedAtAsc(instance.getId());
    if (!approve) {
      all.stream().filter(WorkflowTask::isPending).forEach(WorkflowTask::cancel);
      complete(instance, Status.REJECTED, task);
    } else if (all.stream().noneMatch(t -> t.getSequenceNo() == task.getSequenceNo() && t.isPending())) {
      WorkflowDefinition definition = definitions.findById(instance.getDefinitionId()).orElseThrow();
      int sequence = task.getSequenceNo();
      advanceOrComplete(instance, definition, sequence, task);
    }
    return view(instance);
  }

  private void advanceOrComplete(WorkflowInstance instance, WorkflowDefinition definition, int sequence,
      WorkflowTask lastTask) {
    boolean hasNext = definition.getSteps().stream().anyMatch(s -> s.getSequenceNo() > sequence
        && s.appliesTo(instance.getAmount(), instance.getAttributes()));
    if (hasNext) {
      advance(instance, definition, sequence);
    } else {
      complete(instance, Status.APPROVED, lastTask);
    }
  }

  /**
   * Returns null when the current user holds the role, the delegator's username when acting through
   * an active delegation; throws otherwise.
   */
  private String authorityFor(String role, String me) {
    if (access.hasRole(role)) {
      return null;
    }
    LocalDate today = LocalDate.now();
    for (WorkflowDelegation d : delegations.findByDelegate(me)) {
      if (d.activeOn(today) && (d.getRoleCode() == null || d.getRoleCode().equals(role))
          && access.rolesOf(d.getDelegator()).contains(role)) {
        return d.getDelegator();
      }
    }
    throw new BusinessException(org.springframework.http.HttpStatus.FORBIDDEN, "WORKFLOW_NOT_APPROVER", role);
  }

  private static String sign(WorkflowTask task, WorkflowInstance instance, String outcome, String user) {
    String payload = String.join("|", task.getId().toString(), instance.getId().toString(),
        instance.getDocumentType(), instance.getDocumentId(), String.valueOf(instance.getAmount()), outcome, user,
        Instant.now().toString());
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
          .digest(payload.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  @Override
  public void cancel(String documentType, String documentId, String reason) {
    instances.findFirstByDocumentTypeAndDocumentIdOrderByCreatedAtDesc(documentType, documentId)
        .filter(i -> i.getStatus() == Status.PENDING)
        .ifPresent(i -> {
          tasks.findByInstanceIdOrderBySequenceNoAscCreatedAtAsc(i.getId()).stream()
              .filter(WorkflowTask::isPending).forEach(WorkflowTask::cancel);
          i.complete(Status.CANCELLED);
          audit.record("platform", "WorkflowInstance", i.getId().toString(), "CANCEL", null, null, reason,
              i.getCompanyId());
        });
  }

  // ---------------------------------------------------------------- queries

  @Override
  @Transactional(readOnly = true)
  public Optional<InstanceView> find(String documentType, String documentId) {
    return instances.findFirstByDocumentTypeAndDocumentIdOrderByCreatedAtDesc(documentType, documentId)
        .map(this::view);
  }

  /** Unified "to validate" inbox: tasks for my roles and for roles delegated to me. */
  @Transactional(readOnly = true)
  public Page<InboxItem> inbox(Pageable pageable) {
    String me = actors.current();
    Set<String> roles = new LinkedHashSet<>(access.rolesOf(me));
    LocalDate today = LocalDate.now();
    for (WorkflowDelegation d : delegations.findByDelegate(me)) {
      if (d.activeOn(today)) {
        if (d.getRoleCode() != null) {
          if (access.rolesOf(d.getDelegator()).contains(d.getRoleCode())) {
            roles.add(d.getRoleCode());
          }
        } else {
          roles.addAll(access.rolesOf(d.getDelegator()));
        }
      }
    }
    if (roles.isEmpty()) {
      return Page.empty(pageable);
    }
    return tasks.findByStatusAndApproverRoleIn("PENDING", roles, pageable).map(t -> {
      WorkflowInstance i = instances.findById(t.getInstanceId()).orElseThrow();
      return new InboxItem(t.getId(), i.getId(), i.getDocumentType(), i.getDocumentId(), label(i), i.getAmount(),
          i.getInitiator(), t.getStepName(), t.getApproverRole(), t.getCreatedAt(), t.getDueAt(), t.isEscalated(),
          Objects.equals(i.getInitiator(), me));
    });
  }

  /** Item of the approval inbox. */
  public record InboxItem(UUID taskId, UUID instanceId, String documentType, String documentId, String label,
      java.math.BigDecimal amount, String initiator, String stepName, String approverRole, Instant createdAt,
      Instant dueAt, boolean escalated, boolean ownDocument) {
  }

  private InstanceView view(WorkflowInstance instance) {
    List<TaskView> taskViews = new ArrayList<>();
    for (WorkflowTask t : tasks.findByInstanceIdOrderBySequenceNoAscCreatedAtAsc(instance.getId())) {
      taskViews.add(new TaskView(t.getId(), t.getSequenceNo(), t.getStepName(), t.getApproverRole(), t.getStatus(),
          t.getDecidedBy(), t.getComment()));
    }
    return new InstanceView(instance.getId(), instance.getDocumentType(), instance.getDocumentId(),
        instance.getStatus(), instance.getInitiator(), taskViews);
  }

  // ---------------------------------------------------------------- escalation

  @Scheduled(fixedDelayString = "${erp.workflow.escalation-interval:PT15M}")
  @SchedulerLock(name = "workflow-escalation", lockAtMostFor = "PT10M")
  public void escalateOverdueTasks() {
    escalateOverdue(Instant.now());
  }

  public int escalateOverdue(Instant now) {
    int count = 0;
    for (WorkflowTask task : tasks.findByStatusAndEscalatedFalseAndDueAtBefore("PENDING", now)) {
      WorkflowInstance instance = instances.findById(task.getInstanceId()).orElseThrow();
      WorkflowDefinition definition = definitions.findById(instance.getDefinitionId()).orElseThrow();
      String escalationRole = definition.getSteps().stream().filter(s -> s.getId().equals(task.getStepId()))
          .map(WorkflowStep::getEscalationRole).filter(Objects::nonNull).findFirst().orElse("EXECUTIVE");
      task.markEscalated();
      notifications.notifyRole(escalationRole, "WORKFLOW", "Validation en retard : " + label(instance),
          task.getStepName() + " (" + task.getApproverRole() + ")", "/inbox");
      audit.record("platform", "WorkflowTask", task.getId().toString(), "ESCALATE", null,
          Map.of("to", escalationRole), null, instance.getCompanyId());
      count++;
    }
    return count;
  }

  // ---------------------------------------------------------------- administration

  /** Step definition used by the administration API. */
  public record StepCommand(int sequence, String name, String approverRole, java.math.BigDecimal minAmount,
      java.math.BigDecimal maxAmount, String conditionAttribute, String conditionValues, Integer escalationHours,
      String escalationRole) {
  }

  public WorkflowDefinition saveDefinition(UUID companyId, String documentType, String name, boolean active,
      List<StepCommand> steps) {
    access.require("platform:workflow:admin");
    if (steps == null || steps.isEmpty()) {
      throw new BusinessException("WORKFLOW_STEPS_REQUIRED");
    }
    WorkflowDefinition definition = definitions.findByDocumentTypeAndActiveTrue(documentType).stream()
        .filter(d -> Objects.equals(d.getCompanyId(), companyId)).findFirst()
        .orElseGet(() -> definitions.save(new WorkflowDefinition(companyId, documentType, name)));
    String before = definition.getSteps().stream().map(s -> s.getSequenceNo() + ":" + s.getApproverRole() + "@"
        + s.getMinAmount()).toList().toString();
    definition.rename(name);
    definition.setActive(active);
    definition.replaceSteps(steps.stream().map(s -> new WorkflowStep(s.sequence(), s.name(), s.approverRole(),
        s.minAmount(), s.maxAmount(), s.conditionAttribute(), s.conditionValues(), s.escalationHours(),
        s.escalationRole())).toList());
    audit.record("platform", "WorkflowDefinition", documentType, "SAVE", Map.of("steps", before),
        Map.of("steps", steps.stream().map(s -> s.sequence() + ":" + s.approverRole() + "@" + s.minAmount())
            .toList().toString()), null, companyId);
    return definition;
  }

  @Transactional(readOnly = true)
  public List<WorkflowDefinition> listDefinitions() {
    access.require("platform:workflow:read");
    return definitions.findAllByOrderByDocumentType();
  }

  public WorkflowDelegation delegate(String delegate, String roleCode, LocalDate from, LocalDate to, String reason) {
    String me = actors.current();
    if (to == null || from == null || to.isBefore(from)) {
      throw new BusinessException("DELEGATION_PERIOD_INVALID");
    }
    if (me.equalsIgnoreCase(delegate)) {
      throw new BusinessException("DELEGATION_TO_SELF");
    }
    WorkflowDelegation d = delegations.save(new WorkflowDelegation(me, delegate, roleCode, from, to, reason));
    audit.record("platform", "WorkflowDelegation", d.getId().toString(), "CREATE", null,
        Map.of("delegate", delegate, "role", String.valueOf(roleCode), "from", from.toString(), "to", to.toString()),
        reason, null);
    return d;
  }

  @Transactional(readOnly = true)
  public List<WorkflowDelegation> myDelegations() {
    String me = actors.current();
    return delegations.findByDelegatorOrDelegateOrderByValidFromDesc(me, me);
  }
}
