# The desktop's Settings window: decisions

What the desktop's Settings and set-up do with a typed number and a typed time, beside [ADR 0011](../../adr/0011-engine-says-what-a-setting-may-be.md). The Android app's forms are in [android/settings.md](../android/settings.md) and the engine's side in [engine/files-and-settings.md](../engine/files-and-settings.md).

### Numbers

- A number field holds what was loaded or typed, as it is: the field's own value factory (`NumberInput`) does not clamp, where JavaFX's does, so a stored value is saved back exactly when the owner leaves it alone (#317).
- A field reads a decimal point or comma in either language, as the Android app does, and writes no thousands separator, so what it shows reads back the same (#317).
- A number with exactly three digits after its decimal mark, in a field that shows fewer decimals, is refused with "Type the number without a thousands separator.", in both apps, so "1.000" never becomes 1 (#317).
- An allowed end of a range is named rounded inward, so a value the text names is accepted (#317).
- A problem in a folded field opens the fold and holds it open until the next check finds none (#317).

### Times

- The clock comes from the locale only (`TimeLocale`), read once at start: the first of `LC_ALL`, `LC_TIME` and `LANG`, so KDE Plasma's region time format counts, otherwise Java's format locale. Windows' own time format and GNOME's clock format are not followed: each took a reader of its own, for the few owners who set a clock apart from their region (#319).
- A 12-hour time takes the language's marker from Java's locale data, with no text of its own to translate (#319).
- A time field reads either clock whatever the locale's (#319).
- The chart's time axis keeps a 24-hour clock on either clock: with a marker, "12 a.m." runs into "3 a.m." on a chart from midnight to midnight, as in the far north in summer (#319).
- The settings file and the log keep times on a 24-hour clock, whatever the locale's (#319).
