package dz.dnd.erp.platform.internal.exchange;

import static org.assertj.core.api.Assertions.assertThat;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.platform.PlatformTestFixtures;
import dz.dnd.erp.testsupport.Requirement;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ImportIT extends PlatformIntegrationTest {

  @Autowired
  ImportService imports;

  @Test
  @Requirement(value = "EXT-0439", partial = true)
  void simulationValidatesWithoutPersistingAndCommitIsIdempotent() {
    users.as(unique("admin"), "ERP_ADMIN");
    String a = unique("ART");
    String b = unique("ART");
    String c = unique("ART");
    byte[] csv = ("code;weight_kg\n" + a + ";12,5\n" + b + ";-3\n" + c + ";abc\n;4\n").getBytes(StandardCharsets.UTF_8);

    ImportJob simulation = imports.run("test-item", "articles.csv", csv, true, null);
    assertThat(simulation.getTotalRows()).isEqualTo(4);
    assertThat(simulation.getCreatedRows()).isEqualTo(1);
    assertThat(simulation.getRejectedRows()).isEqualTo(3);
    assertThat(PlatformTestFixtures.STORE).doesNotContainKey(a);
    assertThat(imports.rejections(simulation.getId())).extracting(ImportRejection::getRowNumber)
        .containsExactly(3, 4, 5);
    assertThat(imports.rejections(simulation.getId())).extracting(ImportRejection::getField)
        .containsExactly("weight_kg", "weight_kg", "code");

    ImportJob first = imports.run("test-item", "articles.csv", csv, false, null);
    assertThat(first.getCreatedRows()).isEqualTo(1);
    assertThat(PlatformTestFixtures.STORE).containsEntry(a, "12,5");

    ImportJob reload = imports.run("test-item", "articles.csv", csv, false, null);
    assertThat(reload.getCreatedRows()).isZero();
    assertThat(reload.getUnchangedRows()).as("idempotent reload").isEqualTo(1);
    assertThat(reload.getStatus()).isEqualTo("PARTIAL");
  }
}
