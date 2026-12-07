// The classes the Android build's scripts use (AndroidApiClassesCheck for engine-lint, AppVersion for app), with the
// tests that show they fail when they should. The root build script puts them on its classpath.
plugins {
    `java-library`
}

group = "nl.enadeag.carchargeplanner"

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
    options.encoding = "UTF-8"
}

dependencies {
    implementation(gradleApi())

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter.api)
    testImplementation(libs.junit.jupiter.params)
    testImplementation(libs.assertj.core)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}
