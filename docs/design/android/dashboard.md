# Android: the home and the dashboard

Decisions about the home: the day pages and their cards, the chart and the battery bar, the battery level, the one-off away periods, and the entries that change them.

What holds on every screen (top app bar, buttons, snackbars, dialogs, names, saved state) is in [screens.md](screens.md); read it too.

### The page

- A day's page holds, in this order: the notice after a save, the stale warning, the refused-key warning and the notifications card (these four on the page in view only), the zone line, the day card, the grid advice, the solar chart, the Car battery card, the away list and the footer. Everything scrolls, nothing is pinned, so the page keeps its room at 200% on a small phone on its side (#335).
- Refresh is an icon in the top app bar beside a pull down the page; both keep the plan in view while a new one is made, and do nothing while a question is pending (#335).
- Coming back to the app asks again when the last answer, a plan or No forecast, is more than 15 minutes old; a Settings change asks at once and shows "Making the plan…" (#335).
- The stale warning shows above the plan while the forecast is stale, with its sign and its words (#335).
- A refused key gets a warning in the stale warning's place and style ("Open-Meteo refused the API key. Check it under Forecast in Settings."), one line per provider, also while a fallback or an older forecast gives a plan, and without a plan above "No forecast" (#361).

### The dashboard model

- The rules of the day card, the battery bar, the footer and the coming away periods are the engine's `engine.dashboard` ([engine/dashboard.md](../engine/dashboard.md)); the app keeps only the words and the drawing (#401).
- `Dashboard` makes the engine's view once from the plan with all stored away periods, so the view cannot disagree with the plan. After an away change the view is made again at once from the plan shown, then the plan is made again with the shown plan kept in view (#404).
- `home/Dashboard.kt` stays as Android's adapter around the engine's view and holds no rule of the dashboard's (#405).

### Chart and battery bar

- Both are drawn on cards of a fixed ground, white in light and dark grey in dark, not the wallpaper's colours, so the tested contrast of the solar, grid and car colours holds (lines and marks 3:1, words 4.5:1). Both run left to right in every language (#336).
- Under the chart a sentence tells its peak, the house's use, the charge windows and, today, now, so they are told in words as well as in colour; the battery bar's levels and marks are words beside it (#336, #435). The desktop has no such sentence (#435).
- The time axis marks whole hours only ("15", or "3 PM"), every 3 hours, else 6, else 12, so no two labels meet, each within the plot; a narrow phone shows fewer hours (#336).
- On the day a departure with a distance leaves, the Car battery card has one more line, the level at the departure (the engine's `BatteryLevels.departurePct`); its wording comes with the distance field (#605).

### Day card

- A day without a window that is the grid advice's day says so (#377).
- A day without a window on which a grid charge starts (the grid advice's on a day before the one it is about; the engine's `GRID_CHARGE_STARTS`) says "No charge window" ("Geen laadvenster") alone, without a why-line, and shows its battery figure: no sentence would always be true, as a full battery has no use for the sun and the day's own driving may be what makes the charge needed (#460).
- Any other day without a window says one of two things, by the engine's reason: "Charging not needed" ("Laden niet nodig") alone, without a sentence; or "No charge window" with "There is too little solar power while the car is home." ("Er is te weinig zonnestroom terwijl de auto thuis is."). Neither has a battery chip in the day card, by the engine's `DashboardDay.showsBattery`; the Car battery card stays on every day, and today's note on an assumed level stays, also under "Charging not needed". The heading comes from the reason (`DashboardWords.heading`), as on the desktop (`DayMapper`), and the card with no figure has no empty row of chips (#460).

### Battery level

- The level is entered in whole percent, 0 to 100, on today's Car battery card through **Update battery level**, in a dialog that opens empty, so the owner reads the car rather than accepting the assumed level (#337).
- A decimal, text or a number outside 0 to 100 is refused with a line under the field, never clamped. Cancel closes without asking (#337).
- A saved level has the plan made again with the shown plan kept in view, even while a plan is being asked (#337).

### Away list

- The entry's distance field is the last, on a number keyboard with the unit km; empty is no distance, and 0 or more than the engine's longest (`OneOffAwayPeriod.MAX_DISTANCE_KM`) says so under the field. A period is changed by removing it and adding it again (#606).
- The "Car away" row ends with **Add**; each coming period has **Remove** beside it (#338).
- Add opens a dialog for the page's day, named in its title ("Car away on Thursday, November 5"), on **All day**, with **Part of the day** ready at 09:00 to 17:00 (#338).
- A time opens Material's `TimePicker` on the phone's 12- or 24-hour clock, with a text button "Keyboard"/"Clock" ("Toetsenbord"/"Klok") in its content to switch to typing and back, the mode kept when the phone turns, because the `modeToggleButton` slot cannot hold it beside Cancel and OK at 200% or in Dutch (#338).
- Times are in the home's zone. Save refuses an end not after the start and a period already ended, under the end time, or under the choice for all day. A day the clocks change is 23 or 25 hours all day; a time in the repeated hour is its first (#338).
- A failed store says "Not saved: the away time could not be written." ("Niet opgeslagen: de afwezige tijd kon niet worden geschreven.") with the English details, in the failure snackbar with Edit (#338, #415).
- Remove acts at once; its snackbar "Removed: …" has **Undo**, which adds the period back. A failed Remove says "Not removed: the away time could not be written." ("Niet verwijderd: de afwezige tijd kon niet worden geschreven."); failures carry the English details and stay until the next notice or Close. After a Remove the focus goes to the period before, or after, or the line that says there is none (#338).

### Changes and entries

- The away and battery entries each run their changes on a `ChangeQueue` of their own, one at a time in the order they came: a Save, Remove or Undo that comes while another runs waits its turn, and starts only once the notice of the one before was shown, so none is ignored or said over another. A Remove of a row whose own Remove or Change store waits or runs is that row's change already and does nothing. Add is held while a change of its kind runs or waits (#393, #415).
- Away changes return `Saved` or `Failed(detail)` and never throw; a failed change makes no new plan (#338).
- An Undo waits its turn as any change does, then says "Saved: …" with the focus on the restored row. When Removes wait their turn, the focus follows the last one pressed, to its neighbour still listed (#375, #415).
- `EngineOnDispatcher` holds no lock for away changes, as the engine's file changes are atomic (#382).
- The entries share `EntryFlow` ("Discard changes?", the save, the refusals count, the failed store kept for Edit); Settings keeps its own `SaveState` with `Saving`, `Saved` and `KeysNotSaved` (#393, #415).
- Input that Save refuses keeps the entry open with its problem. A valid Save closes the entry at once and the store runs in the background; the list and plan change only after a store that worked, so nothing is rolled back. A store cut off as the home ends may or may not have stored, and changes not yet started are dropped; leaving the home for Settings also drops a failure notice on screen with its draft, and the changes still waiting (#415).
- A failed store says "Not saved: …" with the English details in a snackbar with **Edit**, which reopens the entry with the draft, its mode and how it opened, the reason where a failed Save showed it: under the battery level, under the away entry's end time or all-day choice. The entry keeps the draft in memory, also through turning the phone, until Edit, Close or a newer failed store of its kind; later notices wait behind it. Edit does nothing while an entry of that kind is open (#415).
- A question kept in the saved state shows only with an entry that came back open (#393). An away or battery entry kept there with a value of another kind than the entry puts is closed and forgotten (#414).
- A snackbar names a period with days from the shown plan's today, not the clock; before any plan was shown, from the entry's zone and the clock at Save (#404).
