package dz.dnd.erp.purchasing.internal;

import dz.dnd.erp.masterdata.ItemCatalog;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.PageResponse;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Shared helpers of the purchasing services (row access, account determination, paging). */
@Component
class PurchasingSupport {

  private final JdbcTemplate jdbc;
  private final ItemCatalog items;
  private final CurrentUserProvider users;

  PurchasingSupport(JdbcTemplate jdbc, ItemCatalog items, CurrentUserProvider users) {
    this.jdbc = jdbc;
    this.items = items;
    this.users = users;
  }

  String me() {
    return users.require().username();
  }

  static Timestamp now() {
    return Timestamp.from(Instant.now());
  }

  /** Row of a purchasing table, optionally locked; 404 when absent. */
  Map<String, Object> row(String table, UUID id, boolean lock) {
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM purchasing." + table + " WHERE id = ?"
        + (lock ? " FOR UPDATE" : ""), id);
    if (rows.isEmpty()) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", table, id);
    }
    return rows.get(0);
  }

  /** Receipt (stock or expense) account of an item: account category, then item type, then DEFAULT. */
  String receiptAccount(UUID itemId) {
    ItemCatalog.ItemView item = items.requireUsable(itemId);
    for (String key : new String[] {item.accountCategory(), item.type(), "DEFAULT"}) {
      if (key == null) {
        continue;
      }
      List<String> found = jdbc.queryForList("SELECT receipt_account FROM purchasing.account_determination "
          + "WHERE determination_key = ?", String.class, key);
      if (!found.isEmpty()) {
        return found.get(0);
      }
    }
    throw new BusinessException("PUR_ACCOUNT_DETERMINATION_MISSING", item.code());
  }

  /** Adds the item code to rows carrying an {@code item_id} (display). */
  List<Map<String, Object>> withItemCodes(List<Map<String, Object>> rows) {
    return rows.stream().map(r -> {
      Map<String, Object> m = new java.util.LinkedHashMap<>(r);
      Object itemId = r.get("item_id");
      if (itemId instanceof UUID id) {
        m.put("item_code", items.find(id).map(ItemCatalog.ItemView::code).orElse(null));
      }
      return m;
    }).toList();
  }

  PageResponse<Map<String, Object>> page(String countSql, String selectSql, int page, int size, Object... args) {
    int s = Math.min(Math.max(size, 1), 500);
    int p = Math.max(page, 0);
    long total = jdbc.queryForObject(countSql, Long.class, args);
    Object[] withPaging = java.util.Arrays.copyOf(args, args.length + 2);
    withPaging[args.length] = s;
    withPaging[args.length + 1] = (long) p * s;
    List<Map<String, Object>> rows = jdbc.queryForList(selectSql + " LIMIT ? OFFSET ?", withPaging);
    return new PageResponse<>(rows, p, s, total, (int) ((total + s - 1) / s));
  }

  static LocalDate date(Map<String, Object> row, String column) {
    Object v = row.get(column);
    return v == null ? null : ((java.sql.Date) v).toLocalDate();
  }

  static BigDecimal dec(Map<String, Object> row, String column) {
    Object v = row.get(column);
    return v == null ? BigDecimal.ZERO : (BigDecimal) v;
  }

  static void requireReason(String reason) {
    if (reason == null || reason.trim().length() < 10) {
      throw new BusinessException("REASON_REQUIRED");
    }
  }
}
