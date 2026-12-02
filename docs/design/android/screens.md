# Android: every screen

Decisions that hold on every screen of the app: the top app bar, buttons, snackbars, dialogs and names.

### Top app bar and buttons

- Up is Material's `ArrowBack`, mirrored right to left, and the home's Settings is Material's gear, named "Settings" (#315).
- The top app bar's title wraps without a line limit and the bar grows with it, so nothing is cut off at 200% (#335).
- Every button is drawn at least 48 dp high, over Material's 40 dp, through the app's own button wrappers (#315).
- A control that is off while a change runs stays focusable: it is drawn as off and ignores a press, because Compose takes the focus from a disabled control (#375).
- A button is named by its words; only a button without words has a name of its own: Up ("Back"), Close, the sign key ("Switch between plus and minus"), Refresh and Settings in the home's bar, and the API key's Show and Hide, whose names add the provider, as two may be on one page (#375, #435).

### Drop-downs and folding

- A choice from a fixed list is the shared `ChoiceMenu` (`ui/components/ChoiceMenu.kt`), Material's exposed drop-down menu, which shows "Choose…" until a choice is made; a few choices that all fit on one line may stay radio buttons (`ChoiceRow`) (#448).
- Settings that are seldom changed fold under the shared `Fold` row (`ui/components/Fold.kt`), "▸ More settings", "Coordinates and time zone", "API key and server" or "API key": one button with an arrow that points to the end while folded and down while open (#448, #449).

### Times

- Every time the owner sets is chosen on Material's time picker (`TimeDialog`, from #338), on the phone's 12- or 24-hour clock, with a text button under it that switches between the dial and typing ("Keyboard", "Clock"): in the one-off away period's entry, the trip entry, the weekly away periods and the charging hours. On a page a time is a `TimeButton` with its name and the time, written by the same formatter as the dashboard's times (`clockOf`), and its problem under it (`TimeChoice`); the focus comes back to the button when the picker closes (#338, #452).

### Snackbars

- `AppSnackbar` draws the app's own **Close** (`action_close`) on every snackbar that asks for a close button, the Undo one too, never Material's "Dismiss"; `BarScaffold` pads the page's bottom by the shown snackbar's height, so the last row and the footer scroll above it (#338).
- An entry's failed store has the one snackbar action **Edit** ("Bewerken") beside Close, and it is the only snackbar a later notice does not take away (#415).

### Dialogs

- An entry dialog has its title at the top; a valid Save closes it at once, and a failed store shows, with the English details, in the entry that Edit reopened: at the top of the trip entry, under the battery level, under the away entry's end time or all-day choice. In the battery and away dialogs Back or a tap beside, with something changed, asks "Discard changes?" and Cancel closes without asking; when a dialog closes the focus goes back to the button that opened it, when that button is on the page in view (#338, #435).
- The trip entry never closes on a tap beside it; Back is its Close (#376).

### Saved state

- Each screen's saved state ends with it: Settings forgets its page, its question and its texts when it closes, and set-up its step and texts when the home opens (#315).
- An entry restored from the saved state that can no longer be read (a time-zone update removed its zone) is closed and forgotten (#338).
