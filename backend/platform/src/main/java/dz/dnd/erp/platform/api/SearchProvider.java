package dz.dnd.erp.platform.api;

import java.util.List;

/** SPI of the global search bar: each module contributes hits the current user may see. */
public interface SearchProvider {

  record Hit(String entityType, String id, String label, String detail, String link) {
  }

  List<Hit> search(String query, int limit);
}
