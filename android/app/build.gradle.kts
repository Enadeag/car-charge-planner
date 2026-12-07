import com.android.build.api.artifact.SingleArtifact
import java.util.Locale
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// the example settings file of the docs, which a JVM test and an instrumented test read through the engine
val exampleConfig: File = file("../../docs/example-engine.json")

// What the logic tests need of their JVM. The app's slf4j provider
// writes to android.util.Log, which the local tests' android.jar only stubs: a call fails there, so the records of the
// engine and of the libraries go nowhere in these tests.
val logicTestProperties = mapOf("slf4j.provider" to "org.slf4j.helpers.NOP_FallbackServiceProvider")

// The languages of the texts: the plain values-<language> folders, such as values-nl, whose language is a real ISO 639
// one (so values-car, a car's UI mode, is none); region forms such as values-pt-rBR do not count.
fun languageFolders(res: File): List<String> = res.listFiles().orEmpty().map { it.name }
    .filter { it.startsWith("values-") && it.removePrefix("values-") in Locale.getISOLanguages() }
    .map { it.removePrefix("values-") }.sorted()

// The short commit of a CI build (BUILD_COMMIT, which android.yml sets to a pull request's head commit or the pushed
// commit), else "dev"; read as a provider, so the configuration cache sees the variable. An empty value counts as
// unset.
val debugBuildLabel: Provider<String> = providers.environmentVariable("BUILD_COMMIT")
    .filter { it.isNotEmpty() }.map { it.take(7) }.orElse("dev")

// Robolectric's Android for each SDK the tests run on, by SDK: Gradle downloads these jars, and the tests run with
// Robolectric offline, finding them in one folder by their Maven names, so Robolectric downloads nothing itself.
// RobolectricSdkJarsTest holds them to what Robolectric asks for; a test on an SDK left out here fails, as
// Robolectric finds no jar for it.
val robolectricSdkJars = mapOf(32 to libs.robolectric.android.sdk32, 33 to libs.robolectric.android.sdk33,
    36 to libs.robolectric.android.sdk36, 37 to libs.robolectric.android.sdk37)
// a configuration per SDK, as in one Gradle would keep only the newest version of the one module
val robolectricAndroid = robolectricSdkJars.map { (sdk, jar) ->
    val declared = configurations.dependencyScope("robolectricAndroid$sdk")
    project.dependencies.add(declared.name, jar)
    configurations.resolvable("robolectricAndroid${sdk}Jar") {
        extendsFrom(declared.get())
        isTransitive = false
    }
}
val robolectricJarsDir: Provider<Directory> = layout.buildDirectory.dir("robolectric-jars")
val robolectricJars = tasks.register<Sync>("robolectricJars") {
    from(robolectricAndroid)
    into(robolectricJarsDir)
}
val robolectricOffline: Provider<List<String>> = robolectricJarsDir.map {
    listOf("-Drobolectric.offline=true", "-Drobolectric.dependency.dir=${it.asFile}")
}

// The one version of the desktop and Android apps, <revision> in the root pom.xml (docs/dev/ci-and-releasing.md). The
// version code is major × 10000 + minor × 100 + patch, so it grows with every release: 0.9.0 is 900.
val (versionMajor, versionMinor, versionPatch) = providers.fileContents(layout.projectDirectory.file("../../pom.xml"))
    .asText.get().let { Regex("<revision>(\\d+)\\.(\\d{1,2})\\.(\\d{1,2})</revision>").find(it) }?.destructured
    ?: throw GradleException("<revision> in the root pom.xml is not X.Y.Z with a minor and patch version below 100")

android {
    namespace = "nl.enadeag.carchargeplanner.android"
    compileSdk {
        version = release(libs.versions.android.compile.sdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compile.minor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "io.github.enadeag.car_charge_planner"
        minSdk = libs.versions.android.min.sdk.get().toInt()
        targetSdk = 37
        versionName = "$versionMajor.$versionMinor.$versionPatch"
        versionCode = versionMajor.toInt() * 10_000 + versionMinor.toInt() * 100 + versionPatch.toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The debug build is signed with the project's public debug key (not secret: anyone can sign with it, so it proves
    // nothing about the owner); the release build stays unsigned here, as release.yml signs it (#272).
    // checkReleaseNotDebugSigned keeps the debug key off every build type other than debug. No git details in the
    // package.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        all {
            vcsInfo.include = false
        }
        // en-XA (longer, accented texts) and ar-XB (right to left) to try the screens with; never in a release.
        // An id of its own, so the debug build sits beside a release build on one phone, and a version name that shows
        // the commit on CI (BUILD_COMMIT) and "dev" elsewhere.
        debug {
            enableUnitTestCoverage = true
            isPseudoLocalesEnabled = true
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug+" + debugBuildLabel.get()
        }
        // R8 shrinks, but neither renames nor optimises, so the log's stack traces show the real files and lines
        // (docs/design/android/build.md, R8). The optimize file only because AGP refuses proguard-android.txt;
        // proguard-rules.pro switches optimising off.
        release {
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // The languages are the values-<code> folders and English, once: they decide the per-app language list
    // (the generated locales_config.xml, which the manifest gets by itself) and keep libraries' other languages out.
    androidResources {
        generateLocaleConfig = true
        localeFilters += listOf("en") + languageFolders(file("src/main/res"))
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // the engine calls Stream.toList, URLEncoder.encode with a Charset and Duration.toSeconds, toSecondsPart and
        // toNanosPart, which Android 10 lacks (ADR 0010)
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        // BuildConfig.DEBUG sets how much the app logs (LogcatServiceProvider)
        buildConfig = true
    }

    // Google's encrypted dependency list is of no use outside Play
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        abortOnError = true
        error += "NewApi"
        // a text missing or left over in a language, a placeholder that does not match, a plural without its forms
        error += listOf("MissingTranslation", "ExtraTranslation", "StringFormatMatches", "StringFormatInvalid",
            "StringFormatCount", "MissingQuantity", "UnusedQuantity", "ImpliedQuantity")
    }

    // SunnyDayPlan, the plan of a made-up sunny day, for the JVM tests and the instrumented tests alike
    sourceSets {
        getByName("test").kotlin.directories.add("src/sharedTest/kotlin")
        getByName("androidTest").kotlin.directories.add("src/sharedTest/kotlin")
    }

    testOptions {
        // Robolectric gives the screens' tests the app's resources, as the build merges them
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.useJUnitPlatform()
            // coverage of what Robolectric runs: its own class loader loads the app's classes without a location
            it.extensions.configure<JacocoTaskExtension> {
                isIncludeNoLocationClasses = true
                excludes = listOf("jdk.internal.*")
            }
            // Robolectric's Android 17 (SDK 37) reaches into the JDK's file descriptors, which JDK 21 keeps closed
            it.jvmArgs("--add-opens=java.base/jdk.internal.access=ALL-UNNAMED")
            it.systemProperties(logicTestProperties)
            // StringsResourcesTest reads the resources and the language list that the release build hands Android,
            // as the build makes it. AGP has no public handle on that file's folder, so the task's output is used.
            val localeConfig = files(tasks.named("generateReleaseLocaleConfig").map { task -> task.outputs.files })
            it.inputs.dir("src/main/res").withPropertyName("resources")
            it.inputs.files(localeConfig).withPropertyName("localeConfig")
            val example = exampleConfig.absolutePath
            it.inputs.file(example).withPropertyName("exampleConfig").withPathSensitivity(PathSensitivity.NONE)
            it.jvmArgumentProviders.add(CommandLineArgumentProvider {
                listOf("-Drelease.locale.config.dir=${localeConfig.singleFile}", "-Dexample.config=$example")
            })
            it.inputs.files(robolectricJars).withPropertyName("robolectricJars")
                .withPathSensitivity(PathSensitivity.NAME_ONLY)
            val offline = robolectricOffline
            it.jvmArgumentProviders.add(CommandLineArgumentProvider { offline.get() })
            it.systemProperty("robolectric.sdk.jars", robolectricSdkJars.entries.joinToString(",") { (sdk, jar) ->
                jar.get().let { library -> "$sdk=${library.group}:${library.name}:${library.version}" }
            })
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

/** Puts one file, under its own name, in the instrumented tests' assets, such as the docs' example settings file. */
abstract class TestAssetFile : DefaultTask() {

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val source: RegularFileProperty

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @TaskAction
    fun copy() {
        val file = source.get().asFile
        file.copyTo(assets.get().file(file.name).asFile, overwrite = true)
    }
}

val exampleConfigAsset = tasks.register<TestAssetFile>("exampleConfigAsset") {
    source = exampleConfig
}


/**
 * Puts the licence texts in the assets' licences/ (#331), as they are: the app's own (NOTICE, LICENSE,
 * ADDITIONAL-TERMS.md) and those of android/legal, with the index.txt the screen of the licences reads (LicenceIndex):
 * NOTICE's copyright line, then one line per text, in that order, with its title, its first line.
 */
abstract class LicenceAssets : DefaultTask() {

    /** NOTICE, LICENSE and ADDITIONAL-TERMS.md, in this order. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val own: ConfigurableFileCollection

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val legal: DirectoryProperty

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @TaskAction
    fun copy() {
        val folder = assets.get().dir("licences").asFile
        folder.deleteRecursively()
        folder.mkdirs()
        val notice = own.files.first().readLines()
        val index = StringBuilder("copyright\t${notice.first { it.startsWith("Copyright") }}\n")
        for (file in own.files + legal.get().asFile.listFiles().orEmpty().sortedBy { it.name }) {
            val title = when (file.name) {
                "NOTICE" -> notice.first() + " (GPL-3.0-or-later)"
                "LICENSE" -> "GNU General Public License, version 3"
                else -> file.useLines { it.first() }.removePrefix("# ")
            }
            file.copyTo(folder.resolve(file.name))
            index.append("part\t${file.name}\t$title\n")
        }
        folder.resolve("index.txt").writeText(index.toString())
    }
}

val licenceAssets = tasks.register<LicenceAssets>("licenceAssets") {
    own.from(file("../../NOTICE"), file("../../LICENSE"), file("../../ADDITIONAL-TERMS.md"))
    legal = file("../legal")
}

/**
 * Fails when a build type other than debug (release, or any later one) is signed with the debug key: by its effective
 * signing config being the debug one (the build type's own, else the first product flavor's that sets one, else the
 * default config's), or by a keystore file whose bytes are those of debug.keystore. It does not see a
 * re-exported copy of the key with other bytes, nor signing set after the DSL is final (the Variant API,
 * `android.injected.signing.*`). It has no outputs, so it runs every time.
 */
abstract class ReleaseSigningCheck : DefaultTask() {

    /** The signing config's name by build type; a build type without one is left out. */
    @get:Input
    abstract val signingNames: MapProperty<String, String>

    /** The keystore files of the non-debug build types' signing configs. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val keystores: ConfigurableFileCollection

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val debugKeystore: RegularFileProperty

    @TaskAction
    fun check() {
        val debug = debugKeystore.get().asFile.readBytes()
        val byName = signingNames.get().filterValues { it == "debug" }.keys
        val byBytes = keystores.files.filter { it.isFile && it.readBytes().contentEquals(debug) }
        if (byName.isNotEmpty() || byBytes.isNotEmpty()) {
            throw GradleException("A build type other than debug is signed with the debug key (signing config " +
                "'debug' on $byName, keystore copies of it: $byBytes): give it a key of its own, not the debug key")
        }
    }
}

val checkReleaseNotDebugSigned = tasks.register<ReleaseSigningCheck>("checkReleaseNotDebugSigned") {
    debugKeystore = layout.projectDirectory.file("debug.keystore")
}
tasks.named("check") { dependsOn(checkReleaseNotDebugSigned) }

androidComponents {
    finalizeDsl { dsl ->
        // the signing config a build type ends up with: its own, else the first product flavor's that sets one (in the
        // order of the flavor dimensions), else the default config's
        val dimensions = dsl.flavorDimensions
        val flavors = dsl.productFlavors.sortedBy { dimensions.indexOf(it.dimension) }
        val signed = dsl.buildTypes.filter { it.name != "debug" }.mapNotNull { type ->
            val effective = type.signingConfig ?: flavors.firstNotNullOfOrNull { it.signingConfig }
                ?: dsl.defaultConfig.signingConfig
            effective?.let { type.name to it }
        }
        checkReleaseNotDebugSigned.configure {
            signingNames.putAll(signed.associate { (type, signing) -> type to signing.name })
            keystores.from(signed.mapNotNull { (_, signing) -> signing.storeFile })
        }
    }
    onVariants { variant ->
        // every build of a type other than debug (assembleRelease, bundleRelease) needs the signing guard too
        if (variant.buildType != "debug") {
            val preBuild = "pre" + variant.name.replaceFirstChar { it.uppercase() } + "Build"
            tasks.matching { it.name == preBuild }.configureEach {
                dependsOn(checkReleaseNotDebugSigned)
            }
        }
        variant.sources.assets?.addGeneratedSourceDirectory(licenceAssets, LicenceAssets::assets)
        variant.androidTest?.sources?.assets?.addGeneratedSourceDirectory(exampleConfigAsset, TestAssetFile::assets)
        // MergedManifestTest reads the release build's manifest, with what the libraries add to it
        if (variant.name == "release") {
            val manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
            tasks.withType<Test>().named { it == "testDebugUnitTest" }.configureEach {
                inputs.file(manifest).withPropertyName("releaseManifest")
                jvmArgumentProviders.add(CommandLineArgumentProvider {
                    listOf("-Drelease.manifest=${manifest.get().asFile}")
                })
            }
        }
        // LicencesInTheApkTest reads the debug APK as the build packs it
        if (variant.name == "debug") {
            val apk = variant.artifacts.get(SingleArtifact.APK)
            tasks.withType<Test>().named { it == "testDebugUnitTest" }.configureEach {
                inputs.dir(apk).withPropertyName("apk")
                jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dapk.dir=${apk.get().asFile}") })
            }
        }
    }
}

dependencies {
    implementation(project(":engine"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core)
    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime)
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)

    // the engine's contract tests, with JUnit and AssertJ, for the Android implementations of its seams
    testImplementation(testFixtures(project(":engine")))
    // the rules that keep the engine free of Android and the app's packages free of cycles (AppArchitectureTest)
    testImplementation(libs.archunit)
    testImplementation(libs.kotlinx.coroutines.test)
    // the screens' tests: JUnit 4 on Robolectric, run by the vintage engine beside the JUnit 5 tests
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.compose.ui.test.junit4)
    // above the 3.5.0 that Compose's test rule brings: on Android 17 (SDK 37) that one looks up
    // InputManager.getInstance(), which Android 17 removed, and the screen tests fail (#321)
    testImplementation(libs.androidx.test.espresso.core)
    testImplementation(libs.work.testing)
    testRuntimeOnly(libs.junit.vintage.engine)
    // Compose's test manifest, for the screens' tests; it puts an exported empty activity in the debug APK only
    debugImplementation(libs.compose.ui.test.manifest)

    // AndroidX Test's runner, core and JUnit 4 rules, for the instrumented tests on a device or emulator (the release's
    // emulator job)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.junit)
}

/**
 * The floor of the unit tests' coverage (CONTRIBUTING.md, Coverage): JaCoCo's report of `:app`, as AGP makes it from
 * what the JVM tests and the Robolectric tests ran, must cover at least [lines] of its lines and [branches] of its
 * branches, in percent.
 */
abstract class CoverageFloor : DefaultTask() {

    @get:InputFile
    abstract val report: RegularFileProperty

    @get:Input
    abstract val lines: Property<Int>

    @get:Input
    abstract val branches: Property<Int>

    @TaskAction
    fun check() {
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        factory.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true)
        // JaCoCo's report names its DTD, which the check does not need
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        val children = factory.newDocumentBuilder().parse(report.get().asFile).documentElement.childNodes
        val shares = mutableMapOf<String, Double>()
        for (i in 0 until children.length) {
            val counter = children.item(i) as? org.w3c.dom.Element ?: continue
            if (counter.tagName != "counter") continue
            val missed = counter.getAttribute("missed").toDouble()
            val covered = counter.getAttribute("covered").toDouble()
            shares[counter.getAttribute("type")] = 100 * covered / (missed + covered)
        }
        val failures = listOf("LINE" to lines.get(), "BRANCH" to branches.get()).mapNotNull { (type, floor) ->
            val share = shares[type] ?: throw GradleException("the coverage report has no $type counter")
            logger.lifecycle("%s coverage of the unit tests: %.1f %% (floor %d %%)"
                .format(type.lowercase(), share, floor))
            if (share < floor) "%s coverage is %.1f %%, below the floor of %d %%".format(type.lowercase(), share, floor)
            else null
        }
        if (failures.isNotEmpty()) throw GradleException(failures.joinToString("; "))
    }
}

// a point or two below what was measured when it was set (98.3 % of the lines, 85.4 % of the branches)
val checkCoverage = tasks.register<CoverageFloor>("checkCoverage") {
    dependsOn("createDebugUnitTestCoverageReport")
    report.set(layout.buildDirectory.file("reports/coverage/test/debug/report.xml"))
    lines.set(97)
    branches.set(83)
}

tasks.named("check") { dependsOn(checkCoverage) }
