package dz.dnd.erp.masterdata.internal;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.SearchProvider;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Global search contribution: items and partners matching code, name or NIF. */
@Component
class MasterdataSearch implements SearchProvider {

  private final JdbcTemplate jdbc;
  private final AccessControl access;

  MasterdataSearch(JdbcTemplate jdbc, AccessControl access) {
    this.jdbc = jdbc;
    this.access = access;
  }

  @Override
  public List<Hit> search(String query, int limit) {
    List<Hit> hits = new ArrayList<>();
    String like = "%" + query.toLowerCase(java.util.Locale.ROOT) + "%";
    if (access.has("masterdata:item:read")) {
      hits.addAll(jdbc.query("SELECT id, code, name_fr, status FROM masterdata.item WHERE lower(code) LIKE ? "
          + "OR lower(name_fr) LIKE ? ORDER BY code LIMIT ?", (rs, i) -> new Hit("Item", rs.getString("id"),
              rs.getString("code") + " — " + rs.getString("name_fr"), rs.getString("status"),
              "/masterdata/items/" + rs.getString("id")), like, like, limit));
    }
    if (access.has("masterdata:partner:read")) {
      hits.addAll(jdbc.query("SELECT id, code, legal_name, roles FROM masterdata.partner WHERE lower(code) LIKE ? "
          + "OR lower(legal_name) LIKE ? OR nif = ? ORDER BY code LIMIT ?", (rs, i) -> new Hit("Partner",
              rs.getString("id"), rs.getString("code") + " — " + rs.getString("legal_name"), rs.getString("roles"),
              "/masterdata/partners/" + rs.getString("id")), like, like, query, limit));
    }
    return hits;
  }
}
