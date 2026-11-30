package dz.dnd.erp.platform.internal.web;

import dz.dnd.erp.platform.api.CurrentUser;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

  @GetMapping("/me")
  @Operation(summary = "Authenticated user profile and roles")
  CurrentUser me() {
    return users.require();
  }
}
