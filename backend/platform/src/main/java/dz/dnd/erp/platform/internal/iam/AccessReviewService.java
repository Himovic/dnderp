package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.Errors;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Access review campaign: extraction of every assignment with its SoD conflicts, decision per line by
 * the user's manager (or a security reviewer), closure with revocations and minutes (PV).
 */
@Service
@Transactional
public class AccessReviewService {

  private final AccessReviewCampaignRepository campaigns;
  private final AccessReviewItemRepository items;
  private final RoleAssignmentRepository assignments;
  private final UserAccountRepository accounts;
  private final AppRoleRepository roles;
  private final AuthorizationService authorization;
  private final AssignmentService assignmentService;
  private final SodService sod;
  private final AccessControl access;
  private final AuditTrail audit;
  private final Actors actors;

  AccessReviewService(AccessReviewCampaignRepository campaigns, AccessReviewItemRepository items,
      RoleAssignmentRepository assignments, UserAccountRepository accounts, AppRoleRepository roles,
      AuthorizationService authorization, AssignmentService assignmentService, SodService sod,
      AccessControl access, AuditTrail audit, Actors actors) {
    this.campaigns = campaigns;
    this.items = items;
    this.assignments = assignments;
    this.accounts = accounts;
    this.roles = roles;
    this.authorization = authorization;
    this.assignmentService = assignmentService;
    this.sod = sod;
    this.access = access;
    this.audit = audit;
    this.actors = actors;
  }

  public AccessReviewCampaign open(String name) {
    access.require("platform:accessreview:create");
    AccessReviewCampaign campaign = campaigns.save(new AccessReviewCampaign(name, actors.current()));
    LocalDate today = LocalDate.now();
    Map<UUID, AppRole> roleById = roles.findAll().stream().collect(Collectors.toMap(AppRole::getId, r -> r));
    for (RoleAssignment a : assignments.findByRevokedFalse()) {
      if (!a.isValidOn(today)) {
        continue;
      }
      UserAccount user = accounts.findById(a.getUserId()).orElse(null);
      AppRole role = roleById.get(a.getRoleId());
      if (user == null || role == null) {
        continue;
      }
      String conflicts = sod.analyse(authorization.grantsOf(user.getUsername(), today)).stream()
          .filter(c -> c.rolesA().contains(role.getCode()) || c.rolesB().contains(role.getCode()))
          .map(SodService.Conflict::ruleCode).collect(Collectors.joining(","));
      items.save(new AccessReviewItem(campaign.getId(), a.getId(), user.getUsername(), role.getCode(),
          a.scope().type() + "/" + a.scope().value(), user.getManagerUsername(), conflicts.isEmpty() ? null
              : conflicts));
    }
    audit.record("platform", "AccessReviewCampaign", campaign.getId(), "OPEN", null, Map.of("name", name));
    return campaign;
  }

  @Transactional(readOnly = true)
  public List<AccessReviewCampaign> campaigns() {
    access.require("platform:accessreview:read");
    return campaigns.findAllByOrderByCreatedAtDesc();
  }

  @Transactional(readOnly = true)
  public List<AccessReviewItem> items(UUID campaignId) {
    access.require("platform:accessreview:read");
    return items.findByCampaignIdOrderByUsernameAscRoleCodeAsc(campaignId);
  }

  /** KEEP or REVOKE, by the user's manager or by a holder of {@code platform:accessreview:validate}. */
  public AccessReviewItem decide(UUID itemId, String decision, String comment) {
    AccessReviewItem item = items.findById(itemId).orElseThrow(() -> Errors.notFound("AccessReviewItem", itemId));
    String me = actors.current();
    boolean isManager = me.equalsIgnoreCase(item.getReviewer());
    if (!isManager) {
      access.require("platform:accessreview:validate");
    }
    sod.assertDistinct("SOD_OVERRIDE_APPROVAL", item.getUsername(), me);
    if (!"KEEP".equals(decision) && !"REVOKE".equals(decision)) {
      throw new BusinessException("INVALID_DECISION", decision);
    }
    AccessReviewCampaign campaign = campaigns.findById(item.getCampaignId()).orElseThrow();
    if (!"OPEN".equals(campaign.getStatus())) {
      throw Errors.conflict("CAMPAIGN_CLOSED");
    }
    item.decide(decision, me, comment);
    return item;
  }

  public AccessReviewCampaign close(UUID campaignId) {
    access.require("platform:accessreview:validate");
    AccessReviewCampaign campaign = campaigns.findById(campaignId)
        .orElseThrow(() -> Errors.notFound("AccessReviewCampaign", campaignId));
    List<AccessReviewItem> lines = items.findByCampaignIdOrderByUsernameAscRoleCodeAsc(campaignId);
    long pending = lines.stream().filter(i -> i.getDecision() == null).count();
    if (pending > 0) {
      throw new BusinessException("ACCESS_REVIEW_INCOMPLETE", pending);
    }
    int revoked = 0;
    for (AccessReviewItem line : lines) {
      if ("REVOKE".equals(line.getDecision())) {
        RoleAssignment assignment = assignments.findById(line.getAssignmentId()).orElseThrow();
        if (!assignment.isRevoked()) {
          assignmentService.revokeInternal(assignment, "Revue des droits : " + campaign.getName());
          revoked++;
        }
      }
    }
    String minutes = minutes(campaign, lines, revoked);
    campaign.close(actors.current(), minutes);
    authorization.evictCurrent();
    audit.record("platform", "AccessReviewCampaign", campaignId.toString(), "CLOSE", null,
        Map.of("lines", lines.size(), "revoked", revoked), minutes, null);
    return campaign;
  }

  private String minutes(AccessReviewCampaign campaign, List<AccessReviewItem> lines, int revoked) {
    StringBuilder pv = new StringBuilder();
    pv.append("PROCÈS-VERBAL DE REVUE DES DROITS — ").append(campaign.getName()).append('\n')
        .append("Clôturé le ").append(LocalDate.now(ZoneId.of("Africa/Algiers"))
            .format(DateTimeFormatter.ISO_LOCAL_DATE)).append(" par ").append(actors.current()).append('\n')
        .append("Affectations revues : ").append(lines.size()).append(" — maintenues : ")
        .append(lines.stream().filter(i -> "KEEP".equals(i.getDecision())).count())
        .append(" — révoquées : ").append(revoked).append('\n')
        .append("Conflits SoD relevés : ").append(lines.stream().filter(i -> i.getConflicts() != null).count())
        .append("\n\n");
    for (AccessReviewItem i : lines) {
      pv.append("- ").append(i.getUsername()).append(" / ").append(i.getRoleCode()).append(" / ")
          .append(i.getScope()).append(" : ").append(i.getDecision()).append(" par ").append(i.getDecidedBy());
      if (i.getConflicts() != null) {
        pv.append(" [SoD ").append(i.getConflicts()).append(']');
      }
      if (i.getComment() != null) {
        pv.append(" — ").append(i.getComment());
      }
      pv.append('\n');
    }
    return pv.toString();
  }
}
