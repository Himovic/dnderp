package dz.dnd.erp.platform.internal.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.Scope;
import dz.dnd.erp.platform.api.ScopeType;
import dz.dnd.erp.platform.api.SegregationOfDuties;
import dz.dnd.erp.testsupport.Requirement;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class IamIT extends PlatformIntegrationTest {

  @Autowired
  AccessControl access;
  @Autowired
  AssignmentService assignments;
  @Autowired
  SodService sod;
  @Autowired
  SegregationOfDuties segregation;
  @Autowired
  UserService userService;
  @Autowired
  AccessReviewService reviews;

  @Test
  @Requirement({"DSI-160", "EXT-0403", "EXT-0404"})
  void rbacGrantsOnlyTheRolePermissions() {
    users.as(unique("buyer"), "BUYER");
    assertThat(access.has("purchasing:order:create")).isTrue();
    assertThat(access.has("purchasing:order:read")).isTrue();
    assertThat(access.has("treasury:payment:validate")).isFalse();
    assertThat(access.has("platform:user:admin")).isFalse();
    assertThatThrownBy(() -> access.require("treasury:payment:validate"))
        .isInstanceOf(BusinessException.class).hasMessage("ACCESS_DENIED");
  }

  @Test
  @Requirement(value = {"DSI-160", "EXT-0404"}, partial = true)
  void assignmentsAreLimitedToTheirPerimeter() {
    String sec = unique("sec");
    String user = unique("site-user");
    users.ensure(user);
    users.as(sec, "SECURITY_ADMIN");
    assignments.assign(user, "STOREKEEPER", new Scope(ScopeType.SITE, "CORSO"), null, null);
    users.as(user);
    assertThat(access.has("inventory:movement:create", new Scope(ScopeType.SITE, "CORSO"))).isTrue();
    assertThat(access.has("inventory:movement:create", new Scope(ScopeType.SITE, "BOUDOUAOU"))).isFalse();
  }

  @Test
  @Requirement({"DSI-159", "EXT-0400", "EXT-0401"})
  void expiredUsersAndAssignmentsGrantNothing() {
    String sec = unique("sec");
    String temp = unique("temp");
    users.ensure(temp);
    users.as(sec, "SECURITY_ADMIN");
    assignments.assign(temp, "AUDITOR", Scope.GLOBAL, LocalDate.now().minusDays(10), LocalDate.now().minusDays(1));
    users.as(temp);
    assertThat(access.has("finance:journal:read")).isFalse();

    users.as(sec);
    assignments.assign(temp, "AUDITOR", Scope.GLOBAL, null, null);
    users.as(temp);
    assertThat(access.has("finance:journal:read")).isTrue();

    users.as(sec);
    userService.update(temp, new UserService.UserCommand(temp, temp, null, null, LocalDate.now().minusYears(1),
        LocalDate.now().minusDays(1), true, "fr"));
    users.as(temp);
    assertThat(access.has("finance:journal:read")).as("account validity ended").isFalse();
  }

  @Test
  @Requirement({"DSI-160", "EXT-0404"})
  void sodBlocksIncompatibleRoleAtAssignment() {
    String sec = unique("sec");
    String target = unique("multi");
    users.ensure(target, "BUYER");
    users.as(sec, "SECURITY_ADMIN");
    assertThat(assignments.simulate(target, "STOREKEEPER", Scope.GLOBAL))
        .extracting(SodService.Conflict::ruleCode).contains("SOD_P2P_2");
    assertThatThrownBy(() -> assignments.assign(target, "STOREKEEPER", Scope.GLOBAL, null, null))
        .isInstanceOf(BusinessException.class).hasMessage("SOD_CONFLICT");
  }

  @Test
  @Requirement({"DSI-160", "EXT-0404", "EXT-0405"})
  void blockingConflictNeedsOverrideApprovedByAnotherSecurityAdmin() {
    String requester = unique("sec-a");
    String approver = unique("sec-b");
    String target = unique("override");
    users.ensure(target, "BUYER");
    users.ensure(approver, "SECURITY_ADMIN");
    users.as(requester, "SECURITY_ADMIN");
    SodOverride override = sod.requestOverride(target, "STOREKEEPER", Scope.GLOBAL,
        "Intérim magasin pendant les congés du titulaire (2 semaines)", LocalDate.now().plusDays(14),
        List.of("SOD_P2P_2"));
    assertThatThrownBy(() -> sod.decideOverride(override.getId(), true, "ok"))
        .isInstanceOf(BusinessException.class).hasMessage("SOD_SOD_OVERRIDE_APPROVAL");

    users.as(approver);
    sod.decideOverride(override.getId(), true, "Validé, revue à J+14");
    users.as(requester);
    var result = assignments.assign(target, "STOREKEEPER", Scope.GLOBAL, null, LocalDate.now().plusDays(14));
    assertThat(result.assignment().getSodOverrideId()).isEqualTo(override.getId());
  }

  @Test
  @Requirement({"DSI-160", "EXT-0404"})
  void ssoRolesInConflictAreNotImportedAtFirstLogin() {
    String user = unique("sso");
    users.as(user, "BUYER", "STOREKEEPER");
    assertThat(access.hasRole("BUYER") ^ access.hasRole("STOREKEEPER"))
        .as("only one of two conflicting SSO roles is imported").isTrue();
  }

  @Autowired
  RoleService roleService;

  @Test
  @Requirement("EXT-0404")
  void everyDeliveredRoleIsFreeOfBlockingConflictsOnItsOwn() {
    users.as(unique("sec"), "SECURITY_ADMIN");
    for (AppRole role : roleService.list()) {
      List<SodService.Conflict> conflicts = sod.analyse(List.of(new Grant(role.getCode(), role.getPatterns(),
          Scope.GLOBAL)));
      assertThat(conflicts).as(role.getCode()).noneMatch(SodService.Conflict::blocking);
    }
  }

  @Test
  @Requirement("EXT-0404")
  void executionSodRefusesSameActor() {
    segregation.assertDistinct("P2P_INVOICE_BAP", "amina", "karim");
    assertThatThrownBy(() -> segregation.assertDistinct("P2P_INVOICE_BAP", "amina", "AMINA"))
        .isInstanceOf(BusinessException.class).hasMessage("SOD_P2P_INVOICE_BAP");
  }

  @Test
  @Requirement({"SCE-041", "EXT-0402", "EXT-0405"})
  void accessReviewCampaignRevokesAndProducesMinutes() {
    String sec = unique("sec");
    String reviewer = unique("rev");
    String reviewed = unique("revd");
    users.ensure(reviewed, "AUDITOR");
    users.ensure(reviewer, "SECURITY_ADMIN");
    users.as(sec, "SECURITY_ADMIN");
    AccessReviewCampaign campaign = reviews.open(unique("Revue"));
    List<AccessReviewItem> items = reviews.items(campaign.getId());
    assertThat(items).isNotEmpty();
    for (AccessReviewItem item : items) {
      users.as(item.getUsername().equals(sec) ? reviewer : sec);
      reviews.decide(item.getId(), item.getUsername().equals(reviewed) ? "REVOKE" : "KEEP", "revue annuelle");
    }
    users.as(sec);
    AccessReviewCampaign closed = reviews.close(campaign.getId());
    assertThat(closed.getStatus()).isEqualTo("CLOSED");
    assertThat(closed.getMinutes()).contains("PROCÈS-VERBAL").contains(reviewed + " / AUDITOR");
    users.as(reviewed);
    assertThat(access.hasRole("AUDITOR")).isFalse();
  }
}
