# CI, releasing and dependencies

## Continuous integration

The workflows are in `.github/workflows/`:

- `ci.yml`, for every pull request and every push to `main`: `./mvnw -B clean verify` on Linux (with `dbus-daemon`, GNOME Keyring and `desktop-file-validate`, `CCP_REQUIRE_PLATFORM=1` and the coverage floors) and on Windows; the engine's tests on Java 17 (`engine-java17`) when the engine, a `pom.xml` or the Maven wrapper changes; and, when `tools/`, `src/packaging/`, a `pom.xml` or the Maven wrapper changes, the packages as a release builds them, installed, run and removed again (`linux-packages`: the `.deb` and `.rpm` in Debian and Fedora containers; `windows-installer`: the installer on the runner). A change to documentation only (`*.md`, `docs/` except `docs/example-engine.json`, `LICENSE`, `NOTICE`, `.github/ISSUE_TEMPLATE/`) skips the builds, and GitHub counts a skipped job as passed.
- `android.yml` builds the Android app, its test APK and the release build, and runs lint and `check`, for a pull request that touches `android/`, the engine's sources, `docs/example-engine.json`, a `pom.xml` or the workflow, on every push to `main` and by hand; see [CI for the app](android.md#ci-for-the-app).
- `release.yml` makes a release; see [Releasing](#releasing).
- `mutation.yml` runs PIT on the engine's plan and the tests in a random order, weekly and by hand; see [What is tested where](testing.md#what-is-tested-where).

The actions are pinned to a full commit SHA, with the version in a comment beside it: update both together. Every workflow has `contents: read`, and only the release job may write.

### Repository rules

GitHub's rulesets hold `main` and the tags:

- `main` cannot be deleted or force-pushed, and every change reaches it through a pull request with one approving review: a new push dismisses an earlier approval, and every review thread must be resolved.
- The required checks of `main` are `changes`, `linux` and `windows` of `ci.yml`. The other jobs are not required: look at them before merging.
- A repository admin may bypass the `main` rules only through a pull request, never with a direct push, which is how the maintainer merges their own pull requests.
- Tags `v*` can be created, moved or deleted only by a repository admin.
- The environment `android-release` holds the Android release key's secrets, `ANDROID_KEYSTORE_BASE64` and `ANDROID_KEYSTORE_PASSWORD`, asks the maintainer to approve every job that uses it, lets no admin bypass that, and has one deployment rule of type tag. Once, before the first `v*` tag, set that rule's pattern to `v*` (it was `android-v*`), or `sign` cannot get the key; a rule of type branch would let a branch named `v…` ask for the key.

Private vulnerability reporting, secret scanning and push protection are on.

## Releasing

The desktop and Android apps have one version, `<revision>` in the parent `pom.xml` at the root, `X.Y.Z` with a minor and patch version below 100: every Maven module inherits it, and the Android build reads it and works out the version code from it (major × 10000 + minor × 100 + patch). It is the version of the last release until the next release's pull request sets it; there is no snapshot version. `CHANGELOG.md` has one section per release, `## [X.Y.Z] - YYYY-MM-DD`, with an `### Android` part when the Android app changed. To release X.Y.Z:

1. Go through [Before a release](testing.md#before-a-release) and [Check on a phone before an Android release](#check-on-a-phone-before-an-android-release). To try the whole release first, run `release.yml` by hand on `main` (Actions, Release, Run workflow): it builds, tests, packages and scans everything and runs the emulator, but signs nothing and makes no draft.
2. In a pull request, set `<revision>X.Y.Z</revision>`, turn `## [Unreleased]` in `CHANGELOG.md` into `## [X.Y.Z] - YYYY-MM-DD` with a new empty `## [Unreleased]` above it, and add its link line at the end (`[X.Y.Z]: https://github.com/Enadeag/car-charge-planner/compare/vA.B.C...vX.Y.Z`).
3. After the merge, tag that commit `vX.Y.Z` and push the tag. `release.yml` stops when the tag is not `v` plus the version in `pom.xml` or `CHANGELOG.md` has no section for it. It then builds and tests both apps; packages the Linux tar.gz, `.deb` and `.rpm` and the Windows installer, each with its SBOM, and installs and runs them; builds the unsigned APK and checks it; runs the Android instrumented tests on an API 29 emulator; and stops when OSV-Scanner finds a known vulnerability in an SBOM. The builds use one exact Java (`JAVA_DESKTOP`, `JAVA_ANDROID` in the workflow) and no cache.
4. Approve the job `sign` (environment `android-release`). It checks the unsigned APK (the build job's SHA-256, unsigned, app ID, version name and code, not debuggable, not test-only), signs it with `apksigner` (v2 and v3, no v1) and checks the signed APK: one signer, not the debug key, the certificate recorded in `android/release-certificate.sha256`. `tools/android-sign.sh` does the signing and the checks.
5. The job `release` checks every file it downloads against the SHA-256 the job that made it reported, writes `SHA256SUMS` over the seven files, attests where they were built (`actions/attest-build-provenance`) and makes a draft release "Car charge planner X.Y.Z" with the changelog section and a link to [Installing](../install.md). Read the draft, install its APK on a phone over the previous release, and publish it by hand.

The signed APK is also a run artifact, `android-signed-apk`, that any signed-in user can download until it expires after one day; when the maintainer rejects a draft, they delete the draft and the workflow run. A run that fails leaves nothing to clean up but a draft it may have made; a pushed tag is never moved, so a fix that needs a new commit is released as the next patch version.

### The Android release key

Made once, outside the repository folder, under a file name that carries no personal detail: `keytool -genkeypair -keystore <file>.p12 -storetype PKCS12 -alias release -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=Car Charge Planner"`, with an offline backup of the keystore and its password, as a lost key means the app can never be updated again (ADR 0010). `ANDROID_KEYSTORE_BASE64` holds the keystore in base64 on one line (`base64 -w0 <keystore>`), and `ANDROID_KEYSTORE_PASSWORD` is the password of both the keystore and the key. `android/release-certificate.sha256` records the SHA-256 fingerprint of its certificate, read with `keytool -exportcert -keystore <keystore> -alias release | sha256sum | cut -d' ' -f1`; it changes only with a new key, which existing installs would refuse as an update.

### Check on a phone before an Android release

The tests show what the app draws, not what a person sees. Before each release (step 1 above) the maintainer checks these on a real phone, in light and dark, at the largest font size, and with a keyboard:

- **Large fonts:** the set-up, the dashboard, the dialogs and Settings at the largest font size and on a small phone (320 dp), also on its side and with the keyboard open: nothing is cut off, the date and time pickers reach all their parts, and the keyboard does not cover the field being typed in.
- **Contrast and colour:** the cards, the chart, the battery bar, the chip's colours and the icons of Settings' list on the wallpaper's colours, in light and in dark; every colour comes with a word or sign.
- **Keyboard:** with a keyboard, Tab reaches every control, a held or busy control keeps the focus through a save, and Enter and Escape do what the buttons do.
- **A notification's tap** (a tap goes through the app's own alias, `.NoticeTap`, so a forged intent opens nothing): tap a battery check and its "Enter battery level" action with the app open on the dashboard, in the background, and from the recent apps; each reaches the one open app, not a second copy of it (one Back leaves the app), opens the entry of the battery level with the focus on its field, and takes the notification away.
- **The release build:** the signed APK of the draft (step 5), installed over the previous release, starts and plans, since no test runs the R8 build on a device.
- **Not about access, on the same phone** (#347, #362): typing on a Samsung phone gives one warning and no crash; an alarm comes, late at most an hour, while the phone saves battery; Samsung's path of the note on #279; a notice from the background is in the phone's language.

### Java updates

The packages bring the release's Java runtime, `JAVA_DESKTOP` in `release.yml`, so a user's app gets Java's security fixes only through a new release. Java's security updates come quarterly, on the third Tuesday of January, April, July and October. After each one:

1. Read the advisory of the OpenJDK Vulnerability Group (<https://openjdk.org/groups/vulnerability/advisories/>) and check which fixed vulnerabilities reach the app: the modules it links are in `src/packaging/jlink.args` and in the SBOM; what matters most is what a forecast provider's answer reaches: TLS, the HTTP client and the JSON parsing.
2. Once Temurin has the update, set its exact version (such as `25.0.5+11`) in `release.yml` in a pull request, with the newest Temurin 21 in `JAVA_ANDROID`, which only builds the APK.
3. When a fixed vulnerability reaches the app, release a patch version on the new runtime; otherwise the next release takes it along.

## Dependencies

Each module declares every library its code uses directly in its own `pom.xml`, also one that already comes in through another library or module, without a version: the versions are in the parent `pom.xml` (`dependencyManagement`, and the plugins' in `pluginManagement`). `./mvnw verify` runs `dependency:analyze` in every module and fails on a library that is used but not declared, or declared but not used. A library that is only found at run time and never named in the code (such as the SLF4J binding) goes in the list of ignored ones in the parent, with the reason. Keep the third-party table in [docs/privacy.md](../privacy.md#third-party-software) up to date.

Dependabot (`.github/dependabot.yml`) opens one pull request a week per ecosystem (Maven, Gradle, GitHub Actions) with the minor and patch updates, and one per major update, a week after their release; CI builds them like any other. On a Maven pull request that changes `javafx.version`, run `sh tools/update-dependencies.sh` on its branch: it downloads both JavaFX jmods and writes their checksums to `src/packaging/javafx-jmods.sha256`, which the packaging scripts check every later download against. The checksums are trusted on first download from Gluon over HTTPS, cross-checked against Gluon's published `.sha256`; the review of the diff catches a change to an existing line or an unexpected file name. Commit it to the pull request, and let `linux-packages` and `windows-installer` run. No workflow writes to a pull request (#484).

**Jackson stays on 3.2.x.** `jackson-core` 3.3 uses `java.lang.invoke.VarHandle` in `BufferRecycler`, which Android has only from API 33, and the Android app's minSdk is 29. Dependabot leaves Jackson 3.3 and newer out, in `pom.xml` and in the Android catalog; before trying a newer one by hand, check whether `BufferRecycler` still imports `VarHandle` on that tag, and change both files. Decided on 2026-11-28 (#556).

### Versions in the Android build

The Android build declares the engine's libraries again, in `android/engine/build.gradle.kts` and the catalog's `engine` bundle, with their versions in `android/gradle/libs.versions.toml`. Jackson, slf4j, JUnit, AssertJ and ArchUnit have the same versions there as in the parent `pom.xml`: to update one, bump the version in `pom.xml` and in `libs.versions.toml`. Dependabot's Maven and Gradle pull requests come separately: merge both. A change to the engine's libraries themselves changes `engine/pom.xml` and the Android build alike.

### Licence files

Each library the app brings at run time, also one that comes in through another library, needs its licence text in `src/packaging/legal/`, which the packages carry in their `legal` folder: one file per component, starting with its name, an `Artifact: groupId:artifactId` line per jar it covers, its source and its licence, then the licence and notice texts as the jar's `META-INF` has them (or the project's own `LICENSE` at that release when the jar has none). `PackagingTest` fails when a runtime library has no file there, or a file names a library the app no longer brings. The app's own modules (`nl.enadeag:*`, such as the engine's jar) are under the app's own licence and need no file.

The Android app keeps its own files in `android/legal/`, in the same form; the build copies them, with `NOTICE`, `LICENSE` and `ADDITIONAL-TERMS.md`, into the APK's assets (see [The Android app](android.md)). No check compares them with the release build's libraries: when a dependency is added, look in its jar's or aar's `META-INF` for a licence or notice file, and add or extend a file there. Every library under the Apache License 2.0 gets an `Artifact:` line in `android/legal/apache-2.0.txt`; a library under another licence, or one whose jar has a `NOTICE`, gets a file of its own. `android/legal` holds plain UTF-8 `.txt` files only, each starting with its title, as the APK carries every file in it.
