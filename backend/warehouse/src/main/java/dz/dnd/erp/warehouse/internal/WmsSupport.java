package dz.dnd.erp.warehouse.internal;

import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.PageResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class WmsSupport {

  private final JdbcTemplate jdbc;
  private final CurrentUserProvider users;

  WmsSupport(JdbcTemplate jdbc, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.users = users;
  }

  String me() {
    return users.current().map(u -> u.username()).orElse("system");
  }

  Map<String, Object> row(String table, UUID id, boolean lock) {
    return jdbc.queryForList("SELECT * FROM warehouse." + table + " WHERE id = ?" + (lock ? " FOR UPDATE" : ""), id)
        .stream().findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", table, id));
  }

  PageResponse<Map<String, Object>> page(String select, String from, String order, Object[] args, int page,
      int size) {
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject("SELECT count(*) " + from, Long.class, args);
    Object[] paged = Arrays.copyOf(args, args.length + 2);
    paged[args.length] = s;
    paged[args.length + 1] = (long) p * s;
    List<Map<String, Object>> rows = jdbc.queryForList(select + " " + from + " " + order + " LIMIT ? OFFSET ?", paged);
    return new PageResponse<>(rows, p, s, total, (int) ((total + s - 1) / s));
  }

  /** Item storage condition compatible with the temperature class of a location. */
  static boolean compatible(String storageCondition, String temperatureClass) {
    if (storageCondition == null || temperatureClass == null || storageCondition.equals(temperatureClass)) {
      return true;
    }
    List<String> dry = List.of("DRY", "AMBIENT");
    return dry.contains(storageCondition) && dry.contains(temperatureClass);
  }
}
