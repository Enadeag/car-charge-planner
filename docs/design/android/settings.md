# Android: Settings and every screen

The reasons behind the Settings screens, and what holds on every screen of the app.

### Every screen

- Every button is drawn at least 48 dp high, over Material's 40 dp, through the app's own button wrappers (#315).
- The top app bar's title wraps and the bar grows with it, so nothing is cut off at 200% (#335).
- A control that is off while a change runs stays focusable, drawn as off and ignoring a press, because Compose takes the focus from a disabled control (#375).
- Each screen's saved state ends with it: Settings forgets its page and texts when it closes (#315).

### The list

- There is no About page, no App page and no "Set up again", which is offered for an unusable settings file only (#315).
- **Battery optimisation** is always shown, also when the app is exempt, and opens Android's own list; the app never asks for the exemption itself (#358).
- The seven page icons not in `material-icons-core` are copied into `SettingsIcons.kt`, because the extended library is too large for seven icons; a further icon is copied the same way (#344).

### Saving a page

- Each page has its own Save and stays open after saving (#315).
- A failed save puts "Not saved." under the top app bar and why at the top of the page that scrolls, so the bar never crowds the page out at 200% (#315).
- Each save's outcome is kept until a screen has shown it, oldest first, so a later success never takes a failure's place (#313).

### Typed values

These hold for set-up's forms too.

- A typed value is refused only when the engine's own rules refuse it; nothing is clamped or rounded (#313, #317).
- The amps and the minutes refuse decimals, even `,0`, rather than round them (#313).

### Car and house, Charger, Planning

- Seldom changed settings fold under "More settings", closed when the page opens (the Charger's is open on "Other"). A problem in a folded field opens the fold and keeps it open until the next check finds none (#449, #451, #452).

### Panel arrays

- An array stored by its kWp keeps that kWp while the count, the year and the power are empty (#448).
- The last array's Remove is off, as a system needs at least one array (#315).

### Forecast and API keys

- A server address must be https, also for a server on the phone itself, as the release build's network security configuration refuses plain http. Save checks every value changed on the page, for every provider, chosen or not, so nothing is stored that the app would refuse once that provider is chosen (#509).
- An address stored earlier with `http://` is shown unchanged and never cleared or rewritten, which would send the home's location to the public server; Save refuses it only while its provider is chosen (#509).
- Check connection first checks the values as Save would, and does not ask the provider about an address the app cannot reach (#509).
- A check ignores the provider's wait after an earlier failure, so a newly typed key is tried at once, but a cool-down still holds; it never marks the saved system's forecast as failed (#359).
- The API key field is Material's secure field. Copy and cut are always off; paste works. Its text lives only in the form's memory, never in saved state (#582).
- Keys that cannot be read get an inline note and no retry button: the app tries again by itself (#315).
- While the Forecast page shows, its window is `FLAG_SECURE` and its fields ask for no autofill (#315).
- A closed fold never changes what is saved: a key or address in it that the owner did not touch stays as stored (#459).

### Open source licences

- The licence texts and titles stay English, and the screen does not say so; only expanded texts are read, off the main thread (#331).
