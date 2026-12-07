# Engine: files and settings

Decisions about the files the engine keeps and the settings both apps edit: files of a newer version and damaged ones, a store that fails, what each setting may be, and how both apps offer the settings that are more than a typed number. Each says what holds now and ends with the issue that settled it.

- [Files of a newer version, and damaged files](#files-of-a-newer-version-and-damaged-files)
- [A store that fails](#a-store-that-fails)
- [Setting the settings file aside](#setting-the-settings-file-aside)
- [Panel arrays: count, power per panel and year](#panel-arrays-count-power-per-panel-and-year)
- [The place name](#the-place-name)
- [Bounds of the car's and the charger's numbers, and of the away periods](#bounds-of-the-cars-and-the-chargers-numbers-and-of-the-away-periods)
- [An older version's trips](#an-older-versions-trips)
- [What a setting may be](#what-a-setting-may-be)
- [The house's use](#the-houses-use)
- [Typical values](#typical-values)
- [The charge power at home](#the-charge-power-at-home)
- [The notification lead time](#the-notification-lead-time)

How the Android app's forms refuse a typed value is in [android/settings.md](../android/settings.md#typed-values); the desktop's in [settings-window/decisions.md](../settings-window/decisions.md).

### Files of a newer version, and damaged files

- A settings file written by a newer version of the app is the problem kind `ConfigProblem.Kind.NEWER_VERSION`, any other such file `Stored.Reason.NEWER_VERSION`, not a text in the problem's detail. The desktop shows it as any unusable config; the Android app opens its "update the app" screen (#313).
- A file of a newer version is never written over, removed or set aside. The engine refuses it itself, in `StoredFile`, for both apps: the write, removal or set-aside fails with an `IOException` and the file stays byte for byte as it was (#313).
- That holds for every file the engine keeps with a version (`engine.json`, `battery.json`, `away.json`, `secrets.json`, `battery-checks.json`) and for the desktop's `app.json` (#313).
- Accepted consequences: with such a file a desktop dashboard change (battery, away) fails, as any disk failure there does, and the dashboard says the change was not saved or not removed, with the system's reason, until it is closed (#590); a desktop Settings save can store the keys and `engine.json` before `app.json` is refused, and then shows a failure (#313).
- `announced.json` and the forecast caches `forecast-<id>.json` have no version, so an older app may write over `announced.json` and an announcement may come twice after a restart, which is accepted; `battery-checks.json` has one, so a battery check is not repeated that way (#313).
- A file this version cannot use for any other reason is moved aside to `<name>.damaged-<time>` before a new one is written (#313).
- The away file is the exception: a change to one that cannot be used fails and leaves the file as it is. Only a file that turns out unusable while the change is written is moved aside (#285).
- A damaged row of `away.json`, one the engine cannot read, one outside the range of moments or one beyond an away period's bounds, is left out when planning. The next change first keeps a copy of the file as `away.json.damaged-<time>`, as `StoredFile.keepCopy` does, then drops the row, logged, so a damaged row never blocks a change and a hand-edited one is never lost; a copy that cannot be written fails the change (#410, #604).

### A store that fails

- The apps keep their files; a store that fails is rare and gets one plain handling, "Not saved: <reason>", with no screen or flow of its own per kind of failure and no keeping of what was entered across the system ending the app. A database was weighed and not chosen: it would not remove the failures (a full disk, data of a newer version, a damaged store) and would cost a storage layer in both apps and a move of the owners' files (#415).

### Setting the settings file aside

- `Engine.setConfigAside()` renames `engine.json` to `engine.json.damaged-<time>` in the same folder (the time in UTC as `yyyyMMdd-HHmmss`, with `-2`, `-3` and so on when that name is taken) and returns the new path, so the message can name it; the engine is then not set up. Only a plain file is moved, never one of a newer version (#313).
- Only the Android app offers "Set up again", after the owner confirms; the desktop has no such button (#313).

### Panel arrays: count, power per panel and year

- The settings file is version 2. A panel array has either `kwp` or `count` with `wpPerPanel`, `yearPlaced` or both; one with both kinds is refused, and an empty power per panel is not stored (#448).
- A version 1 file is read as it is, so an array kept as a size in kWp keeps it until the owner enters its panels; 0.6.0 refuses a version 2 file as written by a newer version (#448).
- The planner and the providers get a kWp, which follows from the array's size (`PanelSize`: `Peak` or `Panels`). The typical power per panel for a year placed is one table in the engine for both apps (`PanelSize.Panels.typicalWattPeak`) (#448).
- The count is 1 to 200, the power 50 to 1000 Wp, both whole, and the year 1990 or later, each with its own `ConfigSetting` and `InvalidSetting.Rule` (#448).
- A file is read without a clock, so a year after this one is refused only where an app enters it (`Panels.notPlacedAfter(Engine.thisYear(deviceZone))`): the year on the device's clock, in the device's time zone, so the owner can enter the new year from midnight on 1 January, local time (#448).
- Only an array whose count, power or year the owner changed is checked; one left alone is saved as it was read, also when its year is after this one (#448).
- The tilt and the direction are chosen from the engine's `TiltChoice` (13, 35, 50 and 90 degrees) and `CompassPoint` (eight, clockwise from north, which is stored as 180). A stored value shows as the nearest choice, the steeper tilt or the direction furthest from south on a tie, and stays stored until the owner chooses (#448).

### The place name

- The place name belongs to settings file version 2, as the panels of #448 do, so the two are released together (#448, #449).
- The place name is an optional `PlaceName` beside the coordinates, written as the system's `placeName` only when there is one: trimmed, at most 100 characters (code points), blank read as none, longer refused. A file without it reads as before; a hand-edited name that does not fit its coordinates is trusted (#449).
- Every change of the location says what becomes of the name, `HomeSystem.withPlace` with one and `withUnnamedLocation` without, so no name stays with other coordinates (#449).
- A client decides the name by comparing the coordinate fields with the chosen place's at the fields' four decimals; a label longer than 100 characters is cut there (`PlaceName.fromLabel`), as a search result's label has no limit (#449).
- A place name holds no control character (line breaks and tabs among them), no line or paragraph separator (U+2028, U+2029) and no direction control (U+200E, U+200F, U+061C, U+202A to U+202E, U+2066 to U+2069): such a character would break the one line the name is shown on, or turn the text around it the other way (#449).
- The constructor refuses such a character, also in a file; `PlaceName.fromLabel` makes each a space, as a search result's label is not ours to refuse. The zero-width non-joiner and joiner stay allowed, as Persian and Indic names need them (#449).

### Bounds of the car's and the charger's numbers, and of the away periods

- The numbers that can hang the planner or make its figures infinite have bounds, every end included, as public constants beside the plain checks of their records, in the stored unit (#410).
- `Car`: the usable battery 1 to 1000 kWh, the consumption 1 to 200 kWh per 100 km and the daily distance 0 to 1000 km. `Charger`: the efficiency 0.01 to 1, the lowest and the highest current each 1 to 80 A, and the voltage 100 to 400 V (#410).
- A one-off away period's distance is a whole number of km, more than 0 and at most 20,000 (`OneOffAwayPeriod.MAX_DISTANCE_KM`), and a period with a distance lasts at most 366 days (`MAX_LENGTH_WITH_DISTANCE`), as the planner counts the daily distance for each of its days (ADR 0012, #604).
- A battery, an efficiency or a voltage near nothing, or a voltage near the largest number, gives the grid charge an infinite energy or none at all; the planner tries every current from the lowest to the highest, so a huge highest current hangs it, and a moment near the edge of what a date can hold makes it fail (#410).
- The battery's and the consumption's upper ends lie above any road vehicle, and the consumption's lower end lies below any car (#410). Both apps' fields follow these bounds and no ranges of their own (#317, [ADR 0011](../../adr/0011-engine-says-what-a-setting-may-be.md)).
- The household use, the planning margin, the import tolerance, the minimum charge window, the notification lead time and a stored kWp have no bound here: none of them can hang the planner or make a figure infinite, so a bound would only add the risk of a refused file (#410).
- A setting outside its bound is an `InvalidSetting` with its own `ConfigSetting` and the rule `OUT_OF_RANGE`, whose English message names the field, its limits and the value (`usableBatteryKwh must be from 1 to 1000, not 5000.0`). A settings file with such a value is unusable like any other the engine refuses, with no migration and no clamping on read (#410).
- `AwayFile` holds the one-off away periods in `away.json` to the range of moments (`store.Moments`): reading counts a row that starts before 1970 or ends on 1 January 10000 (UTC) or later as damaged, and adding such a period fails as a write that failed does, so the file never gets a row it would read back as damaged. The weekly away periods hold times of a weekday, no moments (#410).
- `OneOffAwayPeriod` itself has no check of that range: `ComingAway` makes the all-day period around a stored period's start day to tell whether it is a whole day, and that period, in the home's zone, may start in 1969 or end in the year 10000 (#410).

### An older version's trips

- The first time in a run the engine plans, or reads or changes the away periods, `TripConversion` turns an older version's `trips.json` into away periods: a trip that has not returned becomes one with its distance, rounded up to whole km, half of it when the owner could charge at the destination; a trip that was not with this car is dropped, as away means the car is not at home, and so is a trip that is over, and so is a damaged row, such as one beyond an away period's bounds, after a copy of `trips.json` is kept as `trips.json.damaged-<time>` (ADR 0012, #604).
- Only once `away.json` holds them, and records `"tripsConverted": true` in the same write, are `trips.json` and `trip-notices.json` removed; when the away file cannot be written, `trips.json` stays as it was and the next start tries again. When `trips.json` cannot be removed, the next start only tries to remove it, so a converted period the owner removed does not come back (#604).

### What a setting may be

- Every typed setting's bound is a public constant beside the plain check of its record, also where it is 0 or has no highest end: `House.MIN_BASELOAD_KW`, `PlanningPreferences.MARGIN_ABOVE` and `MAX_MARGIN`, `MIN_IMPORT_TOLERANCE_KWH` and `MIN_WINDOW_ABOVE_MINUTES`, `PanelArray.MIN_SYSTEM_LOSSES` and `SYSTEM_LOSSES_BELOW`, `Coordinates.MIN_LATITUDE` to `MAX_LONGITUDE`, and `Percent.MIN` and `MAX` (#317).
- `Percent` stays a value type whose constructor throws `IllegalArgumentException`, as the planner makes percentages too; a percentage the owner sets is made with `Percent.of(setting, value)`, which throws `InvalidSetting` with `OUT_OF_RANGE` for that setting (#317).
- The file reader uses `Percent.of` for the charge levels, as do both apps' forms. A file's problem keeps its message, `a percentage must be from 0 to 100, not -1.0` (#317).
- A duration that is not whole minutes stays an `IllegalArgumentException`: the file reads whole minutes and neither app can make part of one (#317).
- Each app turns a setting into its field's limit in one place, its `Limit.of`, from these constants: a share in %, the household use in kWh per day, and on the desktop the distance and consumption. The texts that name a limit are the apps' own, in the owner's language (#317).

### The house's use

- The settings file keeps the baseload as `baseloadKw`, the average over the whole day; `House.TYPICAL` stays 0.5 kW. The planner and the dashboard's chart use the kW, and the chart's legend stays "House" (#450).
- Both apps show it as "Household use" in kWh per day: the stored kW times 24, with one decimal (12.0 for the typical value). A field the owner did not change, or changed back to the text it showed, gives the stored kW back exactly, so a save never drifts; a typed value is divided by 24 (#450).
- Both apps refuse only what the engine refuses, a negative use, with "Type a number of 0 or more.", and keep a stored use of any size as it was read; there is no highest value (#450, #317).
- Neither app's set-up asks for it: set-up saves the typical value as a typical value (#317).
- In Settings the field and its "I don't know" sit under the "More settings" fold of the Car and house page, closed when the page loads; in both apps a problem in the field opens the fold and holds it open until the next check finds none (#317). On the desktop the unit "kWh per day" is a text of its own (`UNIT_KWH_PER_DAY`) (#450).

### Typical values

- No field in either app shows that it holds a typical value: set-up and Settings have no "Typical value" tag, and Android's screen reader no sentence for it (#458).
- Which values are typical is still kept: in the forms (the desktop's `TypicalMarks`, Android's `FormState`), in Android's saved state and in the settings file's `typical` section, whose format stays as it is. Set-up's "Choose…" for the charge power and its empty panel array follow it (#458).

### The charge power at home

- The settings file keeps the charger as it is: phases, lowest and highest current, voltage and efficiency. Both apps show it first as the charge power at home, the engine's `HomeChargePower`, with "Other" next to them in `ChargePowerChoice`, what the drop-down holds (#451).
- The powers are 3.7 kW (one phase, 16 A), 7.4 kW (one phase, 32 A), 11 kW (three phases, 16 A) and 22 kW (three phases, 32 A), all at 230 V, or "Other". Each label is one text per power and language, never a number put into a pattern (#451).
- A charger is a power when its phases and highest current are the power's and its voltage is 230 V exactly (`ChargePowerChoice.matching`, `of`); the lowest current and the efficiency play no part. Anything else, such as 240 V, three phases of 25 A or one phase of 25 A, is "Other": nothing is rounded to the nearest power, so the page never shows a kW that is not true (#451).
- Choosing a power sets the phases, the highest current and 230 V; the lowest current and the efficiency keep their values, also exactly when left alone. A highest current that then ends below a typed lowest one shows the existing problem at the highest current; nothing else is changed (#451).
- The drop-down shows the power the values stand for, else "Other"; choosing "Other" changes no value and opens the fold, and shows "Other" until the phases, the highest current or the voltage change (#451).
- The phases, the currents, the voltage, the efficiency and "I don't know" are under "More settings", closed on a power and open on "Other" as the page loads, and open while a field under it shows a problem. In both apps every engine refusal and unreadable number of those fields is one, as is a highest current below the lowest (#317). "I don't know" fills in the lowest current, the voltage and the efficiency only (#451).
- In set-up the power starts with "Choose…" while the stored phases and highest current are typical values, as the phases decide from how much solar power the car can charge; the folded fields start at their typical values (#451).
- Set-up does not go on until a power or "Other" is chosen: "Choose one." shows at the field, gone as soon as one is chosen. Only a choice in the drop-down ends "Choose…". A choice takes the typical mark from the phases and the highest current, and from the voltage only when it changed (#451).
- On the desktop, when set-up is built again from its draft (another language on the App step, or an app setting saved in Settings while set-up is open), a chosen "Other" comes back as "Choose…" while the phases and the highest current are untouched; a chosen power survives (#451).
- That is because the desktop's draft is the config, which remembers the choice only through the typical marks it took away, and "Other" takes none. Android keeps the choice itself in its saved state, so there it comes back (#451).

### The notification lead time

- The settings file keeps the lead as `notifyLeadMinutes`, any whole number from 0. Both apps offer it as a drop-down of the engine's `NotifyLeadChoices.STANDARD`: at the start, or 5, 10, 15, 30 or 60 minutes ahead (#452).
- A stored lead that is none of them, such as 20 minutes, is offered too, in its place by length, while it is the one chosen (`NotifyLeadChoices.offered`), so it shows as "20 minutes ahead" and is saved as it is; once another is chosen, it is no longer offered. Nothing is rounded to the nearest choice (#452).
- In both apps an unreadable number or an engine refusal in the fold with the planning margin, the import tolerance and the minimum charge window opens it (#452, #317).
