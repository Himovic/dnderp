package dz.dnd.erp;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.core.domain.JavaClass;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RestController;

/** Project-wide architecture conventions (see CLAUDE.md). */
class ArchitectureRulesTest {

  static JavaClasses classes;

  @BeforeAll
  static void importClasses() {
    classes = new ClassFileImporter()
        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
        .importPackages("dz.dnd.erp");
  }

  @Test
  void noFloatingPointFieldsForMoneyOrQuantities() {
    noFields().that().areDeclaredInClassesThat().resideInAPackage("dz.dnd.erp..")
        .should().haveRawType(double.class).orShould().haveRawType(Double.class)
        .orShould().haveRawType(float.class).orShould().haveRawType(Float.class)
        .because("amounts and weights must use BigDecimal")
        .allowEmptyShould(true)
        .check(classes);
  }

  @Test
  void noFieldInjection() {
    noFields().should().beAnnotatedWith(Autowired.class)
        .because("constructor injection keeps components testable")
        .allowEmptyShould(true)
        .check(classes);
  }

  @Test
  void noLegacyDateApi() {
    noClasses().should().dependOnClassesThat().haveFullyQualifiedName("java.util.Date")
        .orShould().dependOnClassesThat().haveFullyQualifiedName("java.util.Calendar")
        .because("java.time is mandatory")
        .check(classes);
  }

  @Test
  void entitiesDeclareTheirModuleSchema() {
    classes().that().areAnnotatedWith(Entity.class)
        .and().resideOutsideOfPackage("org.springframework..")
        .should(declareSchemaOfTheirModule())
        .allowEmptyShould(true)
        .check(classes);
  }

  @Test
  void restControllersLiveInWebPackages() {
    classes().that().areAnnotatedWith(RestController.class)
        .should().resideInAPackage("..web..")
        .allowEmptyShould(true)
        .check(classes);
  }

  /** dz.dnd.erp.<module>.. entities must map to {@code @Table(schema = "<module>")}. */
  private static ArchCondition<JavaClass> declareSchemaOfTheirModule() {
    return new ArchCondition<>("declare @Table(schema) equal to their module name") {
      @Override
      public void check(JavaClass item, ConditionEvents events) {
        String module = item.getPackageName().split("\\.")[3];
        boolean ok = item.tryGetAnnotationOfType(Table.class)
            .map(t -> t.schema().equals(module)).orElse(false);
        events.add(new SimpleConditionEvent(item, ok,
            item.getName() + (ok ? " maps to schema " : " must map to schema ") + module));
      }
    };
  }
}
