package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.PermissionCatalog;
import dz.dnd.erp.platform.api.PermissionDefinition;
import java.util.List;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Synchronises the permission catalogue declared by every module at start-up. */
@Component
class PermissionCatalogSynchronizer {

  private final List<PermissionCatalog> catalogs;
  private final PermissionRepository permissions;

  PermissionCatalogSynchronizer(List<PermissionCatalog> catalogs, PermissionRepository permissions) {
    this.catalogs = catalogs;
    this.permissions = permissions;
  }

  @EventListener(ApplicationReadyEvent.class)
  @Transactional
  public void synchronise() {
    for (PermissionCatalog catalog : catalogs) {
      for (PermissionDefinition def : catalog.permissions()) {
        permissions.findById(def.code()).ifPresentOrElse(p -> p.describe(def.description()),
            () -> permissions.save(new Permission(def.code(), def.module(), def.description())));
      }
    }
  }
}
