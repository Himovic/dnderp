package dz.dnd.erp.masterdata;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.platform.internal.exchange.ImportJob;
import dz.dnd.erp.platform.internal.exchange.ImportService;
import dz.dnd.erp.testsupport.Requirement;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class MasterdataImportIT extends MasterdataIntegrationTest {

  @Autowired
  ImportService imports;

  @Test
  @Requirement(value = {"EXT-0439", "EXT-0136"}, partial = true)
  void itemMigrationFileWithRejectionsIsIdempotent() {
    UUID company = newCompany();
    users.as(unique("ku"), "KEY_USER_INVENTORY", "ERP_ADMIN");
    String csv = """
        code;name_fr;type;stock_uom;catch_weight;nominal_weight_kg;tolerance_pct;storage;shelf_life_days;shelf_life_type
        BAV-01;Bavette d'aloyau;CUT;COL;true;2,5;8;FRESH;10;DLC
        GIG-01;Gigot d'agneau;CUT;PCE;true;;8;FRESH;8;DLC
        HV-01;Haricots verts surgelés 1 kg;FINISHED;PCE;false;1;;FROZEN;540;DDM
        XX-01;Article inconnu;MYSTERY;PCE;false;;;DRY;;
        """;
    byte[] bytes = csv.getBytes(StandardCharsets.UTF_8);
    ImportJob simulation = imports.run("masterdata.item", "articles.csv", bytes, true, company);
    assertThat(simulation.getCreatedRows()).isEqualTo(2);
    assertThat(simulation.getRejectedRows()).isEqualTo(2);
    ImportJob first = imports.run("masterdata.item", "articles.csv", bytes, false, company);
    assertThat(first.getCreatedRows()).isEqualTo(2);
    assertThat(imports.rejections(first.getId())).extracting(r -> r.getMessage())
        .anyMatch(m -> m.contains("ITEM_NOMINAL_WEIGHT_REQUIRED")).anyMatch(m -> m.contains("ITEM_TYPE_INVALID"));
    ImportJob again = imports.run("masterdata.item", "articles.csv", bytes, false, company);
    assertThat(again.getUnchangedRows()).isEqualTo(2);
    assertThat(again.getCreatedRows()).isZero();
  }
}
