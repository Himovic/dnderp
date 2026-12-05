package dz.dnd.erp.hr.internal;

import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.PageResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Shared helpers of the HR services. */
@Component
class HrSupport {

  private final JdbcTemplate jdbc;
  private final CurrentUserProvider users;

  HrSupport(JdbcTemplate jdbc, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.users = users;
  }

  String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  Map<String, Object> row(String table, UUID id) {
    return jdbc.queryForList("SELECT * FROM hr." + table + " WHERE id = ?", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", table, id));
  }

  Map<String, Object> lock(String table, UUID id) {
    return jdbc.queryForList("SELECT * FROM hr." + table + " WHERE id = ? FOR UPDATE", id).stream().findFirst()
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", table, id));
  }

  static void requireText(String text, int min, String code) {
    if (text == null || text.trim().length() < min) {
      throw new BusinessException(code);
    }
  }

  static void requireStatus(Map<String, Object> row, String... statuses) {
    if (!List.of(statuses).contains(row.get("status"))) {
      Object ref = row.containsKey("number") ? row.get("number") : row.containsKey("matricule") ? row.get("matricule")
          : row.get("id");
      throw new BusinessException(HttpStatus.CONFLICT, "HR_STATUS_INVALID", ref, row.get("status"));
    }
  }

  PageResponse<Map<String, Object>> page(String select, String count, List<Object> args, int page, int size) {
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject(count, Long.class, args.toArray());
    List<Object> all = new ArrayList<>(args);
    all.add(s);
    all.add((long) p * s);
    return new PageResponse<>(jdbc.queryForList(select + " LIMIT ? OFFSET ?", all.toArray()), p, s, total,
        (int) ((total + s - 1) / s));
  }
}
