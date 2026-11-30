package dz.dnd.erp.platform.api;

import java.util.Optional;

/** Resolves the user bound to the current request or job. */
public interface CurrentUserProvider {

  Optional<CurrentUser> current();

  default CurrentUser require() {
    return current().orElseThrow(() -> new BusinessException(
        org.springframework.http.HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED"));
  }
}
