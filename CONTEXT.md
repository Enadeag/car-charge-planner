# Car Charge Planner

A tool that tells the owner each day when to charge their electric car so that as much of their own solar energy as possible is used.

The words the texts use for these terms, per language, are in [docs/translating.md](docs/translating.md).

## Language

**Owner**:
The person who runs the app for their own home, car and solar panels, and the only one whose files and keys it keeps.
_Avoid_: User, customer, driver

**Feed-in**:
Solar energy that is produced but not used in the home or car, and flows back to the grid. The thing the owner wants to minimise.
_Avoid_: Return (the end of a trip), export

**Self-consumption**:
The share of produced solar energy that is used on-site (home or car) rather than fed in. The primary quantity the tool maximises.
_Avoid_: Own use, direct use

**Charge window**:
A contiguous period of the day that the tool recommends for charging the car, chosen to capture the most solar surplus.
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

**Trip**:
A drive from home and back, with a departure, a return and a distance, for which the battery must hold enough energy before the departure. The car is away from the departure to the return. Entered by hand on the dashboard.
_Avoid_: Journey, ride, away period (which has no distance)

**Departure**:
The moment the car leaves on a trip; the energy for the trip must be in the battery by then.
_Avoid_: Deadline, start

**Return**:
The moment the car is back home from a trip; charging after it counts as after the return on the battery's levels of the day the trip leaves.
_Avoid_: Arrival, back home

**Trip surcharge**:
The share added to the average consumption for the energy of a trip, as long drives use more (15% unless the owner changes it).
_Avoid_: Margin, buffer

**Daily distance**:
How far the car is driven on a normal day, such as for shopping, school or sport; the trips the owner enters come on top of it.
_Avoid_: Other driving, distance per day, average distance

**Charging hours**:
The hours in which the owner can start a charge (07:00–22:00 unless the owner changes it), both ends included; they may span midnight, such as 20:00–02:00. A grid charge starts within them and may run on after them.
_Avoid_: Awake hours, charge times

**Charge limit**:
The battery level the owner sets in the car or the charger for a grid charge, at which charging stops: the level the grid charge brings the battery to, in whole percent. For a trip's grid charge on a day before the departure, that is the level it must end at so the daily distance of the days between still leaves what the trip needs; for a grid advice's window after a day's driving, the level the day ends at plus the charge. Not a setting of the app.
_Avoid_: Target, maximum (the target charge level is the app's setting)

**Battery level**:
How full the car's battery is, in percent, as the car shows it.
_Avoid_: State of charge, SoC, charge

**Assumed battery level**:
The battery level a plan starts from while the owner has not entered the level the car shows. The dashboard says it is assumed until the owner enters one. Not a typical value: it is not a setting, and the next entered level replaces it.
_Avoid_: Default level, estimated level, state of charge

**Minimum charge level**:
The battery level the car must never fall below (30% unless the owner changes it). The plan must keep the car above it, even if that means charging outside the best solar window.
_Avoid_: Floor, reserve

**Target charge level**:
The highest battery level the plan charges the car to in everyday use (80% unless the owner changes it).
_Avoid_: Maximum, limit, goal

**Planning margin**:
The share of the forecast surplus the plan counts on; lower is more cautious.
_Avoid_: Safety factor, buffer

**Import tolerance**:
The grid energy a charge window may draw before its charge power is lowered. That energy is allowed but not counted toward what the car needs.
_Avoid_: Grid allowance, import limit

**Announcement**:
A notification that tells the owner, the notification lead time before a charge window starts, what to set in the charger's app; also for the window of a grid charge, and for a trip's grid charge, which is announced once per trip and at once when it has to start now. Each window is announced once, and not while the forecast could not be refreshed or is more than 6 hours old. A click on it, a tap on Android, opens the dashboard.
_Avoid_: Reminder, alert

**Battery check**:
A notification that asks whether the assumed battery level is right, once per trip and again when the trip comes to need much more from the grid, when a trip needs a grid charge or is tight and the owner has not entered a level in the last 12 hours; a click opens the entry of today's battery level, as on Android a tap or its action **Enter battery level** does. Asked within the charging hours, from the day before the departure. Like an announcement, not while the forecast could not be refreshed or is more than 6 hours old.
_Avoid_: Battery question, level reminder

**Notice**:
Anything the app tells the owner of its own accord, shown as a notification: an announcement (of a trip's grid charge too: the trip start notice), a battery check, a trip short notice, and on Android the problem notice, which says that the forecast cannot be updated until the owner fixes the settings file, updates the app for one of a newer version, or changes an API key a provider refused. The engine decides all but the problem notice, which is the Android app's own and comes once per episode of such a problem.
_Avoid_: Alert, message, notification (the way a system shows a notice)

**Trip start notice**:
The announcement of a trip's grid charge, a part of the announcement and not a notice of its own kind: when to start charging for the trip and the charge limit to set, within the notification lead time before the charge starts, or at once when it has to start now, then also outside the charging hours when waiting for them would leave too little time. Once per trip.
_Avoid_: Trip reminder, departure alert

**Trip short notice**:
The notice that the battery will leave short for a trip: how many km are missing, and to plan a charging stop. Within the charging hours, from 19:00 the evening before the departure; once per trip.
_Avoid_: Range warning, low-range alert

**Grid advice**:
The advice to charge from the grid, because on solar power alone the battery would end a day below the minimum charge level: how much energy, and the charge window to take it in, on that day or a day before it with room. When several days would, one advice is for the one furthest below, counted up to the first day whose driving runs the battery empty, and its window goes on or before the first of those days when a window there takes as much as any, so one charge lifts them all; a day whose solar charging fills the battery to what it aims at keeps nothing of a charge before it. The window comes before that day's driving when the battery has room for the charge there, and otherwise after it, as late in the evening as it can start within the charging hours and still end by midnight, and not before the day's last absence ends. Before a day whose driving runs the battery empty the energy is at most what the battery can take, on that day after its solar charging and before its driving, on an earlier day also after that day's driving, and what the free time can deliver, on the day where that is most; a dip whose charge no window before midnight can take whole gets the most one can. The advice then says what it still cannot fix; when the battery has no room at all before a day that runs it empty there is no advice. The charging it asks for is a **grid charge**, announced like any charge window.
_Avoid_: Grid warning, top-up, emergency charge

## Setting up

**Set-up**:
The guided first-run process in which the owner describes their system (location, panels, car, charger, and optionally the weekly away periods; the baseload keeps its typical value) so a plan can be made. Short for what the owner does once; the ongoing editing of values is Settings.
_Avoid_: Onboarding, configuration, wizard (the wizard is only the form set-up takes)

**Not set up**:
The state before set-up was finished: there is no settings file yet, so no forecast is fetched and no plan is shown, only a way into set-up.
_Avoid_: Unconfigured, first run (first run is the moment, not the state)

**Unusable config**:
A settings file that is there but cannot be used, because it cannot be read, holds a value that is not allowed, or was written by a newer version of the app. Unlike not set up, the owner fixes the file rather than going through set-up; the Android app also offers "Set up again", which keeps the file aside as `engine.json.damaged-<time>` and starts set-up. A file of a newer version is never set aside or written over: the owner updates the app.
_Avoid_: Broken config, not set up (that is the state without a file)

**Settings file**:
The file that holds the description of the owner's system, the planning preferences and the forecast providers; the app settings are in a file of their own. In the code `EngineConfig` is this file in memory and `ConfigFile` reads and writes it; the names stay, the prose says settings file.
_Avoid_: Config file, configuration, engine config

**Panel array**:
Solar panels that share one tilt and one direction, described by their number and the power per panel (Wp), or the year they were placed when the power is not known, from which the app takes the usual power of that year; by their tilt and direction, chosen from fixed choices; and by their losses and an optional name. Their size in kWp, which the forecast providers get, follows from these. An array entered before as a size in kWp keeps that size until its panels are entered. A home has one or more (an east and a west roof, a garage); the forecast is the sum of all of them.
_Avoid_: Plane (the forecast services' word), string (an electrical term), roof

**Typical value**:
A common value the app fills in for a setting when the owner does not know theirs ("I don't know"). The settings file keeps it apart from the owner's own values until the owner enters one of their own.
_Avoid_: Default, assumed value, guess

**Planning preferences**:
The owner's choices about how the plan is made: the minimum and target charge level, the planning margin, the import tolerance, the minimum window length, the notification lead time and the charging hours. Kept by the engine beside the description of the system; never a typical value.
_Avoid_: Planning settings, options

**App settings**:
The desktop app's own settings (the Android app keeps its own phone preferences, such as "Wi-Fi only"): whether it shows itself as a tray icon or a window, the units it shows, its language and whether it looks light, dark or as the system does. Kept by the desktop app, not the engine, so they stay on the computer even when the engine runs elsewhere.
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
The power the car charges with at home, the lower of what the charger and the car can take, which the owner chooses from 3.7, 7.4, 11 and 22 kW, or "Other". A choice stands for the charger phases and the highest charge current at 230 V (3.7 kW one phase of 16 A, 7.4 kW one phase of 32 A, 11 kW three phases of 16 A, 22 kW three phases of 32 A); the settings keep those, not the kW. A charger of other values is "Other", never the nearest power.
_Avoid_: Charger power, charger size, wallbox rating (the car may take less than the charger gives)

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
How recent the forecast behind a plan is. **Fresh**: it was just fetched from the provider. **Cached**: it was fetched earlier and it is too soon to ask again. **Stale**: a refresh was due but failed, and the older forecast is still young enough to use. A planning round that may use only the stored forecast tells it as stale when its provider failed when it was last asked, also in another process, with no answer since, and else as cached. A forecast too old to use is not stale: there is then no forecast.
_Avoid_: Age, outdated, expired

**Cool-down**:
The time after a forecast provider said it was asked too often, until which the app does not ask it again. The dashboard shows the provider as busy until then.
_Avoid_: Rate limit (the provider's rule, not the wait), back-off, cooldown period

**API key**:
The code a forecast provider gives for a paid plan, which the app sends with each request to that provider. Kept in the system keychain, or in a file only the owner can read when there is no keychain; never in the settings files.
_Avoid_: Secret, token, password, key (on its own)

**Refused key**:
A forecast provider answered that it does not accept the API key it was sent (HTTP 401 or 403). The outlook names such a provider until it answers again or the owner saves the keys or the settings, also while a fallback's or an older forecast still gives a plan. It does not fix itself, so on Android it is a problem: the dashboard shows it as a warning, and a round that asked the providers starts the problem notice.
_Avoid_: Invalid key, wrong key (the app cannot tell why the provider refused it), unauthorised

**Secret setting**:
A provider's setting whose value is kept like an API key, in the keychain and never in the settings files, and is hidden while it is typed.
_Avoid_: Secret (on its own), password field

**Keychain**:
The system's safe store for passwords: Secret Service on Linux, Credential Manager on Windows; on Android, a store encrypted with a key from the Android Keystore. Only the Secret Service can be locked, and then the app asks the owner to unlock it; the Credential Manager and Android's store have no locked state.
_Avoid_: Keyring (only the Secret Service's own word), wallet, vault

## Running on a computer

**Start at login**:
The app launching itself, hidden, when the owner signs in to their computer. A choice in Settings, the same on every system.
_Avoid_: Autostart, run at boot, startup item

**Supported / Beta / Untested**:
How far a system or an integration is known to work. **Supported**: a person checks every release on it. **Beta**: someone has confirmed it on a real system or device, but releases are only tested automatically or by someone not always available. **Untested**: built and tested against documented or recorded behaviour, but nobody has confirmed it on a real one yet.
_Avoid_: Experimental, unofficial, verified

**Dashboard**:
The one screen that shows the plan: the next charge window, grid advice, today's solar curve, the battery and the coming days. It opens from the tray as a popup, or as a window in window mode. The engine's dashboard model gives what the dashboard shows as numbers, hours and flags; each client writes the words and draws it.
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
One planning round of the engine: it reads the settings, gets the forecast, makes the outlook and tells the notices that are due. A round may ask the providers, as their rules allow, or use only the stored forecast, which asks nobody. The desktop app makes a round every minute and soon after each change the owner makes, asking the providers; the Android app makes one in the hourly update, when the app is opened, after each change the owner makes (also one that failed), at Finish and after the phone restarts or the app is updated, asking them; and from the stored forecast only, right after the phone restarts or the app is updated, and when its alarm goes off: shortly before a notice is due, or, after a round that gave no outlook, as a retry 9, 18, 36 and then at most 60 minutes later.
_Avoid_: Tick, cycle, refresh (a round need not ask a provider), poll

**Hourly update**:
The Android app's round in the background, about once an hour while the app is closed, that asks the providers for a new forecast; it waits for a network, with "Wi-Fi only" for one without a data limit. Its work is called `hourly-round` in the code.
_Avoid_: Background refresh, sync, polling, hourly round (in texts)

**Desktop app**:
What the owner installs on their computer: the engine and the client together in one program.
_Avoid_: Tray app, the application (too vague)

## Integrations

**Integration**:
Not built yet: only the forecast providers exist today. Built-in code that connects the app to one outside service or device, such as a forecast provider, a smart meter, an inverter or a car maker's service. Added to the app by pull request and released with it.
_Avoid_: Plugin, connector, driver, recipe (a recipe is a deferred idea, not an integration)

**Ability**:
Not built yet (no device is read). One kind of thing a device can give or do, such as a battery level, solar production, house use and grid flow, or the charger's state. The planner asks for an ability without knowing which integration provides it; one integration can offer several.
_Avoid_: Capability, feature, sensor

**Official route**:
Not built yet (no car is read). A way for an owner to read their own car that the car maker offers and allows, with an API key, a sign-in or a developer app of the owner's own. A car without one is read by entering its battery level by hand.
_Avoid_: Official API (a maker can have an API that owners may not use), unofficial route

**Local network (not encrypted)**:
Not built yet. An integration that reaches a device on the owner's own network over plain http, which only a private address allows; Settings is to label it so, and the Android app would need the local network permission for it (#505). Today only a loopback address (`localhost`, `127.0.0.1`, `[::1]`) is allowed plain http, and only on the desktop; the Android app takes https only, in Settings and in its network security configuration. Nothing is labelled.
_Avoid_: LAN, insecure, http mode

**Home Assistant**:
Not built yet. A home automation system some owners run. To this app it is one optional integration among others, never a requirement: the app works fully without it.
_Avoid_: HA, the hub
