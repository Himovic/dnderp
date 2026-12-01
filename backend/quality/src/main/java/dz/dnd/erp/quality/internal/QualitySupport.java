package dz.dnd.erp.quality.internal;

import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.PageResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Shared helpers of the quality services: current user, rows, item labels, pages. */
@Component
class QualitySupport {

  private final JdbcTemplate jdbc;
  private final CurrentUserProvider users;
  private final ItemCatalog items;

  QualitySupport(JdbcTemplate jdbc, CurrentUserProvider users, ItemCatalog items) {
    this.jdbc = jdbc;
    this.users = users;
    this.items = items;
  }

  String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  Map<String, Object> row(String table, UUID id) {
    return jdbc.queryForList("SELECT * FROM quality." + table + " WHERE id = ?", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", table, id));
  }

  Map<String, Object> rowForUpdate(String table, UUID id) {
    return jdbc.queryForList("SELECT * FROM quality." + table + " WHERE id = ? FOR UPDATE", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", table, id));
  }

  Map<String, Object> describe(Map<String, Object> row) {
    Map<String, Object> m = new LinkedHashMap<>(row);
    Object item = row.get("item_id");
    if (item instanceof UUID id) {
      items.find(id).ifPresent(i -> {
        m.put("item_code", i.code());
        m.put("item_name", i.nameFr());
      });
    }
    return m;
  }

  static void requireText(String text, int min, String code) {
    if (text == null || text.trim().length() < min) {
      throw new BusinessException(code);
    }
  }

  PageResponse<Map<String, Object>> page(String select, String count, List<Object> args, int page, int size) {
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject(count, Long.class, args.toArray());
    List<Object> all = new java.util.ArrayList<>(args);
    all.add(s);
    all.add((long) p * s);
    return new PageResponse<>(jdbc.queryForList(select + " LIMIT ? OFFSET ?", all.toArray()).stream()
        .map(this::describe).toList(), p, s, total, (int) ((total + s - 1) / s));
  }
}
