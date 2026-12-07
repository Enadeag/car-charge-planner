package nl.enadeag.carchargeplanner.engine;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** The few rules that keep the engine free of its clients and of any user interface (ADR 0001). */
@AnalyzeClasses(packages = "nl.enadeag.carchargeplanner.engine", importOptions = ImportOption.DoNotIncludeTests.class)
class EngineArchitectureTest {

    @ArchTest
    static final ArchRule engineHasNoUserInterfaceOrDesktopBus = noClasses()
            .should().dependOnClassesThat().resideInAnyPackage(
                    "javafx..", "java.awt..", "javax.swing..", "org.freedesktop..", "atlantafx..", "android..")
            .because("the engine also has to run on a machine without a desktop");

    @ArchTest
    static final ArchRule engineDoesNotKnowItsClients = noClasses()
            .should().dependOnClassesThat().resideInAnyPackage(
                    "nl.enadeag.carchargeplanner.desktop..", "nl.enadeag.carchargeplanner.platform..",
                    "nl.enadeag.carchargeplanner.android..");

    @ArchTest
    static final ArchRule noCyclesBetweenTheEnginesParts = slices()
            .matching("nl.enadeag.carchargeplanner.engine.(*)..")
            .should().beFreeOfCycles();
}
