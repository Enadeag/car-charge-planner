# Android: build, tests and CI

The reasons behind the Android build that the build files do not give. How to build, test and release is in [docs/dev/android.md](../../dev/android.md) and [docs/dev/ci-and-releasing.md](../../dev/ci-and-releasing.md).

### SDK levels and dependencies

- The screen tests use Espresso 3.7.0, because the 3.5.0 that Compose's test rule brings calls `InputManager.getInstance()`, which Android 17 removed; the instrumented tests keep 3.5.0 while the emulator runs API 29 (#321).
- One test of the notifications card's refusal in `HomeScreenTest` runs on SDK 36, because Robolectric 4.17 counts the manifest's permissions as granted on 37 (#321).
- The release network security configuration names `localhost`, `127.0.0.1` and `::1` with plain http refused, because Android otherwise adds its own configuration that allows plain http to the device itself; naming one keeps Android's out, so every other spelling is refused too (#383).
- `ACCESS_LOCAL_NETWORK` is not declared, so a server on the owner's own network cannot be reached on Android 17 and later; whether to support it is #505.
- Dependabot has no ignore entries for the AndroidX libraries: every update is a pull request behind CI and review (#321).

### Debug build

- The debug build has its own id (`.debug`) and is signed with the public `android/app/debug.keystore`, so it can never update the released app (#355).
- `checkReleaseNotDebugSigned` judges a build type by its effective signing config, so no way of naming the debug key slips through (#355).

### StrictMode

- Only a violation with a frame in `nl.enadeag.carchargeplanner.` crashes, because a phone's own input code reads files on the main thread; the crash is posted to the main looper, never thrown inside a vendor's code (#347).
- The parts that ask for the app's folders are made with the disk policy lifted (`beforeThePolicy`), because Robolectric runs each test's application on a main thread where an earlier test set the policy already (#382).

### Tests

- Screen tests run on Robolectric only, with explicit checks (name, role, 48 dp, scrolling at font scale 2) in place of Compose's accessibility checks, which find nothing there; what a person sees is checked on a phone before a release (#314, #435).
- The emulator job runs in the release only (#603). Its AVD is made anew and booted cold each run, because boots from a cached snapshot sometimes lacked the `input` service (#371).

### Licence files

- The files in `android/legal` are kept by hand, without a licence plugin; a new library's licence is added by hand (#331, #603).
- The GPLv2 §3 source of `desugar_jdk_libs_nio` is offered by pointing at its upstream commit, as the desktop does for OpenJDK (#331).

### R8

- The release build is shrunk by R8 but not optimised (`-dontoptimize`): R8 cannot keep the source lines while it optimises, and the log is to show the real file and line without a mapping file. The APK is 9.4 MB, against 5.0 MB optimised and 30.1 MB unshrunk (#485).
- R8 renames nothing (`-dontobfuscate`), so no `mapping.txt` goes with a release (#485).
- The rules file holds only rules something needs: no `-keep` of all of Jackson and no `-dontwarn **` (#485).
- Resources are not shrunk until #503 decides.
- The debug build stays unshrunk, as Robolectric and coverage run on it (#485).

### Release

- The version code is worked out from the one version (major × 10000 + minor × 100 + patch), so no second number has to be kept (#603).
- Each release job touches only what it needs, so the key never meets Gradle's plugins and the write token never meets the key (#272).
- Only APK Signature Schemes v2 and v3: Android 10 reads v3, so v1 would add nothing (#272).
- No cache in the release workflow, so no other run can change what is built or signed (#272).
- Gradle's dependency verification was dropped (#577): it served the reproducible build F-Droid needed, broke every Dependabot update, and the Maven build has no such check.

### Icon

- The car carries the meaning: white on the green has a contrast of 4.1:1, the sun's yellow under 3:1, so the sun is decoration (#486).
- The car's windows and wheel arches are holes in one path (`evenOdd`), so the themed monochrome icon shows them (#486).
- `ic_launcher_foreground`, `ic_launcher_monochrome` and `ic_stat_charge` are the source of the icon: a change to the icon changes all three (#486).
