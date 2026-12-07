package nl.enadeag.carchargeplanner.engine;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** The tests' own rule: they never read the owner's real home or environment. */
@AnalyzeClasses(packages = "nl.enadeag.carchargeplanner", importOptions = ImportOption.OnlyIncludeTests.class)
class EngineTestCodeArchitectureTest {

    @ArchTest
    static final ArchRule testsDoNotReadTheRealHomeOrEnvironment = noClasses()
            .that(DescribedPredicate.describe("do not start a JVM",
                    type -> type.getDirectDependenciesFromSelf().stream()
                            .noneMatch(dependency -> dependency.getTargetClass().isEquivalentTo(ProcessBuilder.class))))
            .should().callMethod(System.class, "getProperty", String.class)
            .orShould().callMethod(System.class, "getProperty", String.class, String.class)
            .orShould().callMethod(System.class, "getProperties")
            .orShould().callMethod(System.class, "getenv")
            .orShould().callMethod(System.class, "getenv", String.class)
            .because("a test works in a folder of its own and is handed what it needs; only a test that starts a JVM "
                    + "may read a property, to find that JVM and its class path");
}
