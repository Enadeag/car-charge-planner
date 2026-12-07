# Android: build, tests and CI

Decisions about building, testing and checking the Android app: SDK levels, dependencies, the debug build, StrictMode, the tests, coverage, the licence files, the emulator job, R8, the release, dropped dependency verification, and the icon. How to build, test and release it is in [docs/dev/android.md](../../dev/android.md) and [docs/dev/ci-and-releasing.md](../../dev/ci-and-releasing.md); this file keeps the reasons behind them.

What holds on every screen (top app bar, buttons, snackbars, dialogs, names, saved state) is in [screens.md](screens.md); read it too.

### SDK levels and dependencies

- The app compiles against SDK 37.1 (`compileSdk` 37 with minor API level 1, both from the version catalog), which is `platforms;android-37.1`, because Compose 1.13 requires it, with AGP's default build-tools (36.0.0) and no `buildToolsVersion`; targetSdk is 37 (#321, #383, #570).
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
- The engine's files take the clock the app hands in, so no exception for a clock is left (#285).
- The home screen stays split into a file per card (#382).
- `check` packages the debug APK, for `LicencesInTheApkTest` (#331).

### Coverage

How the coverage floor runs, and its thresholds, are in [Coverage](../../dev/testing.md#coverage).

- `checkCoverage` holds JaCoCo's floors with the screens included (#382).
- PIT no longer runs on `:app` (2026-12-07, #603): it runs weekly on the engine's plan only.

### Licence files in the APK

What `licenceAssets` copies is in [Licence files](../../dev/ci-and-releasing.md#licence-files) and [The Android app](../../dev/android.md).

- The hand-kept files in `android/legal` are the source, without a licence plugin, copied as they are (#331). The check that held them to the release build's libraries was dropped on 2026-12-07 (back to the basics): a new library's licence is added by hand.
- The GPLv2 §3 source of `desugar_jdk_libs_nio` is offered by pointing at its upstream commit, as the desktop does for OpenJDK (#331).

### Emulator job

What the job builds, boots and runs is in [CI for the app](../../dev/android.md#ci-for-the-app).

- It runs in the release only, not on pull requests (2026-12-07, #603): a library that passes the build and the unit tests and fails on the device (#489, #497) now shows at the release, which waits until it is solved.
- The AVD is made anew and booted cold each run (`force-avd-creation: true`, `-no-snapshot`), without an AVD cache, because boots from a cached snapshot sometimes lacked the `input` service and failed the action's own keyevent (#371).
- The script first waits about 60 seconds for the services `input`, `settings`, `package` and `activity`, and on a timeout fails, printing the missing services, `adb devices` and the last 100 lines of logcat (#371).
- The builds come in a step before the emulator's, so the emulator step, with `timeout-minutes: 15`, only installs and runs; a hang on shutdown fails the job fast (#371, #485).
- The minified suite on the R8 build and the backup check on the emulator (#397) were dropped on 2026-12-07 (#603): `assembleRelease` still fails on a class R8 cannot find, `DataExtractionRulesTest` reads the backup rules, and the phone check before a release covers the rest.

### R8

How the release build is shrunk, which rules it has and how to add a rule are in [R8 and the keep rules](../../dev/android.md#r8-and-the-keep-rules).

- The release build is shrunk by R8 in AGP's default full mode without a compat switch, but not optimised (`-dontoptimize`, decided 2026-11-18): R8 cannot keep the source lines while it optimises, and the log is to show the real file and line without a mapping file. The APK is 9.4 MB, against 5.0 MB optimised and 30.1 MB unshrunk (#485).
- R8 renames nothing (`-dontobfuscate`), so the log stays readable without a mapping file; no `mapping.txt` goes with a release (#485).
- Without `-keepattributes SourceFile,LineNumberTable` a frame names `SourceFile`; optimising, R8 would name every file `r8-map-id-<id>` and number the lines anew whatever the rules say (#485).
- Resources are not shrunk until #503 decides whether to (#485, #503).
- The rules file holds only rules something needs: the libraries' consumer rules first, two named `-dontwarn` for the `java.beans` annotations Jackson looks for and does without, and no `-keep` of `LogcatServiceProvider` (decided 2026-11-18). No `-keep` of all of Jackson and no `-dontwarn **` (#485).
- The debug build stays unshrunk, as Robolectric and coverage run on it (#485).

### Release

How a release is built, signed and published is in [Releasing](../../dev/ci-and-releasing.md#releasing). The release key and the environment are the maintainer's (#271). These are the reasons behind it.

- One version for the desktop and Android apps, `<revision>` in the root `pom.xml`, which the Android build reads; the version code is worked out from it (major × 10000 + minor × 100 + patch), so it grows with every release and no second number has to be kept (2026-12-07, #603).
- Each job touches only what it needs, so the key never meets Gradle's plugins and the write token never meets the key (#272): the build jobs run Gradle with a read-only token and no secrets; `sign` has the environment `android-release` and runs `apksigner` through `tools/android-sign.sh`, no Gradle and no third-party action; `release` has the token that writes the draft and the attestation, and no key.
- Before signing, `sign` checks the APK's SHA-256 against the build job's, that it is unsigned and zip-aligned, and its manifest's values; after signing, one signer, v2 and v3 without v1, not the debug key, and the certificate recorded in `android/release-certificate.sha256` (#272).
- Only the APK Signature Schemes v2 and v3: the app needs Android 10, which reads v3, so v1 would add nothing but files in the APK (#272).
- The keystore reaches the runner only in the signing step's `env:`, is written owner-only (`umask 077`), its password goes to `apksigner` through `--ks-pass env:`, and it is removed in a step that always runs (#272).
- No cache anywhere in the release workflow, so no other run can change what is built or signed (#272).
- The APK is built once and signed. The second build that had to give the same APK byte for byte (#424) served F-Droid, which is dropped, and was removed on 2026-12-07 (#540, #603).

### Dependency verification (dropped)

Gradle's dependency verification (`verification-metadata.xml`, SHA-256 of every downloaded file) was dropped on 2026-11-30 (#577; it was added in #484): it came with the reproducible build F-Droid needed, and F-Droid is dropped; every Dependabot update of the Android build failed until the checksums were refreshed by hand; and the desktop's Maven build has no such check, so the protection was one-sided.

- What stays: the wrapper downloads Gradle from `services.gradle.org` with a `distributionSha256Sum`, and `gradle/actions/setup-gradle` checks `gradle-wrapper.jar` against Gradle's published checksums in CI.
- Dependabot leaves Robolectric's `android-all-instrumented` jars to a Robolectric update, as a lone bump would only fail `RobolectricSdkJarsTest`.

### Icon

The app's icon (#486).

- The icon is a white car under a yellow half sun on green (#1E8E5A). It is drawn inside the adaptive icon's 66 dp safe zone, so no launcher's mask cuts it, except the cap of the sun's top ray, which reaches about 1.2 dp beyond it (#486).
- The car carries the meaning: white on the green has a contrast of 4.1:1, the sun's yellow (#FFC940) only 2.7:1, under 3:1, so the sun is decoration (#486).
- The car's windows and wheel arches are holes in one path (`evenOdd`), not shapes in the background's green, so the themed icon of Android 13 and later, `ic_launcher_monochrome` with the same shapes in one colour, sun included, shows them (#486).
- The app needs Android 10, which takes the adaptive icon from `mipmap-anydpi`, so there are no round icon and no bitmap icons per density (#486).
- The vector drawables `ic_launcher_foreground`, `ic_launcher_monochrome` and `ic_stat_charge` are the source of the icon: a change to the icon changes all three and the colour `ic_launcher_background` (#486).
- The notifications' small icon is the same car and sun scaled to 24 dp in one colour, as it follows the launcher icon (#361, #486).
