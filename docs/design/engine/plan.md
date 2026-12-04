# Engine: the plan's rules

Decisions about how the planner makes a plan: its horizon, a day's battery levels, the grid advice and the trip advice. Each says what holds now and ends with the issue that settled it. How the dashboard shows the plan is in [dashboard.md](dashboard.md); the trip rules that ADR 0009 does not carry are in [trips/decisions.md](../trips/decisions.md).

- [The horizon](#the-horizon)
- [A day's levels](#a-days-levels)
- [The grid advice: which day](#the-grid-advice-which-day)
- [The grid advice: the charge](#the-grid-advice-the-charge)
- [The grid advice: before or after the day's driving](#the-grid-advice-before-or-after-the-days-driving)
- [The trip advice](#the-trip-advice)

### The horizon

- The planner plans at most 16 days, today included (`Planner.MAX_DAYS`): up to the start of the sixteenth day after today, or the end of the forecast when that comes first, without the steps and the trips after it (#408).
- A forecast spans no more ([rounds-and-notices.md](rounds-and-notices.md#a-forecasts-moments-and-a-providers-wait)), so with a right clock only a forecast that reaches beyond the horizon loses its last hours, which no provider gives (they give two to four days); a clock put back does not have every day from its date to the forecast's planned (#408).
- A clock outside a trip's range of moments plans nothing, so a date can always be made from it. A forecast that starts after the horizon gives a plan without days, which both apps show as a forecast without days to plan (#408).
- A plan with twenty trips that leave within the forecast ends within the test's limit of 30 seconds; the number of trips and away periods has no bound yet, so a hand-edited file with thousands of them can still keep a round busy (#408).

### A day's levels

- Each `DayPlan` hands over `chargeToPct`, the level the day's solar charging aims at: the highest cap of the day's parts, which is the target, or more on a day the plan charges above it for a trip (from the trip's first day of charging above the target), and on a day with a departure the highest of its parts before and after it (#460).
- A trip's grid charge does not raise `chargeToPct`: the day it starts on never reaches the comparison that reads it ([dashboard.md](dashboard.md#the-day-card)) (#460).
- `DayPlan.departureLevelPcts` holds the level at each of the day's departures, in time order, after the solar charging and a trip's grid charge on that day before it: the trip advice's departure level. `Planner.planDay` fills it (#512).
- The level after charging (`DayPlan.levelAfterChargingPct`, the card's `afterPct`) is the highest level the car really reaches that day, so the card never shows a level the car does not reach (#508, #512).
- Where a trip's grid charge on the evening before the departure is the day's highest point, the level after charging is the trip advice's level and the next day's start; on a departure day it can come after the return. The card rounds it to the nearest whole percent and the advice's charge limit rounds up, so the two can differ by one point (#508, #512).
- The day's end level is `DayPlan.endLevelPct` (0 to 100, the next day's start), and `DayPlan.drivingShortPct` holds the part of the day's driving the battery cannot hold (#508).

### The grid advice: which day

- `GridAdvisor` reads a day whose `drivingShortPct` is more than its 1-point floor (`MIN_DEFICIT_PCT`) by that run-out alone (`-drivingShortPct`), whatever a trip's grid charge brings that evening, as the car cannot drive on an empty battery: such a day gets the advice for all of its run-out, in the "runs empty" words (#508, #511).
- Every other day reads as the end level less that part, so a trip's grid charge after the day's driving counts for the day it runs on. An ordinary day that dips under the minimum before that evening's grid charge for a trip gets no advice of its own, as the plan puts that grid charge as late as it can on purpose (#508, #511).
- The grid advice is for the first group of dips: from the first dip (a day not a trip's, more than the 1-point floor below the minimum) up to the first later day that keeps nothing of an earlier charge (below), and up to and including the first day that runs out, a trip's day too. Later groups wait (#558).
- The group's worst dip, the earlier on a tie, is `GridAdvice.day`. A window on or before the first dip's day, after the return of the trips that leave before it, takes the most one there brings; else the worst's own placement holds (#558).
- A grid charge counts only as far as the days after the window's, up to the advice's day, keep it: nothing above a full battery at the day's highest level (`levelAfterChargingPct`), nothing above what its solar charging aims at (`chargeToPct`), and nothing on a day a trip's grid charge starts, as that charges to its own limit (#558).
- A window that starts before its own day's last solar window is capped the same way. A day that keeps less than the 1-point floor ends a group (#558, #561).

### The grid advice: the charge

- On a run-out day the charge must come before its driving, so the room there caps the advice's energy: at most the room up to a full battery at the window's start, 100 less `GridAdvisor`'s level at that moment, which counts a trip's return, the solar windows and a trip's grid charge before it (#553, #557).
- On the run-out day the window starts after the solar charging the plan still puts in that day (not before the end of that day's last solar window), so the charge limit never stops the day's own sun (#557).
- An ordinary dip's own day always has room after its driving, as its end level plus the deficit is the minimum, but not always the free time for it. A day before a run-out day also has the room after its driving ([below](#the-grid-advice-before-or-after-the-days-driving)) (#557).
- Per day the largest charge that has a window counts: per start in the charging hours the deficit, the room there, or what the charger delivers at its highest current in the free time from there, whichever is least. The room is worked out once per quarter of an hour (#553).
- Of the days, the one whose charge brings the most wins, on a tie (to a millionth of a kWh) the latest (#553).
- A day with less than 1 point of room (`MIN_DEFICIT_PCT`) has none. Without a window the charge is the largest of the last day with room, and when no day has room the run-out gets no advice, as a grid charge cannot help (#553).
- A window capped by the room is shorter and its charge limit is 100%; one capped by the free time may stop below that. A trip's grid charge that evening keeps its window, and the advice's stays clear of it (#553).
- An ordinary dip whose whole charge no day can take in one window, for lack of room or free time, gets the most that one window can, by the run-out's rule (the day whose window brings the most); `leavesShort()` says so when that leaves the day more than the 1-point floor below the minimum. Without any window it is still advised the whole deficit (#557, #40).
- `GridPlacements.placements` takes at least one quarter of an hour for a grid charge, also for an energy too small to fill one, for the grid advice and a trip's grid charge alike; the one-point floors of `GridAdvisor` and `Planner` stay the only minimum. Such a window ends five minutes after its start rather than on it, as a window needs a length (#515).

### The grid advice: before or after the day's driving

- A grid advice window counts before its day's driving when the room at its start holds its charge; its charge limit is then the level there plus the charge (#557).
- Otherwise it counts after that day's driving, as a trip's grid charge on a day before the departure does: the room is then 100 less the level the day ends at (`DayPlan.endLevelPct`), and its charge limit is that end level plus the charge (#557).
- A window after the driving is the one that starts the latest within the charging hours, not before now, the end of the day's last solar window or the end of the day's last absence; on a tie the one that takes the least from the grid, then the lowest current (a trip's grid charge ranks the least import first) (#557).
- For example, 400 km a day from a full battery at 07:00, with only Friday in the forecast, gives Friday's 2.9-point dip a window from 22:00 with a charge limit of 30% (#557).
- Only the run-out day itself has no room after its driving; a day before it has both. So 250 km a day from a full battery at 07:00 on Friday, with the car away on Saturday, gives Saturday's run-out a Friday evening window with a charge limit of 95% (#557).
- A window ends by its day's midnight when one that does takes the whole charge; otherwise one that brings more runs on: it starts before midnight, counts after the day's driving (never on the run-out day), and stops before the next day's absences and solar windows and an hour before a departure; on a tie the highest current wins (#40).
- A running announced window, also one carried past midnight into the day's start level, counts its grid charge in full, up to a full battery, so the same dip gets no second advice. Its sun counts only up to the target, or the level it starts from when higher: for a solar window the owner sets the car's limit to the target (#40).
- The plan has no time of day for the driving, and away time does not count as it, but a day's absence is when the car may be driven: a window after the driving does not start before the day's last absence ends (a one-off period, a weekly one or a trip that overlaps the day) (#557).
- When no window fits after that absence there is none that day, so the advice falls back to another day or to no window. A car away from 14:00 to 23:59 on a sunless day, with only that day in the forecast, gets no window: 13:15 to 14:00, with a charge limit of 20% on a full battery, would charge nothing (#557).
- A day without an absence keeps the latest start, so charging hours that end in the morning, such as 07:00 to 09:00, still put a window that counts after the driving at 09:00, which on a full battery charges nothing: a known edge case (#557).
- A limit after the driving can lie near the minimum, below what some cars let you set; the app does not know the car (#557).

### The trip advice

- `TripAdvice.chargeLimitPct` is a component the planner sets, not derived from `neededPct`, by the rule in [trips/decisions.md](../trips/decisions.md#the-charge-limit-and-a-trip-that-leaves-short). `TripPlan` and `TripChargeStart` carry it (#511).
- `TripAdvice.requiredPct` is what the trip itself needs at its departure, without the cap at 100 and without what it charges for the trips after it; `kmShort` is measured against it, the minimum charge level included (#511).
- `TripAdvice.shortfall`, the enum `TripAdvice.Shortfall`, is present exactly when the departure is more than 1 point under `requiredPct` and the planner can name why. Too little time to charge or the car not at home has none, as the advice's start sentence says it (#511).
- The reasons are, in this order: `requiredPct` more than 1 point above 100 (`BEYOND_A_FULL_BATTERY`, or `DAILY_DISTANCE_BEYOND_THE_BATTERY` when the full daily distance is more than 100 less the minimum charge level); the charge's end level more than 1 point above 100 (`DRIVING_AFTER_THE_CHARGE`); the trip before it charging for it too (`TRIP_BEFORE_USES_THE_CHARGE`) (#511).
- Each 1-point floor keeps a figure that rounds to 100 % from reading as more (#511).
