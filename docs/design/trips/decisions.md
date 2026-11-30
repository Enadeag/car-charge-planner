# Trips: decisions

Decisions about trips entered by hand ([ADR 0009](../../adr/0009-trips-and-calendar.md), layer 1) that the ADR and the code alone do not explain. Each says what holds now and ends with the issue that settled it. What the terms mean (trip, departure, charging hours, battery check) is in `CONTEXT.md`.

### Bounds and damaged rows

- A trip's distance is more than 0 and at most 20,000 km there and back, well above a drive across a continent and back; it lasts at most 366 days, as the planner goes through a trip day by day; it departs from 1970-01-01T00:00Z and returns before 10000-01-01T00:00Z (#410).
- Both apps' entries refuse a distance beyond 20,000 km before they make the trip, at the distance, with a text that names the engine's limit: "The distance must be at most 20,000 km." on the desktop, in miles rounded down to a whole mile (12,427 mi), so a trip of the distance named is never refused; Android has km only (#410).
- A return more than 366 days after the departure, counted in real hours so that across a clock change it may differ by an hour from the days and times shown, is refused at the return with "A trip can last at most 366 days.", the number from the engine (#410).
- So is a return on 1 January 10000 (UTC) or later, which only a trip edited by hand to return at the end of 9999, or a clock put forward to then, can reach (#410).
- A departure before 1970, which only a device whose clock was put back can offer, is refused with "That trip is over already.", as such a trip is over: on the desktop at the departure's time, on Android at the return, where that text shows already, so the trip entry's layout does not change; the range of moments has no text of its own (#410).
- A row of `trips.json` or `away.json` outside these bounds is a damaged row, as any row the engine cannot read: left out when planning, and while it is in the file no entry of that file can be added, changed or removed. Neither app shows such rows (#410).

### Entering a trip or a one-off away period

- Both apps hold what the owner enters to the engine's entry rules, `TripEntryRules` and `OneOffAwayEntryRules` beside the records: a pure check of the values the app read, the moment of Save and the home's zone, which names the first problem as a `TripProblem` or a `OneOffAwayProblem` (#390).
- A trip's problems are, in this order: a departure before 1970, a return not after the departure, a return at or before now, more than 366 days, a distance of 0 or less, a distance that is no number (the app hands NaN for a text it cannot read), more than 20,000 km, and a return in the year 10000 (#390).
- An away period's problems are an end not after the start, as typed or as moments after a time the clock skips, then an end at or before now. The records themselves keep accepting a trip or period that has ended, so a stored one still loads (#390).
- A trip's distance is typed as a whole number in both apps, read as Settings reads a whole number (the desktop's `NumberText` with its whole path, Android's `readWhole`), with the settings' texts: "Type a whole number, without decimals." for decimals (12.5, 12,0) and "Type the number without a thousands separator." for exactly three digits after a mark (1.000, 1,000) (#543).
- "Type the distance as a number, such as 120." stays for what is no number (empty, letters, 1E3, +5, 12., .5). Spaces around are left out, "007" is 7, "-5" is not more than 0, and a number too long to read is too far, with the limit's text (#543).
- Whole miles are stored as their exact km (10 mi is 16.09344 km), not rounded. A stored distance that is not whole shows rounded and is kept exactly while the field is left as it showed; the desktop shows it without a thousands separator, so what it shows reads back. The record and the engine's rules keep their double (#543).
- Reading the typed times and distance, miles, and the field and words of each problem stay with each app; so does the limit named in miles, rounded down (#390).
- The entries open on the engine's defaults: an away period part of the day from 09:00 to 17:00, a new trip from 08:00 to 18:00, with the 21 days from today offered for its departure and return, widened to a changed trip's own days (#390).
- A changed trip whose distance the owner left as it first showed keeps its stored distance in km on both apps, before it is checked, so a trip too short to show more than 0 is saved as it was (#390).

### Grid charges and the charging hours

- Every grid charge starts within the charging hours, a trip's and the everyday grid advice's alike, and may run on after them (#227).
- A trip's grid charge is placed as late as possible, finished at least an hour before the departure; one whose latest start falls at night moves to the latest start the evening before that still finishes in time (#227).
- Both ends of the charging hours count as within them, an end before the start spans midnight, and an end equal to the start is refused (#227).
- When a trip's grid charge has to start now and now is outside the charging hours, the plan waits for their next start when that still delivers as much before the departure; otherwise the charge starts at once, marked as outside the charging hours (`TripGridCharge.Start.NOW_OUTSIDE_CHARGING_HOURS`), and the advice and the notice say so (#227).

### The charge limit and a trip that leaves short

- A trip's charge limit is the level its charge must end at: what the departure needs plus the daily distance of the days strictly between the day its grid charge starts on and the departure day, rounded up to a whole percentage and at most 100. The grid charge runs after its own day's driving, and the departure day's driving is in what the trip needs (#511).
- On the departure day, and on solar power alone, the charge limit is what the departure needs, rounded up (#511).
- For example, a trip on Sunday that needs 92.82 %, with the car away from Saturday morning to Sunday morning, is charged to 100 % on Friday evening, not to 93 %, after which the car would leave with 84 %; one that needs 59.7 % gets 69 %, not 60 % (#511).
- The trip advice and the notice of the start of its grid charge name the same figure; the day card of the day the charge runs shows the level it ends at, rounded to the nearest whole percent, so the two can differ by one point (#511).
- When the battery leaves more than 1 percentage point under what the trip needs, the plan still charges as far as it can and names the km short, measured with the minimum charge level (#511).
- The engine then names one reason ([engine/plan.md](../engine/plan.md#the-trip-advice)): the trip needs more than a full battery, also over several days with their daily distance, or the daily distance alone takes more than the battery holds above the minimum charge level, so no trip fits; the driving between the charge and the departure; or the trip before it uses the charge (#511).
- Too little time to charge, or the car not at home, keeps the advice's own sentences and has no reason. The reason shows on the advice card only, before the km short, in both apps (#511).

### The battery check

- The owner is asked when a trip is tight: it needs a grid charge, or is short, or leaves less than 5 percentage points above what it needs while solar power did not fill the battery to the target; and only when no battery level was entered in the last 12 hours (#231).
- It is asked within the charging hours, from their start on the day before the departure, or on the day of the trip's grid charge when that is earlier (#231).
- It is asked once per trip, and again only when the trip has come to need at least 10 percentage points more from the grid than when it was asked (#231).
- A click on the battery check opens the entry of today's battery level; on Android a tap or its action **Enter battery level** does ([android/notifications.md](../android/notifications.md#notifications)) (#231, #361).

### Trip notices

- The start of a trip's grid charge is told once per trip, like an announcement of a grid charge: within the notification lead time before a planned start (with a lead of 0, from its start for a short grace; see [Notices](../engine/rounds-and-notices.md#notices)), and, for a charge that has to start now, from the lead time before its start until its end, also outside the charging hours when the plan says so (#231, #360).
- A trip's grid charge stays out of the windows the planner keeps as announced (`announced.json`), so telling it never makes the planner plan a second grid charge (#231).
- A trip that the plan leaves short of km is told once per trip, within the charging hours, from 19:00 on the day before the departure; it names how many km are missing and says to plan a charging stop (#231).
- The three trip notices are kept per trip in `trip-notices.json`, so a restart tells nothing again, and a trip's entry goes a day after its departure (#231).
- Like every notice, nothing about a trip is told on a forecast that is stale or too old, by the rule in [engine/rounds-and-notices.md](../engine/rounds-and-notices.md#notices) (#231).
