package dz.dnd.erp.platform.internal.workflow.web;

import dz.dnd.erp.platform.api.PageResponse;
import dz.dnd.erp.platform.api.WorkflowService.InstanceView;
import dz.dnd.erp.platform.internal.common.Pages;
import dz.dnd.erp.platform.internal.workflow.WorkflowDefinition;
import dz.dnd.erp.platform.internal.workflow.WorkflowDelegation;
import dz.dnd.erp.platform.internal.workflow.WorkflowEngine;
import dz.dnd.erp.platform.internal.workflow.WorkflowEngine.InboxItem;
import dz.dnd.erp.platform.internal.workflow.WorkflowEngine.StepCommand;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/workflow")
@Tag(name = "Platform - Workflow")
class WorkflowController {

  record DecisionCommand(String comment) {
  }

  record DefinitionCommand(UUID companyId, String name, Boolean active, List<StepCommand> steps) {
  }

  record DefinitionDto(UUID id, UUID companyId, String documentType, String name, boolean active,
      List<StepCommand> steps) {
    static DefinitionDto of(WorkflowDefinition d) {
      return new DefinitionDto(d.getId(), d.getCompanyId(), d.getDocumentType(), d.getName(), d.isActive(),
          d.getSteps().stream().map(s -> new StepCommand(s.getSequenceNo(), s.getName(), s.getApproverRole(),
              s.getMinAmount(), s.getMaxAmount(), s.getConditionAttribute(), s.getConditionValues(),
              s.getEscalationHours(), s.getEscalationRole())).toList());
    }
  }

  record DelegationCommand(String delegate, String roleCode, LocalDate validFrom, LocalDate validTo,
      String reason) {
  }

  record DelegationDto(UUID id, String delegator, String delegate, String roleCode, LocalDate validFrom,
      LocalDate validTo, String reason) {
    static DelegationDto of(WorkflowDelegation d) {
      return new DelegationDto(d.getId(), d.getDelegator(), d.getDelegate(), d.getRoleCode(), d.getValidFrom(),
          d.getValidTo(), d.getReason());
    }
  }

  private final WorkflowEngine engine;

  WorkflowController(WorkflowEngine engine) {
    this.engine = engine;
  }

  @GetMapping("/inbox")
  @Operation(summary = "Unified 'to validate' inbox of the current user")
  PageResponse<InboxItem> inbox(@RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    var result = engine.inbox(Pages.of(page, size, Sort.by("createdAt")));
    return new PageResponse<>(result.getContent(), result.getNumber(), result.getSize(), result.getTotalElements(),
        result.getTotalPages());
  }

  @PostMapping("/tasks/{taskId}/approve")
  InstanceView approve(@PathVariable UUID taskId, @RequestBody(required = false) DecisionCommand cmd) {
    return engine.approve(taskId, cmd == null ? null : cmd.comment());
  }

  @PostMapping("/tasks/{taskId}/reject")
  InstanceView reject(@PathVariable UUID taskId, @RequestBody DecisionCommand cmd) {
    return engine.reject(taskId, cmd.comment());
  }

  @GetMapping("/instances")
  InstanceView instance(@RequestParam String documentType, @RequestParam String documentId) {
    return engine.find(documentType, documentId).orElseThrow(() ->
        dz.dnd.erp.platform.internal.common.Errors.notFound("WorkflowInstance", documentType + "/" + documentId));
  }

  @GetMapping("/definitions")
  List<DefinitionDto> definitions() {
    return engine.listDefinitions().stream().map(DefinitionDto::of).toList();
  }

  @PutMapping("/definitions/{documentType}")
  DefinitionDto saveDefinition(@PathVariable String documentType, @RequestBody DefinitionCommand cmd) {
    return DefinitionDto.of(engine.saveDefinition(cmd.companyId(), documentType, cmd.name(),
        cmd.active() == null || cmd.active(), cmd.steps()));
  }

  @GetMapping("/delegations")
  List<DelegationDto> delegations() {
    return engine.myDelegations().stream().map(DelegationDto::of).toList();
  }

  @PostMapping("/delegations")
  @ResponseStatus(HttpStatus.CREATED)
  DelegationDto delegate(@RequestBody DelegationCommand cmd) {
    return DelegationDto.of(engine.delegate(cmd.delegate(), cmd.roleCode(), cmd.validFrom(), cmd.validTo(),
        cmd.reason()));
  }
}
