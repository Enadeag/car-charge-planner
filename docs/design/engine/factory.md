# Engine: the factory and the architecture tests

Decisions about how each app makes its engine and which rules keep the engine's classes apart from the apps. Each says what holds now and ends with the issue that settled it.

- [The engine factory](#the-engine-factory)
- [The architecture tests](#the-architecture-tests)

### The engine factory

- Both apps make their engine with `Engine.inFolder`, which gives it `Providers.standard` and puts its files in one data folder: the forecast cache in `forecasts`, `announced.json`, `trip-notices.json`, `away.json`, `trips.json`, `battery.json`; these names are the factory's alone (#389).
- On Android the settings file, `Engine.CONFIG_FILE_NAME` (`engine.json`), is in the data folder too. The desktop passes its path, as its settings file is in its config folder or named with `--config=` (#389).
- Each platform passes the rest: the http client, `PrivateFiles`, its own `ApiKeys`, the notifier and the clock (the desktop `Clock.systemUTC()`, Android the app's clock) (#389).
- No platform passes a "planner" executor: the engine has no thread, no `start` and no `stop`. The desktop's timer that plans every minute and after each change is the desktop's own `start.PlanSchedule`, on an executor its root makes (ADR 0005) (#392).
- The factory does no I/O and adds no checks: nothing is created, read or checked until the engine's first read or write. No argument may be null (#389).
- The factory keeps ADR 0005's one composition root per app: a static method without state that each app's root calls, while each root makes and passes the parts that differ per platform (#389).
- `Providers.standard(http)` gives Open-Meteo, then Forecast.Solar: the order both apps offer them in, and the first is the primary provider set-up drafts on both apps (`SetUpWindow`, `SetUpSession`). A new provider is added there once ([docs/providers.md](../../providers.md)) (#389).
- Each of the engine's file classes (`ConfigFile`, `AwayFile`, `TripFile`, `BatteryFile`, `SecretsFile`, `AnnouncedWindows`, `ToldTrips`, `ForecastCache`) and the desktop's `AppSettingsFile` takes a `Clock`, which `StoredFile` names a file set aside with; `StoredFile` has no constructor that reads the system's clock (#285).
- `Engine.inFolder` hands its clock on to the files it makes; each app's composition root passes its own where it makes one itself (#285).

### The architecture tests

- `Providers.standard` is the one class in `engine.forecast` that knows the providers' classes (`EngineArchitectureTest`); the desktop's `ArchitectureTest` keeps the providers out of every class outside `engine.forecast` (#389), and `EngineArchitectureTest` out of the engine's own parts outside it, when the engine is built alone (#285).
- `EngineArchitectureTest` holds the engine's classes, when built alone, to its own copies of the rules with which the desktop's `ArchitectureTest` also sees them: on `java.util.logging`, the console, stack traces, the system locale, the locale of texts, numbers and times, system properties and the environment, the user interface, the providers, and the ports (#285).
- The engine's part of the ports rule is that no class of its own but `NoKeychain` implements `Keychain` (#285).
- They are copies, not a shared factory: the rules differ per module by their exceptions, and the engine's have none of the desktop's; each copy has its own class that breaks it. The desktop's rules stay as they are, so the full build checks the engine's classes twice (#285).
- The engine's rules on the clock, sleep, threads, stack traces, the console, the locale and the system count a method or constructor reference as a call (#285).
