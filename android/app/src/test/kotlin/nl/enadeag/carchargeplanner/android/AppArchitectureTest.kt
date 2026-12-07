package nl.enadeag.carchargeplanner.android

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices
import org.junit.jupiter.api.Test

/** The few rules that keep the engine free of Android and the app's parts free of cycles (ADR 0001, ADR 0010). */
class AppArchitectureTest {

    // AGP puts each variant's local tests in folders such as debugUnitTest, which DoNotIncludeTests does not know
    private val classes = ClassFileImporter()
        .withImportOption(ImportOption { location -> !location.contains("UnitTest/") })
        .importPackages("nl.enadeag.carchargeplanner")

    @Test
    fun `the engine has no Android and no desktop`() {
        noClasses().that().resideInAPackage("..engine..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "android..", "androidx..", "javafx..", "java.awt..", "javax.swing..", "org.freedesktop..",
            )
            .check(classes)
    }

    @Test
    fun `the engine does not know its clients`() {
        noClasses().that().resideInAPackage("..engine..")
            .should().dependOnClassesThat().resideInAnyPackage("..android..", "..desktop..", "..platform..")
            .check(classes)
    }

    @Test
    fun `the app's parts have no cycles`() {
        slices().matching("nl.enadeag.carchargeplanner.android.(*)..").should().beFreeOfCycles().check(classes)
    }
}
