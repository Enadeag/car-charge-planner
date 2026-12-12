# Engine: files and settings

The reasons behind the engine's files and the settings both apps edit. What each file and setting holds, and its bounds, is in `ConfigFormat`, the records' constants and their Javadoc.

### The engine factory

- Both apps make their engine with `Engine.inFolder`, a static method without state, so each app keeps one composition root (ADR 0005) and passes only the parts that differ per platform (#389).
- The factory does no I/O: nothing is created, read or checked until the engine's first read or write (#389).
- The engine has no thread of its own: the desktop's timer that plans every minute is the desktop's `start.PlanSchedule` (#392).
- Every file class takes a `Clock`, which names a file set aside; none reads the system's clock (#285).

### Files of a newer version, and damaged files

- A file written by a newer version is never written over, removed or set aside: the engine refuses it in `StoredFile`, for both apps, so the owner can update the app without losing it (#313).
- Accepted consequence: with such a file a desktop dashboard change fails with "Not saved", and a desktop Settings save can store the keys and `engine.json` before `app.json` is refused (#313, #590).
- `announced.json` and the forecast caches have no version, so an older app may write over `announced.json` and an announcement may come twice, which is accepted (#313).
- Any other file the engine cannot use is moved aside to `<name>.damaged-<time>` before a new one is written, so it can still be looked at (#313).
- The away file is the exception: a change to one that cannot be used fails and leaves the file as it is; only a file that turns out unusable while the change is written is moved aside (#285).
- A damaged row of `away.json` is left out when planning, and the next change keeps a copy of the file before dropping it, so a damaged row never blocks a change and a hand-edited one is never lost; a copy that cannot be written fails the change (#410, #604).
- Only the Android app offers "Set up again" for an unusable settings file, after the owner confirms, and it moves only a plain file aside, never one of a newer version; the desktop owner fixes the file (#313).

### A store that fails

- A store that fails is rare and gets one plain "Not saved: <reason>", with no screen or flow per kind of failure. A database was weighed and not chosen: it would not remove the failures (a full disk, a newer version, a damaged store) and would cost a storage layer in both apps and a move of the owners' files (#415).

### Panel arrays: count, power per panel and year

- An array has either `kwp` or `count` with `wpPerPanel` and `yearPlaced`, so an array kept as a size in kWp keeps it until the owner enters its panels (#448).
- A file is read without a clock, so a year after this one is refused only where an app enters it, on the device's clock and zone, and an array the owner left alone is saved as read (#448).
- A stored tilt or direction shows as the nearest choice and stays stored until the owner chooses, so showing a page is no edit (#448).

### The place name

- The name is kept beside the coordinates and every change of location says what becomes of it (`withPlace`, `withUnnamedLocation`), so no name stays with other coordinates (#449).
- A name holds no control, separator or direction character, as such a character would break the one line it is shown on or turn the text around it; `PlaceName.fromLabel` makes each a space, as a search result's label is not ours to refuse. The zero-width joiners stay, as Persian and Indic names need them (#449).

### Bounds

- Only the numbers that can hang the planner or make its figures infinite have bounds (the charger); the household use, margin, tolerance, shortest window and lead time have none, as a bound would only add the risk of a refused file (#410).
- Both apps' fields take their limits from the engine's constants and have no ranges of their own (#317, [ADR 0011](../../adr/0011-engine-says-what-a-setting-may-be.md)).
- A settings file with a value out of bounds is unusable, with no migration and no clamping on read (#410).
- `OneOffAwayPeriod` has no check of the range of moments, as `ComingAway` makes an all-day period around a stored one that may start in 1969 or end in 10000; `AwayFile` holds the stored rows to it (#410).

### Files of an older version

- A field that no longer exists, such as the car's capacity or the levels, is ignored when read from a settings file older than version 3 and dropped at the next save, so a file of 0.9.x loads; a version-3 file with such a field, such as `car`, is refused. The km of an away period are ignored on reading and dropped at the next save of the away periods (ADR 0013).

### What a setting may be

- `Percent` stays a value type that throws `IllegalArgumentException`, as the planner makes percentages too; a percentage the owner sets is made with `Percent.of(setting, value)`, which throws `InvalidSetting` (#317).

### The house's use

- The file keeps the baseload in kW, as the planner and the chart use it; both apps show it as kWh per day. A field the owner did not change gives the stored kW back exactly, so a save never drifts (#450).
- Neither app's set-up asks for it: set-up saves the typical value (#317, #450).

### Typical values

- No field shows that it holds a typical value, but which values are typical is still kept, in the forms and the file's `typical` section, because set-up's "Choose…" for the charge power and its empty panel array follow it (#458).

### The charge power at home

- The file keeps the charger's phases, currents, voltage and efficiency; both apps offer it first as a power (`ChargePowerChoice`), or "Other" (#451).
- A charger is a power only when its phases and highest current are the power's and its voltage is 230 V exactly; anything else is "Other", so the page never shows a kW that is not true (#451).
- Each power's label is a text of its own per language, never a number put into a pattern (#451).
- On the desktop a chosen "Other" comes back as "Choose…" when set-up is rebuilt from its draft, as the draft is the config and remembers the choice only through the typical marks it took away; Android keeps the choice itself in its saved state (#451).

### The notification lead time

- A stored lead that is none of the standard choices, such as 20 minutes, is offered too while chosen, so nothing is rounded to the nearest choice (#452).
