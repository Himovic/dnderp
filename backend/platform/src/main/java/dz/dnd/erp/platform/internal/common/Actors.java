package dz.dnd.erp.platform.internal.common;

import dz.dnd.erp.platform.api.CurrentUser;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import org.springframework.stereotype.Component;

/** Username of the current actor ("system" for batch jobs). */
@Component
public class Actors {

  private final CurrentUserProvider users;

  public Actors(CurrentUserProvider users) {
    this.users = users;
  }

  public String current() {
    return users.current().map(CurrentUser::username).orElse("system");
  }
}
