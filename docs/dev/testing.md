# Testing

## Tests

`./mvnw verify` compiles every Maven module, runs every test and checks the Javadoc; it must pass on Linux and on Windows. The Android app is built and tested apart, with `cd android && ./gradlew check assembleDebug` (see [The Android app](android.md)); a change to the engine needs both, as the Android build compiles the engine's sources too. A change comes with a test that fails without it.

The engine's tests are in `engine/src/test/java/` and the desktop app's in `desktop/src/test/java/`.

- The test helpers the desktop's tests share with the engine's (`LogCapture`, `FakeProvider`, `SunnyDays`, `MemoryKeychain`, `LockableKeychain`) are among the engine's tests, which the engine module also packs as a test-jar that the desktop uses in test scope.
- The contract tests are there too, each checking what every implementation of an engine seam must do:
  - `HttpGetContractTest` checks every `HttpGet` against a server on the loopback address, and a plain socket for a body cut short: the desktop's `JdkHttpGetTest` extends it, as the Android app's `AndroidHttpGetTest` does.
  - `FilePrivacyContractTest` checks with plain files what every `FilePrivacy` must do on any platform: the desktop's `PosixFilePrivacyTest` extends it and also checks the file modes, which the contract cannot see without POSIX types, and the Android app's `NoPrivacyContractTest` extends it to show that the inherited contract tests run in the app's tests.
  - `KeychainContractTest` checks what every `Keychain` must keep (exact values, the engine's names, deleting, threads, closing): the engine's `MemoryKeychainTest`, the desktop's `SecretServiceKeychainTest` and `CredentialManagerKeychainTest` and the Android app's `EncryptedKeychainContractTest` extend it, and add what only their system has, such as locking and the failure paths.
- `./mvnw -pl :car-charge-planner-engine verify` builds and tests the engine alone, its architecture rules included.
- A change to the engine still needs the full `./mvnw verify` before the pull request: only it checks the desktop's code and tests against the changed engine.

The tests never touch the network, your keychain or your desktop:

- the providers replay recorded answers (`engine/src/test/resources/.../engine/forecast/providers/`);
- the Linux keychain test runs a throwaway GNOME Keyring on a private D-Bus; it has no prompter there, so the unlock prompt's outcomes are tested against a fake Secret Service on a private D-Bus, and the notification tests run against a fake notification server on a private D-Bus that cannot start a real one;
- the Windows keychain test uses an entry of its own that it removes again (over ssh, where Windows has no logon session for the Credential Manager, it checks only that this counts as no keychain);
- `DesktopAppSmokeTest` (Linux) starts the app in a JVM of its own with the example config, on a private D-Bus with a fake tray host, headless JavaFX, private XDG folders and a proxy that refuses every connection, waits for the tray icon, sends `quit` and checks that both end cleanly; and, with a fake notification server, sends `test-notification` and checks the notification it shows;
- no test may put a window or a tray icon on the developer's desktop: the JavaFX tests run on JavaFX's headless platform, and AWT runs with `java.awt.headless`.

The Linux tests that need a program of the system (`dbus-daemon`, `gnome-keyring-daemon`, `desktop-file-validate`) start it through `SystemPrograms`, which skips the test when the program is not installed. With `CCP_REQUIRE_PLATFORM=1`, as in CI, such a test fails instead, so a missing package cannot hide as a skip. On Debian and Ubuntu the packages are `dbus-daemon`, `gnome-keyring` and `desktop-file-utils`.

All JavaFX tests share one headless platform in one JVM, so a test class that uses it is marked `@FxTest` (`Fx` refuses to run without it): each test then starts without a window, and fails when the JavaFX thread threw an exception that nothing caught. Its allow-list takes only OpenJFX bugs, each with a link. The test classes run in alphabetical order; see Random order below for a random one.

A test that only makes sense on one system says so with JUnit's `@EnabledOnOs`. Tests without one must pass on every system, so they use the location classes and not hard-coded folders.

### Architecture tests

A few ArchUnit rules in each module (`EngineArchitectureTest`, the desktop's `ArchitectureTest`, the Android app's `AppArchitectureTest`) keep the engine free of any user interface and of its clients, and the packages free of cycles. The desktop's also keeps the desktop from knowing the platforms. Plus the network, TLS and log rules that keep API keys and locations safe: only the one `HttpGet` of a client opens connections or touches TLS and the network settings of the process, and no class that handles a request's address logs. A small test-code rule keeps the tests from reading the owner's real home or environment. Nothing is frozen: a rule must pass on the code as it is.

## What is tested where

| When | Where | What |
| --- | --- | --- |
| Every pull request and every push to `main` | Linux CI (`ci.yml`) | `./mvnw -B clean verify -Pcoverage` with `CCP_REQUIRE_PLATFORM=1`: every test, the private-bus tests included, then the coverage floors below; the test and coverage reports are kept 7 days. |
| The same | Windows CI (`ci.yml`) | `mvnw.cmd -B clean verify`: every test, the Windows-only ones included. |
| A pull request or push that touches `engine/`, `docs/example-engine.json`, a `pom.xml`, the Maven wrapper or `ci.yml` | Linux CI (`ci.yml`, job `engine-java17`) | `./mvnw -B -pl engine -am test -Djvm="$JAVA_HOME_17_X64/bin/java"`: the engine's tests on Temurin 17, the Java level the engine is compiled for. Maven and javac stay on Java 25 (so the compiler flags are the same); only the forked test JVM is Java 17, through surefire's `jvm`, and the job checks in the test reports that it was. The reports are kept 7 days. Not a required check. |
| A change to a `pom.xml`, the test set-up or `platform.windows`, before the pull request | Windows over ssh, by the maintainer | `mvnw.cmd -B clean verify`. Without a logon session the Credential Manager test only checks that this counts as no keychain. |
| A pull request or push that touches `tools/`, `src/packaging/`, a `pom.xml` or the Maven wrapper | Linux and Windows CI (`ci.yml`, jobs `linux-packages` and `windows-installer`) | The packages as a release builds them, without the tests: the `.deb` and `.rpm` installed, run and removed in `debian:stable` and `fedora:latest` containers (`tools/test-linux-packages.sh`), the installer on the runner (`tools/test-windows-installer.ps1`). Not required checks. |
| Weekly (early Monday, 03:23 UTC) and by hand | `mutation.yml` | PIT on the engine's plan, which fails when fewer than 89% of the mutants are killed, with its HTML report for 14 days, and the whole build with the test classes in a fresh random order. |
| A pull request that touches `android/`, `engine/src/`, a `pom.xml` or `android.yml`; every push to `main`; by hand | Linux CI (`android.yml`, job `android-build`) | `./gradlew assembleDebug assembleDebugAndroidTest assembleRelease`, then `lint`, then `check`: the Android build with the release build R8 shrinks, lint, the unit tests with their coverage floor and the build's own checks; the lint and test reports are kept 7 days, and the debug APK 14 days (not for a pull request from a fork or from Dependabot). Not a required check. |
| A release, and `release.yml` run by hand | An API 29 emulator (`release.yml`, job `android-emulator`) | `./gradlew connectedDebugAndroidTest`: the instrumented tests, among them the Android Keystore and no API key in Logcat; their report and the emulator's logcat are kept 7 days. The release also builds and tests both apps on the exact Java it ships, and runs the packages' smoke tests. |
| Before each release, by hand | The maintainer's machine and real desktops | `./mvnw test -Plive` and the checklist below. |

### Coverage

`./mvnw verify -Pcoverage` (Linux only) writes JaCoCo's report of each module to its `target/site/jacoco/` (`engine/target/site/jacoco/`, `desktop/target/site/jacoco/`) and fails when a part's share of covered lines or branches drops below its floor. Each module counts only what its own tests cover: the engine's floor is met by the engine's tests alone.

| Module | Part | Lines | Branches |
| --- | --- | --- | --- |
| `engine` | `engine` | 96% | 90% |
| `desktop` | `desktop` | 95% | 82% |
| `desktop` | `instance` | 88% | 74% |
| `desktop` | `platform.linux` | 86% | 75% |
| `desktop` | `start`, `cli`, `platforms`, `logging` and `host`, without the wiring | 93% | 94% |
| `android/app` | all of `:app`, the screens included | 97% | 83% |

The classes that wire the app (`Main`, `start.DesktopApp`, `host.Host` and the `*Parts` classes in `platforms`) are left out: `DesktopAppSmokeTest` runs them in a JVM of its own, which JaCoCo does not see. `platform.windows` is not checked either, because its tests run on Windows only. The floors are a point or two below what was measured when they were set; raise them when the tests grow, rather than writing tests for the number. A floor is never lowered without the maintainer: when a change misses one, the work stops and goes to the maintainer with the numbers.

The Android app's floor is `checkCoverage` in `android/app/build.gradle.kts`, which `./gradlew check` runs (so `android.yml` does): AGP's JaCoCo report of the unit tests (`enableUnitTestCoverage` on the debug build type; the report is `app/build/reports/coverage/test/debug/`, also `./gradlew :app:createDebugUnitTestCoverageReport`), which counts what the JVM tests and the Robolectric screen tests run, the instrumented tests not. Robolectric loads the app's classes in a class loader of its own, so the tests' JaCoCo setting includes classes without a location, or the screens would count as uncovered.

### Mutation testing

PIT changes the code in small ways (a `<` for a `<=`, a dropped call) and checks that a test fails for each change. It runs on the engine's plan (`engine.plan`), from the `pit` profile, two test JVMs at a time (`-Dpit.threads=4` for more):

```bash
./mvnw -Ppit -pl :car-charge-planner-engine -am test-compile pitest:mutationCoverage@engine     # report: engine/target/pit-reports/engine/index.html
```

A mutant that survives is a missing test or code that does nothing; look at it before you raise or lower the threshold. A surviving mutant in new code of `engine/plan` must be fixed: a test that kills it, or the dead code removed.

### Random order

The test classes run in alphabetical order. `./mvnw verify -Dsurefire.runOrder=random` runs them in a fresh order and prints its seed; `-Dsurefire.runOrder.random.seed=<seed>` repeats that order.

### Live providers

The tests tagged `live` ask the real forecast services, on their free public plans, whether the answers still read as the recorded ones do: a forecast into tomorrow of a sensible size, and a place search. They are in the desktop module (`LiveProvidersTest`), as they ask through `JdkHttpGet`, and are left out of every build; `./mvnw test -Plive` runs only them. Forecast.Solar's public plan allows 12 requests an hour.

### On Windows, the secrets file

Where the keychain cannot be used, the API keys are kept in `secrets.json`, which the engine has the platform's `FilePrivacy` make private. On Linux the desktop's tests (`PosixFilePrivacyTest`, `PrivateFilesOnTheDesktopTest`) check that it is readable by its owner only; on Windows `PosixFilePrivacy` adds nothing, and the file relies on the access rights of the user's own `%LOCALAPPDATA%`, which no test checks.

## Before a release

On a real desktop, with the packaged app (see [Packaging](packaging.md)):

- [ ] `./mvnw test -Plive` passes.
- [ ] The tray icon shows and reads well on KDE Plasma and Windows 11, each in light and dark. GNOME joins this list once it has been tested (#52).
- [ ] Clicking a notification opens the dashboard: `car-charge-planner test-notification` shows one on demand.
- [ ] Keychain: in a desktop session the API key is kept in the keychain; without one (on Linux, no Secret Service) it falls back to `secrets.json` (the log says where the API keys are kept).
- [ ] Start at login: switch it on, log out and in again, and the app starts; switch it off, and it does not.
- [ ] Install, start, quit and uninstall: the Linux tar.gz with `install-launcher` and `uninstall-launcher`, and the Windows installer.
- [ ] At 150% and 200% scaling nothing is cut off.
- [ ] Switching the system between light and dark while the app runs switches the app.
- [ ] A second start shows the running app's dashboard and ends.
- [ ] Refresh the screenshots by hand if screens changed (see [Pictures in the documentation](packaging.md#pictures-in-the-documentation)).

## What a test should do

- Test behaviour someone depends on: a plan, a saved file, a request sent, a message shown in the right language. Assert the effect, not that a mock was called or that a widget exists.
- Every test must be able to fail when the behaviour breaks. Prefer exact expected values and recorded responses over "does not crash" or "is not null".
- Don't pin exact UI wording, node geometry, node parentage or private fields. Go through the public method, the model or the saved result.
- One behaviour, one test. The same path with other inputs is a `@ParameterizedTest`. A rule shared by all providers belongs in the conformance kit, not in each provider's tests.
- Checks on the repository itself (docs, packaging, bundles) only when they are cheap and catch a real mistake.
- A test that starts the app or uses real timers waits for a condition, never a fixed sleep.
- Don't test test helpers, fixtures or constants. In tests too, the test name is the documentation: comment only what is surprising.

## Reporting how it runs on your desktop

The app is developed on KDE Plasma under Wayland and checked on Windows. If you try it on another Linux desktop, please open a **Does it work on my desktop?** issue: it takes five minutes and tells us what works where.

To check the notifications without waiting for a charge window, run this while the app runs:

```bash
car-charge-planner test-notification
```

The app shows a test notification, the same as an announcement but for its text. Check that it shows the app's name and icon, then click it: the dashboard should open and come to the front. Nothing is planned or recorded for it. When the app does not run, the command says so and ends with exit code 4. In the report, say whether the name and icon showed and whether the click opened the dashboard, and if not, which notification daemon your desktop uses.
