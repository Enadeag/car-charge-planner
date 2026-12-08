# Android: set-up

The reasons behind the first-run set-up and the place search, which Settings' Location page shares.

### Steps

- Set-up is seven steps without a navigation library (#314, #450).
- Set-up does not ask for the house's use: it saves the typical value (#450).
- Set-up has no Planning step, so the charging hours are chosen in Settings only (#452).
- Set-up forgets its step and texts when the home opens, because its forms' saved-state keys are the same as Settings' (#315).
- A failed check shows **Check again** and the details, and Finish stays on (#314).
- The charge power's choice is kept in the saved state as the name of `ChargePowerChoice`, so a set-up that comes back after the system ended the app keeps it; kept state that no longer fits counts as no choice (#451).

### Time zone

- A chosen place sets the zone; typed coordinates put it back to the phone's zone unless the owner chose one by hand. The phone's zone is read when used, not at start (#314, #449). Settings treats a stored zone as chosen by hand (#315).

### Place search

- The search runs on the Search key, never per keystroke, and asks in the app's language, so place names come in the language the app shows (#314).
- The results do not survive the system ending the app; the typed text does (#314).
- The place name holds while the fields show the place's coordinates at their four decimals: typing a digit and putting it back keeps it, a real difference drops it at once (#449).
- After a choice the focus moves to the top line, as the result it was on is gone, once per choice (#343, #449).
- "Use the phone's location" takes one coarse fix from Android's network provider, rounded to two decimals (about 1 km), and fills the fields as typing would: nothing saved, no place name. Only `ACCESS_COARSE_LOCATION`, asked on the press (#312).
- A refusal after which Android wants no rationale is "for good", known in memory only and checked again on each press (#312).
- A failure leaves the fields as they were; a late fix after leaving the page is dropped (#312).

### Language

- A language change keeps what was typed, and numbers keep their decimal mark, read either way (#314).
