# The Android app

The Android app ([ADR 0010](../adr/0010-android-app.md)) is built with Gradle in `android/`, apart from Maven. Gradle runs on a JDK 21 (`JAVA_HOME`); the engine is still compiled with `--release 17`. The build needs the Android SDK with the platform and build-tools the version catalog names, which Android Studio installs: name its folder in `sdk.dir` in `android/local.properties` (git ignores the file) or in `ANDROID_HOME`. The reasons behind the build are in [design/android/build.md](../design/android/build.md).

Every version the build uses is in `android/gradle/libs.versions.toml`; the engine's libraries have the same versions as in `pom.xml` (see [Dependencies](ci-and-releasing.md#dependencies)), and the app's version is `<revision>` in the root `pom.xml`. Plugins and libraries come only from Google's repository and Maven Central; a plugin found only on the Gradle Plugin Portal brings it back in its own pull request, with the reason. A Gradle update (`./gradlew wrapper --gradle-version …`, twice) changes `gradlew`, `gradlew.bat`, `gradle-wrapper.jar` and the `distributionSha256Sum`.

```bash
cd android && ./gradlew check assembleDebug    # build, lint and test; the APK is app/build/outputs/apk/debug/app-debug.apk
```

`check` runs the app's tests on the JVM, lint, and the build's own checks:

- `:engine` compiles `engine/src/main/java` as it is, with the engine's contract tests (`HttpGetContractTest`, `KeychainContractTest`, `FilePrivacyContractTest`) as test fixtures the app's tests extend. A contract test that comes to need a helper gets it added to the list in `android/engine/build.gradle.kts`.
- `:engine-lint` compiles the engine's sources once more as an Android library, because Lint skips `NewApi` in a plain Java module. `NewApi` catches a method Android 10 lacks and desugaring does not add; `checkAndroidApiClasses` (in `android/build-logic/`) catches a `java.*` class no Android version has, such as `ProcessHandle`. A method no Android version has is seen by neither: the emulator tests and the phone check before a release are the backstop.
- `licenceAssets` copies `android/legal`, with `NOTICE`, `LICENSE` and `ADDITIONAL-TERMS.md`, into the APK for Settings' Open source licences; `LicencesInTheApkTest` reads the debug APK, which `check` therefore builds. What goes in `android/legal` is in [Licence files](ci-and-releasing.md#licence-files).
- An icon from outside `material-icons-core` is copied into `ui/settings/SettingsIcons.kt` unchanged, and stays under the Apache License 2.0, named in `android/legal/apache-2.0.txt`.

## The app's unit tests

The app's tests, in `app/src/test/`, run on the JVM in one task: plain Kotlin logic with JUnit 5, screens on Robolectric in JUnit 4 beside it.

- Robolectric runs on Android 17 (`src/test/resources/robolectric.properties`) with Android's own graphics, offline, on jars that Gradle downloads. A test on another SDK needs its jar in the catalog and in `robolectricSdkJars` in `app/build.gradle.kts`; `RobolectricSdkJarsTest` fails otherwise.
- StrictMode is on in the debug build only; `MainThreadViolationsTest` and `OwnCodeTest` hold its rules.
- `AppArchitectureTest` holds a few ArchUnit rules: the engine has no Android class and knows none of its clients, no package cycles, only `AndroidHttpGet` opens connections, no class changes how TLS is checked, and no class that handles a request's address logs.
- The screens are tested in English and Dutch, at twice the font size (every control named, at least 48 dp, reached by scrolling; `ScreenChecks`), and for what survives turning the phone and the system ending the app. Compose's own accessibility checks find nothing on Robolectric, so they are not used.
- The chart and the battery bar are tested as a draw list in plain Kotlin (`ChartGeometry.kt`, `SolarDrawing`, `BatteryBarLayout`), with pixel probes in `DrawnShapesTest`. `SourceColoursTest` checks the colours' contrast.
- The background work's rules, rounds and schedule are tested with JUnit 5 in memory, and on Robolectric with WorkManager's `work-testing`. `ChangeRefreshTest` shows each change reaches the schedule, so the app keeps no list of changes.
- `StringsResourcesTest` holds the texts to the rules in [docs/translating.md](../translating.md).

**Backup rules.** A new file that should move to the next phone is added to both `backup_rules.xml` (with `requireFlags="deviceToDeviceTransfer"`) and `data_extraction_rules.xml` as an `<include>` of its own; a file that should stay needs nothing. A new file of the engine's data folder, or a new store in `PhoneStoreFiles`, fails `DataExtractionRulesTest` until it is listed or named as left out on purpose, with the reason.

## The instrumented tests

The tests in `app/src/androidTest/` run on a device or emulator, for what the JVM cannot show: the engine planning with desugaring, Android's own `HttpURLConnection`, Logcat, the real Keystore, `docs/example-engine.json` read on the device, an API key never in the app's Logcat lines, and the alarm in Doze. They use a Keystore alias of their own. The debug build allows plain http to `localhost` and `127.0.0.1` only, for their test server.

```bash
./gradlew connectedDebugAndroidTest    # on the emulator or phone adb sees
```

## R8 and the keep rules

The release build is shrunk by R8 without renaming or optimising, so the log stays readable ([R8](../design/android/build.md#r8)). The rules are AGP's, the libraries' consumer rules and `app/proguard-rules.pro`, each rule with its reason.

To add a keep rule: a class R8 misses fails `assembleRelease` with the rule it would need in `app/build/outputs/mapping/release/missing_rules.txt`; a class R8 removed but reached by name crashes the release build, which `adb logcat` shows. Prefer a library's update or its own consumer rules, then the narrowest rule that names the class and the member, with a comment saying why.

## CI for the app

CI builds the app with `android.yml`; [What is tested where](testing.md#what-is-tested-where) says when. It is not a required check: look at it before merging. The instrumented tests run on an Android 10 emulator in the release only (`release.yml`, job `android-emulator`), and in a run of `release.yml` by hand.

## Trying the app

Open `android/` in Android Studio and run it on an emulator (any image from API 29) or a phone, or `adb install app/build/outputs/apk/debug/app-debug.apk`.

The debug build crashes at once on a disk or network call on the main thread from the app's or the engine's code (StrictMode); one from a vendor's code alone is logged as a warning. It has its own id, `io.github.enadeag.car_charge_planner.debug`, and shows as "Car charge planner (debug)", so it installs beside a release build.

To install CI's build without a cable: open the pull request's `android-build` check, its run, and download `android-debug-apk-…` under Artifacts while logged in; unpack it and open `app-debug.apk`. It is kept for 14 days, not for a pull request from a fork or Dependabot.

Every debug build is signed with `android/app/debug.keystore` (password `android`, alias `androiddebugkey`): it is public and no secret, so a newer debug build updates an older one. Install a debug APK only from this repository's own runs, and keep real provider keys out of it.

The release build is not signed by Gradle: `release.yml` signs it in a job of its own (see [Releasing](ci-and-releasing.md#releasing)), and `checkReleaseNotDebugSigned` fails a non-debug build signed with the debug key.
