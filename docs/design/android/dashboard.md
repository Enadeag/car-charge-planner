# Android: the home and the dashboard

The reasons behind the home: the day pages, the chart and the battery bar, the battery level, the one-off away periods and the entries that change them. The dashboard's rules are the engine's ([engine/dashboard.md](../engine/dashboard.md)); `home/Dashboard.kt` is only Android's adapter around it (#401, #405).

### The page

- Everything scrolls and nothing is pinned, so the page keeps its room at 200% on a small phone on its side (#335).
- Refresh and a pull keep the plan in view while a new one is made (#335).
- Coming back to the app asks again when the last answer is more than 15 minutes old (#335).
- After an away change the view is made again at once from the plan shown, then the plan is made again, so the view cannot disagree with the plan (#404).

### Chart and battery bar

- Both are drawn on a fixed ground, not the wallpaper's colours, so the tested contrast of the solar, grid and car colours holds, and run left to right in every language (#336).
- Under the chart a sentence tells its peak, the house's use, the charge windows and now, so they are told in words as well as in colour (#336, #435).
- The time axis marks whole hours only, at a gap at which no two labels meet (#336).

### Battery level

- The entry opens empty, so the owner reads the car rather than accepting the assumed level (#337).
- A value outside 0 to 100 or with decimals is refused, never clamped (#337).

### Away list

- A period is changed by removing it and adding it again (#606).
- The time picker's Keyboard/Clock switch is a text button in its content, because Material's `modeToggleButton` slot cannot hold it beside Cancel and OK at 200% or in Dutch (#338).
- Remove acts at once, with **Undo** in its snackbar (#338).

### Changes and entries

- The away and battery entries each run their changes on a queue of their own, one at a time, so none is ignored or its notice said over another's (#393, #415).
- A valid Save closes the entry at once and the store runs in the background; the list and the plan change only after a store that worked, so nothing is rolled back (#415).
- A failed store says "Not saved: …" with **Edit**, which reopens the entry on what was entered; that snackbar is the only one a later notice does not take away (#415).
- `EngineOnDispatcher` holds no lock for away changes, as the engine's file changes are atomic (#382).
