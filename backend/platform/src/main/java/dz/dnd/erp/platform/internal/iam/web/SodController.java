package dz.dnd.erp.platform.internal.iam.web;

import dz.dnd.erp.platform.api.Scope;
import dz.dnd.erp.platform.api.ScopeType;
import dz.dnd.erp.platform.internal.iam.AccessReviewCampaign;
import dz.dnd.erp.platform.internal.iam.AccessReviewItem;
import dz.dnd.erp.platform.internal.iam.AccessReviewService;
import dz.dnd.erp.platform.internal.iam.SodExecutionRule;
import dz.dnd.erp.platform.internal.iam.SodOverride;
import dz.dnd.erp.platform.internal.iam.SodRule;
import dz.dnd.erp.platform.internal.iam.SodService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/sod")
@Tag(name = "Platform - Segregation of duties")
class SodController {

  record RuleDto(String code, String process, String description, String permissionA, String permissionB,
      String severity, boolean active) {
    static RuleDto of(SodRule r) {
      return new RuleDto(r.getCode(), r.getProcess(), r.getDescription(), r.getPermissionA(), r.getPermissionB(),
          r.getSeverity(), r.isActive());
    }
  }

  record ExecutionRuleDto(String code, String process, String description, boolean active) {
    static ExecutionRuleDto of(SodExecutionRule r) {
      return new ExecutionRuleDto(r.getCode(), r.getProcess(), r.getDescription(), r.isActive());
    }
  }

  record ExecutionRuleCommand(boolean active, String reason) {
  }

  record OverrideCommand(String username, String roleCode, ScopeType scopeType, String scopeValue,
      String justification, LocalDate validTo, List<String> ruleCodes) {
  }

  record DecisionCommand(boolean approve, String comment) {
  }

  record OverrideDto(UUID id, UUID userId, UUID roleId, String ruleCodes, String justification, String status,
      String requestedBy, String decidedBy, Instant decidedAt, LocalDate validTo) {
    static OverrideDto of(SodOverride o) {
      return new OverrideDto(o.getId(), o.getUserId(), o.getRoleId(), o.getRuleCodes(), o.getJustification(),
          o.getStatus().name(), o.getRequestedBy(), o.getDecidedBy(), o.getDecidedAt(), o.getValidTo());
    }
  }

  record CampaignCommand(String name) {
  }

  record CampaignDto(UUID id, String name, String status, String openedBy, String closedBy, Instant closedAt,
      String minutes) {
    static CampaignDto of(AccessReviewCampaign c) {
      return new CampaignDto(c.getId(), c.getName(), c.getStatus(), c.getOpenedBy(), c.getClosedBy(),
          c.getClosedAt(), c.getMinutes());
    }
  }

  record ItemDto(UUID id, String username, String roleCode, String scope, String reviewer, String conflicts,
      String decision, String decidedBy, String comment) {
    static ItemDto of(AccessReviewItem i) {
      return new ItemDto(i.getId(), i.getUsername(), i.getRoleCode(), i.getScope(), i.getReviewer(),
          i.getConflicts(), i.getDecision(), i.getDecidedBy(), i.getComment());
    }
  }

  record ItemDecision(String decision, String comment) {
  }

  private final SodService sod;
  private final AccessReviewService reviews;

  SodController(SodService sod, AccessReviewService reviews) {
    this.sod = sod;
    this.reviews = reviews;
  }

  @GetMapping("/rules")
  List<RuleDto> rules() {
    return sod.listRules().stream().map(RuleDto::of).toList();
  }

  @PutMapping("/rules/{code}")
  RuleDto saveRule(@PathVariable String code, @RequestBody RuleDto cmd) {
    return RuleDto.of(sod.saveRule(code, cmd.process(), cmd.description(), cmd.permissionA(), cmd.permissionB(),
        cmd.severity(), cmd.active()));
  }

  @GetMapping("/execution-rules")
  List<ExecutionRuleDto> executionRules() {
    return sod.executionRules().stream().map(ExecutionRuleDto::of).toList();
  }

  @PutMapping("/execution-rules/{code}")
  ExecutionRuleDto setExecutionRule(@PathVariable String code, @RequestBody ExecutionRuleCommand cmd) {
    return ExecutionRuleDto.of(sod.setExecutionRuleActive(code, cmd.active(), cmd.reason()));
  }

  @GetMapping("/overrides")
  List<OverrideDto> overrides() {
    return sod.listOverrides().stream().map(OverrideDto::of).toList();
  }

  @PostMapping("/overrides")
  @ResponseStatus(HttpStatus.CREATED)
  OverrideDto requestOverride(@RequestBody OverrideCommand cmd) {
    return OverrideDto.of(sod.requestOverride(cmd.username(), cmd.roleCode(),
        new Scope(cmd.scopeType(), cmd.scopeValue()), cmd.justification(), cmd.validTo(),
        cmd.ruleCodes() == null ? List.of() : cmd.ruleCodes()));
  }

  @PostMapping("/overrides/{id}/decision")
  OverrideDto decide(@PathVariable UUID id, @RequestBody DecisionCommand cmd) {
    return OverrideDto.of(sod.decideOverride(id, cmd.approve(), cmd.comment()));
  }

  @GetMapping("/reviews")
  List<CampaignDto> campaigns() {
    return reviews.campaigns().stream().map(CampaignDto::of).toList();
  }

  @PostMapping("/reviews")
  @ResponseStatus(HttpStatus.CREATED)
  CampaignDto open(@RequestBody CampaignCommand cmd) {
    return CampaignDto.of(reviews.open(cmd.name()));
  }

  @GetMapping("/reviews/{id}/items")
  List<ItemDto> items(@PathVariable UUID id) {
    return reviews.items(id).stream().map(ItemDto::of).toList();
  }

  @PostMapping("/reviews/items/{itemId}/decision")
  ItemDto decideItem(@PathVariable UUID itemId, @RequestBody ItemDecision cmd) {
    return ItemDto.of(reviews.decide(itemId, cmd.decision(), cmd.comment()));
  }

  @PostMapping("/reviews/{id}/close")
  CampaignDto close(@PathVariable UUID id) {
    return CampaignDto.of(reviews.close(id));
  }
}
