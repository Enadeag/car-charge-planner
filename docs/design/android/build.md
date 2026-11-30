# Android: build, tests and CI

Decisions about building, testing and checking the Android app: SDK levels, dependencies, the debug build, StrictMode, the tests, mutation testing, the licence files, the emulator job, R8, the release, dependency verification, and the icon. How to build, test and release it is in [docs/dev/android.md](../../dev/android.md) and [docs/dev/ci-and-releasing.md](../../dev/ci-and-releasing.md); this file keeps the reasons behind them.

What holds on every screen (top app bar, buttons, snackbars, dialogs, names, saved state) is in [screens.md](screens.md); read it too.

### SDK levels and dependencies

- The app compiles against SDK 37, which resolves to `platforms;android-37.0`, with AGP's default build-tools (36.0.0) and no `buildToolsVersion`; targetSdk is 37 (#321, #383).
- The screen tests use Espresso 3.7.0, because the 3.5.0 that Compose's test rule brings calls `InputManager.getInstance()`, which Android 17 removed; the instrumented tests keep 3.5.0 while the emulator runs API 29 (#321).
- One test of the notifications card's refusal in `HomeScreenTest` runs on SDK 36, because Robolectric 4.17 counts the manifest's permissions as granted on 37; it is tried again with each Robolectric update (#321).
- Target 37, walked against Android's behaviour changes for apps targeting Android 17 and for all apps (#383):
  - The app has no widget or `RemoteViews`, reads no SMS or contacts, uses no Bluetooth and plays and records no audio, so those changes do not apply.
  - The app does not reflect on `MessageQueue` or change a `static final` field. Espresso 3.7.0 and Robolectric 4.17 meet the new queue's minimum, and the instrumented tests keep Espresso 3.5.0 on the API 29 emulator, where the old queue runs.
  - Native libraries are loaded by name with `System.loadLibrary` (by datastore-core and graphics-path), never with `System.load` from a file the app can write, so the read-only rule does not apply.
  - The manifest sets no orientation, resizability or aspect ratio, so ignoring them on large screens changes nothing.
  - The API key field already hides its text (`PasswordVisualTransformation`, shown only with Show), so the setting that hides passwords typed on a physical keyboard changes nothing.
  - `setContentCaptureEnabled` is never called, and Settings sets `FLAG_SECURE`, which is what Android 17 asks for to keep the screen out of content capture.
  - A notification opens the app through a `PendingIntent` to the app's own alias, started by the user's tap, and no code starts an activity from the background, so the stricter background activity start rules do not apply.
  - Certificate Transparency is on for every https host, because the configuration has no trust anchors of its own, and Encrypted Client Hello keeps Android's default; neither is opted out, and both show only on a device.
  - The release configuration names `localhost`, `127.0.0.1` and `::1` with plain http refused, because Android otherwise adds a configuration of its own that allows plain http to the device itself. Naming one such host already keeps Android's configuration out, so every other spelling (`ip6-localhost`, the rest of 127.0.0.0/8) falls to the base rule and is refused too; `NetworkSecurityConfigTest` pins the three names.
  - Settings refuses a server address with plain http as the release build's network security configuration does, in every build type, the debug build too (#509).
  - The permission for the local network (`ACCESS_LOCAL_NETWORK`) is not declared or asked, so a server on the owner's own network cannot be reached on Android 17 and later, as the privacy page says; whether to support it is #505.
  - The text-change types for typing Chinese, Japanese, Korean or Vietnamese on a physical keyboard are for `TextView`, and the app's fields are Compose.
  - Of the changes for all apps: the keyboard is not shown again after a rotation, as the activity is made anew and the app does not ask for it, which is accepted; the app holds one Keystore key, far under the new limit per app; it sends no `ACTION_SEND`, sets no `usesCleartextTraffic`, captures no pointer and sends nothing to its own device across profiles; the memory limit shows only on a device.
  - Checked on a phone with Android 17 (2026-11-19), with the release build of a dry run: set-up with the place search, the forecasts of both providers, refreshing, a rotation with the keyboard open, a notification and its tap, the hourly round after an hour and after a restart all worked, so Certificate Transparency and Encrypted Client Hello stand in the way of neither provider.
- Dependabot has no ignore entries for the AndroidX libraries: every update is a pull request behind CI and review (#321).
- `material-icons-core` is the only icon library; `NOTICE` names it as an exception, with its licence in `android/legal/apache-2.0.txt` (#315).
- DataStore brings a repackaged Protocol Buffers under BSD-3-Clause, whose text is `android/legal/protobuf.txt` (#361).

### Debug build and signing

How to install and use the debug build, its id, label, version name and public key are in [Trying the app](../../dev/android.md#trying-the-app).

- The debug build has an id of its own (`.debug`) and is signed with the public `android/app/debug.keystore`, so it can never update the released app; on CI its version name carries the commit from `BUILD_COMMIT`; the keystore is marked binary in `.gitattributes` (#355).
- `checkReleaseNotDebugSigned` judges a build type by its effective signing config (its own, a product flavour's, or the default config's), so no way of naming the debug key, or a copy of it, slips through (#355).
- CI keeps `app-debug.apk` also when lint or the tests failed, so a broken build can still be tried; not for a pull request from a fork or by Dependabot. The job has `contents: read` and posts no comment on the pull request (#355).

### StrictMode

What the debug build's StrictMode does while developing is in [Trying the app](../../dev/android.md#trying-the-app) and its tests in [The app's unit tests](../../dev/android.md#the-apps-unit-tests).

- The policy is set in `onCreate` after the engine is built; the release build sets none, and there is no VM policy (#347).
- Only a violation with a frame in `nl.enadeag.carchargeplanner.` crashes, because a phone's own input code read a file on the main thread. The crash is an `IllegalStateException` posted to the main looper right after the current message, never thrown inside StrictMode or a vendor's code (#347).
- Other violations are logged at warn, once per kind and stack, up to 32 (#347).
- The parts that ask for the app's folders are made in `onCreate` with the disk policy lifted around them (`beforeThePolicy`), because Robolectric runs each test's application on a main thread where an earlier test set the policy already (#382).

### Tests

- Screen tests run on Robolectric only, with explicit checks (name, role, a drawn size of 48 dp, scrolling at font scale 2) in place of Compose's accessibility checks, which find nothing there. What a person sees is checked on a phone before a release, by the list in [docs/dev/ci-and-releasing.md](../../dev/ci-and-releasing.md#check-on-a-phone-before-an-android-release) (#314, #435).
- `AppArchitectureTest` holds the app to ADR 0005's wiring rules (one clock, no static mutable state but `EncryptedKeychain.LOCKS`, threads only from the root, `AndroidPlatform` no singleton), with rules on cycles, screens, engine access and sleeping in tests (#382). The engine's classes are not among the app's: `EngineArchitectureTest` holds them to theirs, and the engine's files take the clock the app hands in, so no exception for a clock is left (#285).
- The home screen stays split into a file per card (#382).
- `check` packages the debug APK, for `LicencesInTheApkTest` (#331).

### Mutation testing and coverage

How PIT and the coverage floor run, and their thresholds, are in [Mutation testing](../../dev/testing.md#mutation-testing) and [Coverage](../../dev/testing.md#coverage).

- PIT runs on `:app` through `pl.droidsonroids.pitest`, with PIT's versions taken from `pom.xml`, so Maven and Gradle run the same PIT; Dependabot updates only the plugin (#327).
- It mutates the app's logic (`pitLogic`), the debug variant only; the screens' Robolectric tests and the tests of resources, manifest, APK and architecture are left out by name, and the screens keep hand mutants in review (#327).
- `checkPitScore` leaves out the Kotlin compiler's own null and result checks, as no test can kill them (#382).
- PIT's test classpath gets test-only artifacts for Android's mockable jar, never the APK; their known CVEs do not apply, and `excludeMockableAndroidJar = true` breaks PIT's coverage (#327).
- `mutation.yml`'s `android` job runs weekly and by hand only, never on a pull request (#327).
- `checkCoverage` holds JaCoCo's floors with the screens included (#382).

### Licence files in the APK

What `checkLegalFiles` and `licenceAssets` check and write is in [Licence files](../../dev/ci-and-releasing.md#licence-files) and [The Android app](../../dev/android.md).

- The hand-kept files in `android/legal` are the source, without a licence plugin, and the assets are the same bytes on every machine, so the APK stays reproducible (#331).
- The GPLv2 §3 source of `desugar_jdk_libs_nio` is offered by pointing at its upstream commit, as the desktop does for OpenJDK (#331).

### Emulator job

What the job builds, boots and runs, and what changes run it, are in [CI for the app](../../dev/android.md#ci-for-the-app).

- The AVD is made anew and booted cold each run (`force-avd-creation: true`, `-no-snapshot`), without an AVD cache, because boots from a cached snapshot sometimes lacked the `input` service and failed the action's own keyevent (#371).
- The script first waits about 60 seconds for the services `input`, `settings`, `package` and `activity` (`adb shell service check`, each limited to 5 seconds, 1 second between rounds), logs "services ready after N s", and on a timeout fails, printing the missing services, `adb devices` and the last 100 lines of logcat, each limited to 10 seconds. A step before logs the runner's CPU model (#371).
- The builds come in a step before the emulator's, so the emulator step, with `timeout-minutes: 15` and no `continue-on-error`, only installs and runs; a hang on shutdown fails the job fast (#371, #485).
- The minified suite runs in the same boot, after the debug build's tests, so `android-release.yml`'s gate on the emulator job covers it without a change (#485).
- `tools/android-backup-check.sh` puts made-up files where the backup rules name them (and a few they leave out), backs the app up with the local transport and fails unless the transport declined the backup as empty. The local transport sets the device-to-device flag only from Android 12, so this is the half of the transfer API 29 can show: a backup whose transport sets no flag saves nothing of the app; that a transfer with the flag moves the files it does not show (#397).
- There is no positive control, a second app whose files the same backup saves: the AOSP image has no app that reliably holds files and allows a full backup, and a second build of the app with wrong rules would cost a build (#397).
- What stands in for it: "Transport rejected package" comes only from the local transport's check of the size the app's backup agent measured (zero bytes; an agent that did not run gives "Agent error"), and `DataExtractionRulesTest` fails on an include without the flag; by hand, the script failed with such an include on API 28 and with a cloud-backup exclude removed on API 36 (#397).
- The check runs on the debug build, because `run-as` needs a debuggable app; its manifest and rules are the release build's (#397).

### R8

How the release build is shrunk, which rules it has, how to run the minified suite and how to add a rule are in [R8 and the keep rules](../../dev/android.md#r8-and-the-keep-rules).

- The release build is shrunk by R8 in AGP's default full mode without a compat switch, but not optimised (`-dontoptimize`, decided 2026-11-18): R8 cannot keep the source lines while it optimises, and the log is to show the real file and line without a mapping file. The APK is 9.4 MB, against 5.0 MB optimised and 30.1 MB unshrunk (#485).
- R8 renames nothing (`-dontobfuscate`), so the log stays readable without a mapping file; no `mapping.txt` goes with a release (#485).
- Without `-keepattributes SourceFile,LineNumberTable` a frame names `SourceFile`; optimising, R8 would name every file `r8-map-id-<id>` and number the lines anew whatever the rules say (#485).
- Resources are not shrunk until #503 decides whether to: the minified suite finds the app's texts by resource name (`getIdentifier`), which resource shrinking can remove, so shrinking needs a look at the suite too (#485, #503).
- The rules file holds only rules something fails without: the libraries' consumer rules first, two named `-dontwarn` for the `java.beans` annotations Jackson looks for and does without, and no `-keep` of `LogcatServiceProvider` (decided 2026-11-18), which comes back only with a failing test as proof. No `-keep` of all of Jackson, no `-dontwarn **`, no absolute path and no `-printconfiguration`, for #424 (#485).
- The debug build stays unshrunk, as Robolectric, coverage and PIT run on it (#485).
- `checkReleaseShrunk` runs before every build of a type other than debug, and is a tripwire against a mistake, not against intent (#485).
- The build type `minified` is signed by Gradle with a key made for the run, never the debug key and never a committed one, so a device can run tests on it; `release` stays unsigned. The build reads `MINIFIED_KEYSTORE_PASSWORD` only with `-PminifiedKeystore`, so the release key's `ANDROID_KEYSTORE_PASSWORD` of a shell never reaches the configuration cache. `-PtestBuildType=minified` makes it the tested build type for one Gradle call, a property AGP and the configuration cache take (#485).
- AGP does not keep what the test APK refers to, and the test APK leaves out every library the app has, so the minified suite (`src/androidTestMinified/`, Java) reaches the app only from outside, as Android and slf4j do (#485).
- It runs on a runner of its own on JUnit 4 alone, as AndroidX Test's runner needs parts of Kotlin's library and `androidx.tracing` that R8 removes from the app, such as `kotlin.LazyKt`, also without optimising (#485).
- The logger's frame is checked against the logger's source in the test APK's assets, so an edit of the logger moves nothing in the test (#485).
- The Keystore is tested through the app itself (decided 2026-11-18), in the `.minified` installation, so the app's own alias there is no one's real key. The key shown again comes from the engine's memory of the save, as only a new process makes the app decrypt it anew, and one test run is one process (#485).
- The debug build's instrumented tests moved to `src/androidTestDebug/`, so the minified test APK holds none of their references (#485).
- `checkInstrumentedResults` exists because AGP 9.5 lets the connected task pass when the app's process crashes before the first test, as one without the App Startup rules did; a lost test or a death mid-run AGP itself reports, by the count of tests the runner announces (#485).
- Each rule was taken out in turn and the suite run; the pull request of #485 records what failed (#485).

### Release

How a release is built, signed and published, with every check the workflow makes, is in [Releasing the Android app](../../dev/ci-and-releasing.md#releasing-the-android-app). The release key and the environment are the maintainer's (#271); R8 is under [R8](#r8) (#485), the second build under [Reproducible build](#reproducible-build) (#424) and Gradle's dependency verification under [Dependency verification](#dependency-verification) (#484). These are the reasons behind it.

- A tag that is not `android-v` plus `versionName`, or a `-SNAPSHOT` version, stops the run, so the tag, the APK and the notes can never disagree. Tags are `android-vX.Y.Z` only, without pre-releases (#272).
- A code of 0 or above Play's 2,100,000,000 fails the build too, as does a minor or patch above 99, as two versions could otherwise share a code (#272).
- `versionCode` stays written out beside the name, though it was once worked out from the name alone (#272), so it can be read without running the build; `AppVersion` checks the two agree (decided 2026-11-20; #280).
- Each job touches only what it needs, so the key never meets Gradle's plugins and the write token never meets the key (#272):
  - prepare (the tag's form, the version, the notes), build (lint, the tests, the unsigned APK) and reproduce (the same build again, compared) run Gradle with a read-only token and no secrets;
  - tag-checks and no-release-yet check out nothing and only ask GitHub's API; no-release-yet has `contents: write`, as GitHub lists draft releases only to a token that can write, the one exception to "only the release job writes";
  - sign has the environment `android-release` and runs `apksigner` through `tools/android-sign.sh`, no Gradle and no third-party action, with a read-only token; sign-dry-run does the same with a throw-away key and without the environment;
  - release has the token that writes the draft and the attestation, and no key.
- Before signing, the sign job checks the APK's SHA-256 against the build job's, that it is unsigned and zip-aligned, and its manifest's values, so it signs only what the build made (#272).
- The notes come from the changelog's `## [Android X.Y.Z]` section, with an installing text of the APK's own (#272).
- The sign jobs check out the repository again and stop unless it is at the commit the prepare job named, so the script and the fingerprint file are those of the commit that was built; the release job stops, before it makes the draft, unless the notes name the certificate of the APK that was signed (#272).
- Only the APK Signature Schemes v2 and v3: the app needs Android 10, which reads v3, so v1 would add nothing but files in the APK (#272).
- The keystore reaches the runner only in the signing step's `env:`, is written to the runner's temp folder owner-only (`umask 077`), its password is passed to `apksigner` through `--ks-pass env:`, and it is removed in a step that always runs (#272).
- The sign jobs use the runner's own Java and install build-tools 36.0.0 with `sdkmanager`; the build uses one exact Temurin 21, which `AndroidReleaseWorkflowTest` keeps, and a Java update is a pull request (#272).
- The workflow never creates or moves `release/android-X.Y.Z`; it only checks that the branch exists at the tag's commit (#272).
- The build job runs no emulator; the run stops unless `android.yml`'s emulator job was green for the tag's commit in a push or a run by hand, as a pull request's run tests a merge commit (#272).
- Runs for one tag wait for each other in order and are never cancelled (`queue: max`), up to GitHub's limit of 100 waiting runs in a group, beyond which a run is cancelled (#272).
- No cache anywhere in the workflow (`setup-gradle` with `cache-disabled: true`, no `actions/cache`, no `cache:` of `setup-java`), so no other run can change what is built or signed (#272).
- `AndroidReleaseWorkflowTest` holds the workflow's text to these rules, in the Maven build, so every pull request that changes the workflow runs it (#272).
- No check that the tag is reachable from `main`, as on the desktop: a release branch may carry a fix (#272).

### Reproducible build

Two builds of the same commit must give the same APK apart from the signature, and every release checks it before the key is asked for (#424). What the release does on a difference is in [Releasing the Android app](../../dev/ci-and-releasing.md#releasing-the-android-app), step 5.

- The job `reproduce` of `android-release.yml` builds the commit again on a runner of its own, with the build job's Gradle call, and compares its unsigned APK with the build job's by `cmp`, after checking that the build job's APK it downloaded has the SHA-256 the build job reported, the one `sign` checks too, so the APK compared is the APK that is signed and not another file under its name; `sign` and `sign-dry-run` wait for it (#424).
- What differs between the two builds: the runner, the checkout's folder, the Gradle home (a fresh one under the runner's temp folder) and the time zone and locale (`Pacific/Auckland` and `tr_TR.UTF-8`, against UTC and the runner's English), set only on the Gradle step and the step that checks the locale, so only the build is put to the test; that step fails when Java does not see the Turkish locale, so the difference cannot silently fall away, and shows the time zone without checking it (#424).
- What is the same: the commit, the exact Temurin 21, the Gradle wrapper, `platforms;android-37.0` and build-tools 36.0.0, installed by the same steps without a cache (#424).
- The versions both jobs record are shown inside a block where their text cannot give workflow commands; only the APKs decide (#424).
- Where a release's versions are found: the tag's `android-release.yml` names the exact Temurin and build-tools 36.0.0, but only `platforms;android-37.0`, without its revision; that revision is in the run's log, as long as GitHub keeps it, and in the artifact `android-build-versions`, for 14 days. A later rebuild may therefore not learn the platform's revision, nor get an older one from `sdkmanager`, which installs the newest (#424).
- On a difference the job keeps no lint or test reports: the build job ran the same checks on the same commit and keeps its own, and a check that fails only here shows in the job's log (#424).
- It runs on a tag and in the dry run only, not weekly and not for pull requests: a change that breaks it shows at the next release, which waits until it is solved (decided 2026-11-18; #424).
- `tools/android-sign.sh` signs with `--alignment-preserved true`: `apksigner` from build-tools 35 on otherwise pads the entries anew (its own extra field `0xd935`, native libraries to 16 KB), so the signed APK's entries no longer sit where the unsigned build put them and the signature cannot be copied onto a rebuilt APK. The build stays on build-tools 36.0.0 (#424).
- The APK holds native libraries (`libandroidx.graphics.path.so` and `libdatastore_shared_counter.so`, for four ABIs), stored uncompressed and already aligned to 16 KB by AGP, with `classes*.dex`, `resources.arsc`, the baseline profile and the 9-patch images among the 29 stored entries; the option keeps that alignment, and `zipalign -c -P 16 4` still holds after signing (#424).
- The second build runs after the build job, so a release takes about one build job longer: in the first dry run the build job took 10 minutes and `reproduce` 11.5 (#424).
- The trial, by hand, with a throw-away key (2026-11-18): the unsigned release APK built with `./gradlew --no-daemon --max-workers=2 --console=plain assembleRelease` (and `--rerun-tasks clean assembleRelease` for the variants), not the release's `lint check assembleRelease`, in two folders of one machine with a local Temurin 21.0.7+6 (the release uses 21.0.13+9), build-tools 36.0.0 and platform 37.0 revision 2, was identical by `cmp`, also with `TZ=Pacific/Auckland`, with `tr_TR.UTF-8`, with `C` and with an empty Gradle home. One was signed by the script; `apksigcopier compare --unsigned` (apksigcopier 1.1.1, `apksigner` 36.0.0) copied its signature onto the other and the result verified, byte for byte the signed APK. Signed without the option, 59 of the 161 entries moved and the copied signature failed: "CHUNKED_SHA256 digest mismatch" (#424).
- The first dry run on `main` (2026-11-18, run 44392339199, commit 0fb925af) showed two runners giving the same APK, which the trial on one machine could not: `reproduce` found its unsigned APK byte for byte the build job's (SHA-256 `5897fead4a4ba7f16c5a9d5dc223aac60aa4b08c8ffc61242552cefc1b3637ad`), built with the release's `lint check assembleRelease` while Java saw the Turkish locale and New Zealand's time, both builds with build-tools 36.0.0, platform 37.0 revision 2 and Temurin 21.0.13+9; `sign-dry-run` started only after it. The run's result is recorded in #424, as GitHub keeps the log only for a time (#424).

### Dependency verification

Every file Gradle downloads is checked against its SHA-256 in `android/gradle/verification-metadata.xml`, so the signed release holds only recorded files. What the check covers, what `AndroidDependencyVerificationTest` checks, how to refresh the file and what lies outside the check are in [Dependency verification](../../dev/android.md#dependency-verification) (#484).

- Checksums only, without PGP signatures or a keyring, in one file for the root build and its included builds, strict in every job (#484).
- The refresh script runs PIT narrowed to one class, as its classpath is the full run's and the full run takes far longer. The review of a workflow change checks that every task a `./gradlew` call names is in the script's list, as the release and the weekly mutation run never run on a pull request (#484, #485).
- Dependabot's pull requests for `/android`, and a version that reaches the build through `pom.xml`, are refreshed by hand: a step of `android.yml` says how after a verification failure, known by the report folder Gradle writes only then, and no workflow gets write rights (#484).
- Dependabot leaves Robolectric's `android-all-instrumented` jars to a Robolectric update, as a lone bump would only fail `RobolectricSdkJarsTest` (#484).
- The test is a tripwire against a mistake, not a guard against intent (decided 2026-11-18; #484). It had grown into a YAML parser with allowlists of Gradle calls, actions, inputs, variables and shell rules, and each round of review found a new way around it. A shell step can do anything, and whoever may edit a workflow may edit the test too, so that work could not be finished; the review of a pull request that touches `.github/`, the Android build's files or the test is the protection.
- Of the Android build's sources, a source folder named `build` is read, and only a `build` folder beside a build or settings script and outside `src` is skipped as output (#484).
- The wrapper's scripts are hashed with every line end read as LF, as the Windows job and a local checkout may have other line ends, and `gradle-wrapper.jar` as it is. The wrapper downloads Gradle into Gradle's user home (`distributionBase` and `zipStoreBase` `GRADLE_USER_HOME`), as its scripts and jar run before Gradle reads any setting (decided 2026-11-17; #484).
- The short flags `-F` and `-M` count only on a line that names Gradle, a backslash's continuation joined, so `grep -F` or `tar -xf` elsewhere is no alarm. The hint after a failed check may name the refresh script and the metadata file, as the patterns are the flags, not those names (decided 2026-11-18; #484).
- The comparison of `--clean` was tried only with bash as `sh`, a known limit (decided 2026-11-17; #484).

### Icon

The app's icon (#486).

- The icon is a white car under a yellow half sun on green (#1E8E5A). It is drawn inside the adaptive icon's 66 dp safe zone, so no launcher's mask cuts it, except the cap of the sun's top ray, which reaches about 1.2 dp beyond it (#486).
- The car carries the meaning: white on the green has a contrast of 4.1:1, the sun's yellow (#FFC940) only 2.7:1, under 3:1, so the sun is decoration (#486).
- The car's windows and wheel arches are holes in one path (`evenOdd`), not shapes in the background's green, so the themed icon of Android 13 and later, `ic_launcher_monochrome` with the same shapes in one colour, sun included, shows them (#486).
- The app needs Android 10, which takes the adaptive icon from `mipmap-anydpi`, so there are no round icon and no bitmap icons per density (#486).
- The vector drawables `ic_launcher_foreground`, `ic_launcher_monochrome` and `ic_stat_charge` are the source of the icon: a change to the icon changes all three and the colour `ic_launcher_background` (#486).
- The notifications' small icon is the same car and sun scaled to 24 dp in one colour, as it follows the launcher icon (#361, #486).
