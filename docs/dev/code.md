# Code

## Java versions and the editor

CI and the release use Java 25 (see [Java updates](ci-and-releasing.md#java-updates)). A newer JDK on your machine compiles the desktop for Java 25 and the engine for Java 17, but runs the tests on the newer runtime, which can behave differently; when a test passes for you and fails in CI, or the reverse, try JDK 25. `exec:exec` starts the app with the JDK that runs Maven (`JAVA_HOME`).

The engine is held to Java 17 (`--release 17`), because the Android app compiles its sources and Android reaches only about as far as Java 17 ([ADR 0010](../adr/0010-android-app.md)); the desktop may use what the engine may not. CI also runs the engine's tests on a real Temurin 17. In the engine, without Java 21's features:

- name an unused caught exception or lambda parameter `ignored`;
- read a record's parts after a plain `instanceof` with a type pattern;
- write a choice between the cases of a sealed type as an `if`/`else` chain that ends in a `throw`, with a test for every branch, as the compiler no longer checks that every case is covered;
- write `get(0)`, `get(size() - 1)` and `remove(size() - 1)` for `getFirst()`, `getLast()` and `removeLast()`.

`.editorconfig` holds the house style: UTF-8, LF, 4 spaces (2 in XML, YAML, JSON and scripts), lines of at most 120 characters, except Markdown, where a paragraph is one line. There is no formatter. In IntelliJ IDEA, set Maven home to *Bundled*: its Maven connector fails on the wrapper's Maven.

## Code layout

Everything is in the package `nl.enadeag.carchargeplanner`:

| Module | Folder | What it holds |
| --- | --- | --- |
| `car-charge-planner-engine` | `engine/` | The package `engine`: planning, forecasts and the stored data, with no user interface or platform, so the Android app can share it. Its test helpers also go in a test-jar. |
| `car-charge-planner-desktop` | `desktop/` | The desktop app and its tests, texts and icons. |
| `:app`, `:engine`, `:engine-lint` (Gradle) | `android/` | The Android app in Kotlin with Compose, the engine compiled for it, and the build's checks; see [The Android app](android.md). |

The desktop's parts depend one way. `Main` and the packages `start`, `platforms`, `cli`, `logging` and `host` are the composition root, the one place where the parts are made and handed to each other. `desktop.system` holds the ports each platform implements, filled by `platform.linux` (D-Bus clients of our own) and `platform.windows`. `desktop.dashboard` and `desktop.settings` are the windows, each with a sub-package per part that knows no other. `instance` keeps one running copy per user.

Nothing slow runs on the JavaFX thread: a window hands work that can wait on the keychain, a file, the system or the network to `desktop.app.Background`, which runs it on a virtual thread and hands the outcome back.

Every change of the engine's stored data tells the engine's `ChangeListener`s, also when it failed; `EngineChangeListenerTest` fails on a public method it does not know as a read or a change. `AwayFile` reads, changes and writes as one step, so no client needs a lock of its own.

How to add a forecast provider is in [docs/providers.md](../providers.md). `CONTEXT.md` explains the project's words, and `docs/adr/` records the larger decisions.

## Javadoc

Everything that is `public` carries full Javadoc, in every module; `./mvnw verify` fails on any doclint finding at the `public` level in the main sources. Everything else gets a comment only where the reason does not show from the code.

- Classes, interfaces, methods and constructors: a main description, then every `@param`, `@return` and `@throws`. Each `@param` states the intent of the value (what it is for, whether it may be null or empty, its units and range), never a tautology such as "@param volts the volts".
- Records: every component gets an `@param`, plainly as data, such as "@param volts the voltage per phase in V, more than 0", never how it is used.
- Enum constants, public fields and nested types get a line.

## Comments

Write one only when it says something the name, signature and types cannot.

- Comment the why: a decision, a constraint, a trade-off, an edge case, a unit the types don't show.
- Always comment a workaround for a library, saying what breaks and why.
- No ticket numbers, no history ("used to", "as before"), no section banners. Delete a comment that restates the next line.

## Types and invariants

- **Strict types.** A value with a meaning of its own gets a type of its own (`Percent`, `ProviderId`, `Coordinates`), and a choice is an enum (`Phases`, `Freshness`), not an `int` or a pair of booleans.
- **`Optional` where absent is a real case**, for return values and record components only; never a field, a parameter or a collection. A method that may get nothing comes in two, or takes a type that names the none case.
- **Plain invariants.** A record checks its own rules in its constructor, each as a plain `if` and `throw new IllegalArgumentException(...)` naming the value and what is allowed, without a helper. A range check on a `double` refuses NaN explicitly. The Javadoc states the same rule.
- **No catching `NullPointerException` or `Throwable`**, but in `platform.windows.Advapi32`, because `MethodHandle.invokeExact` declares `Throwable`. `CatchClausesTest` checks this.

## Logging

The desktop writes its log to `car-charge-planner.0.log` in its data folder (`~/.local/share/car-charge-planner` on Linux, `%LOCALAPPDATA%\car-charge-planner` on Windows; Settings, About shows it), rotated at 1 MB, readable only by you, and to the terminal when it runs in one. It logs from INFO; set `CAR_CHARGE_PLANNER_LOG_LEVEL=DEBUG` or `TRACE` for more of the app's own records. The Android app logs to Logcat only, from DEBUG in the debug build.

In the code, log through `System.Logger` in the desktop app and through slf4j (`LoggerFactory.getLogger(X.class)`, text concatenated, no `{}`) in the engine and the Android app, so each platform binds it to its own log. The engine logs at debug or above, as its trace would never reach the desktop's log. Log a change of state, such as a provider that starts failing, not what happens every minute. **Never log an API key, a request's address (it can hold a key) or the home's coordinates**; the provider conformance kit checks this.
