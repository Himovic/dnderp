package dz.dnd.erp;

import dz.dnd.erp.testsupport.Requirement;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/** Verifies module boundaries (no cycles, no access to other modules' internals). */
class ModularityTest {

  static final ApplicationModules MODULES = ApplicationModules.of(ErpApplication.class);

  @Test
  @Requirement(value = "EXT-0442", partial = true)
  void modulesRespectTheirBoundaries() {
    MODULES.verify();
  }

  @Test
  @Requirement(value = "EXT-0442", partial = true)
  void writesModuleDocumentation() {
    new Documenter(MODULES, Documenter.Options.defaults().withOutputFolder("target/modulith-docs"))
        .writeModulesAsPlantUml()
        .writeIndividualModulesAsPlantUml()
        .writeModuleCanvases();
  }
}
