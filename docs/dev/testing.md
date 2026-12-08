# Testing

## Tests

`./mvnw verify` compiles every Maven module, runs every test and checks the Javadoc; it must pass on Linux and on Windows. The Android app is built and tested apart, with `cd android && ./gradlew check assembleDebug` (see [The Android app](android.md)); a change to the engine needs both, as the Android build compiles the engine's sources. A change comes with a test that fails without it.

- The test helpers the desktop's tests share with the engine's (`FakeProvider`, `SunnyDays`, `MemoryKeychain` and others) are among the engine's tests, packed as a test-jar.
- The contract tests (`HttpGetContractTest`, `FilePrivacyContractTest`, `KeychainContractTest`) check what every implementation of an engine seam must do; each platform's implementation extends them.
- `./mvnw -pl :car-charge-planner-engine verify` builds and tests the engine alone; a change to it still needs the full `./mvnw verify` before the pull request.

The tests never touch the network, your keychain or your desktop: the providers replay recorded answers, the Linux keychain and notification tests run on a private D-Bus, the Windows keychain test uses an entry of its own, `DesktopAppSmokeTest` starts the app headless with a fake tray host and a proxy that refuses every connection, and no test puts a window or tray icon on your desktop.

The Linux tests that need a system program (`dbus-daemon`, `gnome-keyring-daemon`, `desktop-file-validate`) skip when it is not installed; with `CCP_REQUIRE_PLATFORM=1`, as in CI, they fail instead, so a missing package cannot hide as a skip. On Debian and Ubuntu the packages are `dbus-daemon`, `gnome-keyring` and `desktop-file-utils`.

All JavaFX tests share one headless platform, so a test class that uses it is marked `@FxTest`; it fails when the JavaFX thread threw an exception nothing caught. A test that only makes sense on one system says so with `@EnabledOnOs`; the others use the location classes, not hard-coded folders.

### Architecture tests

A few ArchUnit rules in each module (`EngineArchitectureTest`, the desktop's `ArchitectureTest`, the Android app's `AppArchitectureTest`) keep the engine free of any user interface and of its clients, the packages free of cycles, and the desktop from knowing the platforms. Network, TLS and log rules keep API keys and locations safe: only a client's one `HttpGet` opens connections or touches TLS, and no class that handles a request's address logs. Nothing is frozen: a rule must pass on the code as it is.

## What is tested where

| When | Where | What |
| --- | --- | --- |
| Every pull request and push to `main` | Linux and Windows CI (`ci.yml`) | `./mvnw -B clean verify`, on Linux with `-Pcoverage` and `CCP_REQUIRE_PLATFORM=1`. |
| A change to `engine/`, `docs/example-engine.json`, a `pom.xml`, the Maven wrapper or `ci.yml` | Linux CI (job `engine-java17`) | The engine's tests on Temurin 17. Not required. |
| A change to a `pom.xml`, the test set-up or `platform.windows`, before the pull request | Windows over ssh, by the maintainer | `mvnw.cmd -B clean verify`. |
| A change to `tools/`, `src/packaging/`, a `pom.xml` or the Maven wrapper | Linux and Windows CI (jobs `linux-packages`, `windows-installer`) | The packages installed, run and removed. Not required. |
| Weekly and by hand | `mutation.yml` | PIT on the engine's plan, and the tests in a random order. |
| A change to `android/`, `engine/src/`, a `pom.xml` or `android.yml`; every push to `main` | Linux CI (`android.yml`) | The Android build, lint and `check`; the debug APK is kept 14 days. Not required. |
| A release, and `release.yml` by hand | An API 29 emulator | The instrumented tests. The release also builds and tests both apps on the exact Java it ships. |
| Before each release | The maintainer's machine and real desktops | `./mvnw test -Plive` and the checklist below. |

### Coverage

`./mvnw verify -Pcoverage` (Linux only) writes JaCoCo's report to each module's `target/site/jacoco/` and fails when a part's covered lines or branches drop below its floor; the floors are in the `pom.xml` files and, for the Android app, in `checkCoverage` in `android/app/build.gradle.kts`. Each module counts only what its own tests cover.

The wiring classes (`Main`, `start.DesktopApp`, `host.Host`, the `*Parts` classes) are left out, as `DesktopAppSmokeTest` runs them in a JVM JaCoCo does not see, and so is `platform.windows`, whose tests run on Windows only. The floors are a point or two below what was measured; raise them when the tests grow, rather than writing tests for the number. **A floor is never lowered without the maintainer**: when a change misses one, the work stops and goes to the maintainer with the numbers.

### Mutation testing

PIT changes the code in small ways and checks that a test fails for each change. It runs on the engine's plan:

```bash
./mvnw -Ppit -pl :car-charge-planner-engine -am test-compile pitest:mutationCoverage@engine     # report: engine/target/pit-reports/engine/index.html
```

A mutant that survives is a missing test or code that does nothing; look at it before you raise or lower the threshold. A surviving mutant in new code of `engine/plan` must be fixed: a test that kills it, or the dead code removed.

### Random order

`./mvnw verify -Dsurefire.runOrder=random` runs the test classes in a fresh order and prints its seed; `-Dsurefire.runOrder.random.seed=<seed>` repeats it.

### Live providers

The tests tagged `live` (`LiveProvidersTest`) ask the real forecast services whether their answers still read as the recorded ones do. They are left out of every build; `./mvnw test -Plive` runs only them.

## Before a release

On a real desktop, with the packaged app (see [Packaging](packaging.md)):

- [ ] `./mvnw test -Plive` passes.
- [ ] The tray icon shows and reads well on KDE Plasma and Windows 11, each with a light and a dark panel or taskbar.
- [ ] Clicking a notification opens the dashboard (`car-charge-planner test-notification` shows one).
- [ ] In a desktop session the API key is kept in the keychain; without one it falls back to `secrets.json` (the log says where).
- [ ] Start at login switches on and off.
- [ ] Install, start, quit and uninstall: the Linux packages and the Windows installer.
- [ ] At 150% and 200% scaling nothing is cut off.
- [ ] Switching the system between light and dark while the app runs switches the app.
- [ ] A second start shows the running app's dashboard and ends.
- [ ] Refresh the screenshots if screens changed (see [Pictures in the documentation](packaging.md#pictures-in-the-documentation)).

## What a test should do

- Test behaviour someone depends on: a plan, a saved file, a request sent, a message in the right language. Assert the effect, not that a mock was called or a widget exists.
- Every test must be able to fail when the behaviour breaks. Prefer exact expected values over "does not crash" or "is not null".
- Don't pin exact UI wording, node geometry or private fields. Go through the public method, the model or the saved result.
- One behaviour, one test; the same path with other inputs is a `@ParameterizedTest`. A rule shared by all providers belongs in the conformance kit.
- Checks on the repository itself (docs, packaging, bundles) only when they are cheap and catch a real mistake.
- A test that starts the app or uses real timers waits for a condition, never a fixed sleep.
- Don't test test helpers, fixtures or constants. The test name is the documentation: comment only what is surprising.

## Reporting how it runs on your desktop

The app is developed on KDE Plasma under Wayland and checked on Windows. If you try it on another Linux desktop, please open a **Does it work on my desktop?** issue.

To check the notifications, run `car-charge-planner test-notification` while the app runs. Check that the notification shows the app's name and icon, then click it: the dashboard should open and come to the front. In the report, say whether that worked, and if not, which notification daemon your desktop uses.
