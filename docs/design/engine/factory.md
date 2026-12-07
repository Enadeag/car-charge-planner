# Engine: the factory

Decisions about how each app makes its engine. Each says what holds now and ends with the issue that settled it.

- [The engine factory](#the-engine-factory)

### The engine factory

- Both apps make their engine with `Engine.inFolder`, which gives it `Providers.standard` and puts its files in one data folder: the forecast cache in `forecasts`, `announced.json`, `battery-checks.json`, `away.json`, `battery.json`; these names are the factory's alone, apart from an older version's `trips.json` and `trip-notices.json`, which `TripConversion` reads once and removes (#389, ADR 0012).
- On Android the settings file, `Engine.CONFIG_FILE_NAME` (`engine.json`), is in the data folder too. The desktop passes its path, as its settings file is in its config folder or named with `--config=` (#389).
- Each platform passes the rest: the http client, `PrivateFiles`, its own `ApiKeys`, the notifier and the clock (the desktop `Clock.systemUTC()`, Android the app's clock) (#389).
- No platform passes a "planner" executor: the engine has no thread, no `start` and no `stop`. The desktop's timer that plans every minute and after each change is the desktop's own `start.PlanSchedule`, on an executor its root makes (ADR 0005) (#392).
- The factory does no I/O and adds no checks: nothing is created, read or checked until the engine's first read or write. No argument may be null (#389).
- The factory keeps ADR 0005's one composition root per app: a static method without state that each app's root calls, while each root makes and passes the parts that differ per platform (#389).
- `Providers.standard(http)` gives Open-Meteo, then Forecast.Solar: the order both apps offer them in, and the first is the primary provider set-up drafts on both apps (`SetUpWindow`, `SetUpSession`). A new provider is added there once ([docs/providers.md](../../providers.md)) (#389).
- Each of the engine's file classes (`ConfigFile`, `AwayFile`, `BatteryFile`, `SecretsFile`, `AnnouncedWindows`, `ToldChecks`, `TripConversion`, `ForecastCache`) and the desktop's `AppSettingsFile` takes a `Clock`, which `StoredFile` names a file set aside with; `StoredFile` has no constructor that reads the system's clock (#285).
- `Engine.inFolder` hands its clock on to the files it makes; each app's composition root passes its own where it makes one itself (#285).
