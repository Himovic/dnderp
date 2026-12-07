package dz.dnd.erp.platform.internal.web;

import dz.dnd.erp.platform.api.CurrentUser;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "Platform - Session")
class MeController {

  private final CurrentUserProvider users;

  MeController(CurrentUserProvider users) {
    this.users = users;
  }

  /** Keycloak marker of the conditional OTP flow: an authentication constraint, not a business role. */
  static final String MFA_MARKER = "MFA_REQUIRED";

  @GetMapping("/me")
  @Operation(summary = "Authenticated user profile and business roles")
  CurrentUser me() {
    CurrentUser user = users.require();
    Set<String> roles = new LinkedHashSet<>(user.roles());
    roles.remove(MFA_MARKER);
    return new CurrentUser(user.subject(), user.username(), user.displayName(), user.email(), roles,
        user.locale());
  }
}
