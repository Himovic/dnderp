package dz.dnd.erp.masterdata.internal.governance;

import dz.dnd.erp.platform.api.AccessControl;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Data governance dashboard (Annexe I): owners, completeness rates, duplicates. */
@Service
@Transactional(readOnly = true)
public class DataQualityService {

  private final JdbcTemplate jdbc;
  private final AccessControl access;

  DataQualityService(JdbcTemplate jdbc, AccessControl access) {
    this.jdbc = jdbc;
    this.access = access;
  }

  public Map<String, Object> dashboard(UUID companyId) {
    access.require("masterdata:governance:read");
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("owners", jdbc.queryForList("SELECT object_type, owner_role, mandatory_fields, governance_rule "
        + "FROM masterdata.data_owner ORDER BY object_type"));
    out.put("items", jdbc.queryForMap("""
        SELECT count(*) AS total,
               count(*) FILTER (WHERE status = 'ACTIVE') AS active,
               count(*) FILTER (WHERE status IN ('DRAFT', 'PENDING_VALIDATION')) AS pending,
               round(100.0 * avg((CASE WHEN family_id IS NOT NULL THEN 1 ELSE 0 END
                 + CASE WHEN shelf_life_days IS NOT NULL OR item_type IN ('SPARE_PART', 'SERVICE') THEN 1 ELSE 0 END
                 + CASE WHEN vat_code IS NOT NULL THEN 1 ELSE 0 END
                 + CASE WHEN account_category IS NOT NULL THEN 1 ELSE 0 END
                 + CASE WHEN EXISTS (SELECT 1 FROM masterdata.item_barcode b WHERE b.item_id = i.id) THEN 1 ELSE 0 END
               ) / 5.0), 1) AS completeness_pct
        FROM masterdata.item i WHERE company_id = ?
        """, companyId));
    out.put("itemDuplicates", jdbc.queryForObject("""
        SELECT count(*) FROM masterdata.item a JOIN masterdata.item b
          ON a.company_id = b.company_id AND a.id < b.id AND similarity(a.name_fr, b.name_fr) > 0.8
        WHERE a.company_id = ?
        """, Long.class, companyId));
    out.put("partners", jdbc.queryForMap("""
        SELECT count(*) AS total,
               count(*) FILTER (WHERE status = 'ACTIVE') AS active,
               round(100.0 * avg((CASE WHEN rc IS NOT NULL THEN 1 ELSE 0 END
                 + CASE WHEN nif IS NOT NULL THEN 1 ELSE 0 END
                 + CASE WHEN nis IS NOT NULL THEN 1 ELSE 0 END
                 + CASE WHEN EXISTS (SELECT 1 FROM masterdata.partner_address a WHERE a.partner_id = p.id)
                   THEN 1 ELSE 0 END
                 + CASE WHEN EXISTS (SELECT 1 FROM masterdata.partner_contact c WHERE c.partner_id = p.id)
                   THEN 1 ELSE 0 END
               ) / 5.0), 1) AS completeness_pct
        FROM masterdata.partner p WHERE company_id = ?
        """, companyId));
    out.put("partnerDuplicateNif", jdbc.queryForObject("SELECT count(*) FROM (SELECT nif FROM masterdata.partner "
        + "WHERE company_id = ? AND nif IS NOT NULL GROUP BY nif HAVING count(*) > 1) d", Long.class, companyId));
    out.put("bankAccountsPendingCallback", jdbc.queryForObject("SELECT count(*) FROM masterdata.partner_bank_account a"
        + " JOIN masterdata.partner p ON p.id = a.partner_id WHERE p.company_id = ? AND a.status = 'PENDING_CALLBACK'",
        Long.class, companyId));
    return out;
  }

  /** Completeness of one item (missing mandatory fields), used by the item form. */
  public List<String> missingItemFields(UUID itemId) {
    Map<String, Object> row = jdbc.queryForMap("SELECT family_id, shelf_life_days, vat_code, account_category, "
        + "item_type FROM masterdata.item WHERE id = ?", itemId);
    List<String> missing = new java.util.ArrayList<>();
    if (row.get("family_id") == null) {
      missing.add("familyId");
    }
    if (row.get("shelf_life_days") == null && !List.of("SPARE_PART", "SERVICE").contains(row.get("item_type"))) {
      missing.add("shelfLifeDays");
    }
    if (row.get("vat_code") == null) {
      missing.add("vatCode");
    }
    if (row.get("account_category") == null) {
      missing.add("accountCategory");
    }
    return missing;
  }

  static BigDecimal pct(long part, long total) {
    return total == 0 ? BigDecimal.valueOf(100) : BigDecimal.valueOf(100L * part).divide(BigDecimal.valueOf(total),
        1, java.math.RoundingMode.HALF_UP);
  }
}
