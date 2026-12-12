# Car Charge Planner

A tool that tells the owner each day when to charge their electric car so that as much of their own solar energy as possible is used.

The words the texts use for these terms, per language, are in [docs/translating.md](docs/translating.md).

## Language

**Owner**:
The person who runs the app for their own home, car and solar panels, and the only one whose files and keys it keeps.
_Avoid_: User, customer, driver

**Feed-in**:
Solar energy that is produced but not used in the home or car, and flows back to the grid. The thing the owner wants to minimise.
_Avoid_: Return, export

**Self-consumption**:
The share of produced solar energy that is used on-site (home or car) rather than fed in. The primary quantity the tool maximises.
_Avoid_: Own use, direct use

**Charge window**:
A contiguous period of the day that the tool recommends for charging the car: the time with enough surplus while the car is home, however full the car is.
_Avoid_: Slot, charge time, window (on its own)

**Charge current**:
The current in amperes, per phase, that the owner sets in the charger's app for a charge window. Always shown with the charge power it gives.
_Avoid_: Amps, charge speed

**Charge power**:
The charging rate (kW) that a charge current gives on the charger's phases, chosen to match the expected solar surplus.
_Avoid_: Charge speed, charge rate

**Surplus**:
Solar production minus the house's own use at a given moment; what is left over for the car (or would be fed in).
_Avoid_: Excess, spare solar

**Solar share**:
The part of a charge window's energy that comes from the owner's own solar panels, in percent.
_Avoid_: Sun share, sun (for solar power)

**Baseload**:
The power the house uses without charging the car, as an average over the whole day, night included. The settings keep it in kW; the screens ask for it as kWh per day and call it "Household use" ("Verbruik van het huis"), with what an energy supplier shows per day as the source.
_Avoid_: House use, standby use

**Weekly away period**:
A span of time on one weekday, every week, when the car is not at home and so cannot be charged, such as Thursday 06:00–19:00.
_Avoid_: Recurring away time, absence, trip

**One-off away period**:
A span of time on specific days, entered on the dashboard, when the car is not at home: all day or between two times.
_Avoid_: Away day, absence, trip

**Planning margin**:
The share of the forecast surplus the plan counts on; lower is more cautious.
_Avoid_: Safety factor, buffer

**Import tolerance**:
The grid energy a charge window may draw before its charge power is lowered.
_Avoid_: Grid allowance, import limit

**Announcement**:
A notification that tells the owner, the notification lead time before a charge window starts, what to set in the charger's app. When each is told is in [docs/design/engine/rounds-and-notices.md](docs/design/engine/rounds-and-notices.md#notices).
_Avoid_: Reminder, alert

**Notice**:
Anything the app tells the owner of its own accord, shown as a notification: an announcement, and on Android the problem notice. The engine decides the announcement; the problem notice is the Android app's own, which says that the forecast cannot be updated until the owner fixes a problem ([docs/design/android/notifications.md](docs/design/android/notifications.md#problems-notification)).
_Avoid_: Alert, message, notification (the way a system shows a notice)

## Setting up

**Set-up**:
The guided first-run process in which the owner describes their system (location, panels, charger, and optionally the weekly away periods; the baseload keeps its typical value) so a plan can be made. Short for what the owner does once; the ongoing editing of values is Settings.
_Avoid_: Onboarding, configuration, wizard (the wizard is only the form set-up takes)

**Not set up**:
The state before set-up was finished: there is no settings file yet, so no forecast is fetched and no plan is shown, only a way into set-up.
_Avoid_: Unconfigured, first run (first run is the moment, not the state)

**Unusable config**:
A settings file that is there but cannot be used, because it cannot be read, holds a value that is not allowed, or was written by a newer version of the app. Unlike not set up, the owner fixes the file rather than going through set-up, or updates the app for a file of a newer version; what each app offers is in [docs/design/engine/files-and-settings.md](docs/design/engine/files-and-settings.md#files-of-a-newer-version-and-damaged-files).
_Avoid_: Broken config, not set up (that is the state without a file)

**Settings file**:
The file that holds the description of the owner's system, the planning preferences and the forecast providers; the app settings are in a file of their own. In the code `EngineConfig` is this file in memory and `ConfigFile` reads and writes it; the names stay, the prose says settings file.
_Avoid_: Config file, configuration, engine config

**Panel array**:
Solar panels that share one tilt and one direction, described by their number and the power per panel, or the year they were placed when the power is not known, and by their tilt, direction, losses and an optional name; their size in kWp follows from these. A home has one or more (an east and a west roof, a garage); the forecast is the sum of all of them. The rules are in [docs/design/engine/files-and-settings.md](docs/design/engine/files-and-settings.md#panel-arrays-count-power-per-panel-and-year).
_Avoid_: Plane (the forecast services' word), string (an electrical term), roof

**Typical value**:
A common value the app fills in for a setting when the owner does not know theirs ("I don't know"). The settings file keeps it apart from the owner's own values until the owner enters one of their own.
_Avoid_: Default, assumed value, guess

**Planning preferences**:
The owner's choices about how the plan is made: the planning margin, the import tolerance, the minimum window length and the notification lead time. Kept by the engine beside the description of the system; never a typical value.
_Avoid_: Planning settings, options

**App settings**:
The desktop app's own settings (the Android app keeps its own phone preferences, such as "Wi-Fi only"): whether it shows itself as a tray icon or a window, its language and whether it looks light, dark or as the system does. Kept by the desktop app, not the engine, so they stay on the computer even when the engine runs elsewhere.
_Avoid_: Preferences, interface config

**Place search**:
Finding a place's coordinates and time zone from a name or postcode the owner types. A forecast provider may offer one; the typed text goes to the primary provider, and without one the owner types coordinates.
_Avoid_: Geocoding, location lookup, address search

**Place name**:
The name of the place the owner chose from the place search, kept in the settings file with the home's coordinates, as the result's label read then ("Utrecht, Netherlands"). It belongs to those coordinates: typed coordinates that differ from them drop it, and without one the Location page says no place is chosen yet.
_Avoid_: Address, location name, city

**Charger phases**:
Whether the charger charges on one phase or three. Each amp delivers three times the power on three phases, and so does the minimum charge current.
_Avoid_: Single/three-phase connection (the home connection can have three phases while the charger uses one)

**Charge power at home**:
The power the car charges with at home, which the owner chooses from a few common powers or "Other". A choice stands for the charger phases and the highest charge current; the settings keep those, not the kW. The powers and their rules are in [docs/design/engine/files-and-settings.md](docs/design/engine/files-and-settings.md#the-charge-power-at-home).
_Avoid_: Charger power, charger size, wallbox rating

## Forecasts

**Forecast provider**:
A service the app asks for the expected solar power of the owner's system over the next days. The app hands it a description of the system and gets back power per forecast step.
_Avoid_: Weather source, weather service, API

**Primary provider**:
The forecast provider the owner chose to ask first; its place search is the one set-up and Settings use.
_Avoid_: Main provider, default provider

**Fallback provider**:
A second forecast provider, chosen in Settings, asked only when the primary provider has no forecast that is still usable.
_Avoid_: Backup provider, secondary source

**Forecast step**:
One span of time in a forecast, such as a quarter of an hour or an hour, with the expected solar power over it.
_Avoid_: Slot, interval, sample

**Forecast freshness**:
How recent the forecast behind a plan is: **fresh** when it was just fetched from the provider, **cached** when it was fetched earlier and it is too soon to ask again, **stale** when a refresh was due but failed and the older forecast is still young enough to use. A forecast too old to use is not stale: there is then no forecast. How a round that uses only the stored forecast tells it is in [docs/design/engine/rounds-and-notices.md](docs/design/engine/rounds-and-notices.md#the-stored-forecast-and-its-freshness).
_Avoid_: Age, outdated, expired

**Cool-down**:
The time after a forecast provider said it was asked too often, until which the app does not ask it again. The dashboard shows the provider as busy until then.
_Avoid_: Rate limit (the provider's rule, not the wait), back-off, cooldown period

**API key**:
The code a forecast provider gives for a paid plan, which the app sends with each request to that provider. Kept in the system keychain, or in a file only the owner can read when there is no keychain; never in the settings files.
_Avoid_: Secret, token, password, key (on its own)

**Refused key**:
A forecast provider answered that it does not accept the API key it was sent. It does not fix itself, so the dashboard warns of it, also while another forecast still gives a plan, and on Android it is a problem. How long the app names it is in [docs/design/engine/rounds-and-notices.md](docs/design/engine/rounds-and-notices.md#a-refused-api-key).
_Avoid_: Invalid key, wrong key (the app cannot tell why the provider refused it), unauthorised

**Secret setting**:
A provider's setting whose value is kept like an API key, in the keychain and never in the settings files, and is hidden on screen unless the owner chooses to show it, apart from the last character typed for a moment when the phone is set to show passwords.
_Avoid_: Secret (on its own), password field

**Keychain**:
The system's safe store for passwords: Secret Service on Linux, Credential Manager on Windows; on Android, a store encrypted with a key from the Android Keystore. Only the Secret Service can be locked; the owner unlocks it outside the app. The Credential Manager and Android's store have no locked state.
_Avoid_: Keyring (only the Secret Service's own word), wallet, vault

## Running on a computer

**Start at login**:
The app launching itself, hidden, when the owner signs in to their computer. A choice in Settings, the same on every system.
_Avoid_: Autostart, run at boot, startup item

**Supported / Beta / Untested**:
How far a system or an integration is known to work. **Supported**: a person checks every release on it. **Beta**: someone has confirmed it on a real system or device, but releases are only tested automatically or by someone not always available. **Untested**: built and tested against documented or recorded behaviour, but nobody has confirmed it on a real one yet.
_Avoid_: Experimental, unofficial, verified

**Dashboard**:
The one screen that shows the plan: the next charge window, today's solar curve and the coming days. It opens from the tray as a popup, or as a window in window mode. The engine's dashboard model gives what the dashboard shows as numbers, hours and flags; each client writes the words and draws it.
_Avoid_: Popup (only one of the places it appears), plan window, main screen

**Engine**:
The part of the app that plans, fetches forecasts and owns all stored data, without any user interface. It runs inside the desktop app and inside the Android app, the same code in both; it does not yet run on its own.
_Avoid_: Backend, server, daemon, core

**Client**:
Anything that shows the engine's plan and passes on the owner's changes: the desktop app's tray, popup and windows, and the Android app's screens and notifications. A client may keep preferences of its own (the desktop's app settings, the Android app's phone preferences), but never the engine's data.
_Avoid_: Frontend, UI (a client is more than its screens)

**Outlook**:
What the engine tells its clients after each planning round: either the plan for the coming days, with where its forecast came from, or why there is no plan (not set up, an unusable config, or no forecast). Either way it names the providers that refused their API key when they were asked, also while a fallback's or an older forecast still gives a plan.
_Avoid_: Status, result, plan (a plan is only one kind of outlook)

**Round**:
One planning round of the engine: it reads the settings, gets the forecast, makes the outlook and tells the notices that are due. A round may ask the providers, as their rules allow, or use only the stored forecast, which asks nobody. When each app makes one is in [docs/design/engine/rounds-and-notices.md](docs/design/engine/rounds-and-notices.md#rounds) and [docs/design/android/notifications.md](docs/design/android/notifications.md#rounds-in-the-background).
_Avoid_: Tick, cycle, refresh (a round need not ask a provider), poll

**Hourly update**:
The Android app's round in the background, about once an hour while the app is closed, that asks the providers for a new forecast; it waits for a network, with "Wi-Fi only" for one without a data limit. Its work is called `hourly-round` in the code.
_Avoid_: Background refresh, sync, polling, hourly round (in texts)

**Desktop app**:
What the owner installs on their computer: the engine and the client together in one program.
_Avoid_: Tray app, the application (too vague)

## Integrations

**Integration**:
Not built yet: only the forecast providers exist today. Built-in code that connects the app to one outside service or device, such as a forecast provider, a smart meter or an inverter. Added to the app by pull request and released with it.
_Avoid_: Plugin, connector, driver, recipe (a recipe is a deferred idea, not an integration)

**Ability**:
Not built yet (no device is read). One kind of thing a device can give or do, such as solar production, house use and grid flow, or the charger's state. The planner asks for an ability without knowing which integration provides it; one integration can offer several.
_Avoid_: Capability, feature, sensor

**Local network (not encrypted)**:
Not built yet. An integration that reaches a device on the owner's own network over plain http, which only a private address allows; Settings is to label it so. What may use plain http today is in [docs/design/engine/rounds-and-notices.md](docs/design/engine/rounds-and-notices.md#fetching-from-the-web).
_Avoid_: LAN, insecure, http mode

**Home Assistant**:
Not built yet. A home automation system some owners run. To this app it is one optional integration among others, never a requirement: the app works fully without it.
_Avoid_: HA, the hub
