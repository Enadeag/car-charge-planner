# Engine: the plan's rules

How the planner makes a plan, where the code alone does not say why: its horizon, a day's levels, the grid advice and a departure with a distance ([ADR 0012](../../adr/0012-away-with-a-distance.md)). The tests in `engine/plan` hold the examples. How the dashboard shows the plan is in [dashboard.md](dashboard.md).

### The horizon

- The planner plans at most 16 days, as a forecast spans no more ([rounds-and-notices.md](rounds-and-notices.md#a-forecasts-moments-and-a-providers-wait)); no provider gives more than four (#408).
- The number of away periods has no bound, so a hand-edited file with thousands of them can keep a round busy; accepted (#408).

### A day's levels

- The level after charging (`levelAfterChargingPct`) is the highest level the car really reaches that day, so the card never shows a level the car does not reach (#508, #512).
- `drivingShortPct` holds the part of the day's driving the battery cannot hold, as the end level alone cannot go below 0 (#508).

### The grid advice: which day

- A day that runs out reads by its run-out alone, as the car cannot drive on an empty battery; such a day gets the advice for all of it (#508, #511).
- The advice is for the first group of dips, up to the first day that keeps nothing of an earlier charge, a departure, or the first run-out. Later groups wait (#558).
- A departure the battery would not hold, on or before the first dip, is advised first (ADR 0012).
- A grid charge counts only as far as the days after its window keep it: nothing above a full battery, nor above what their solar charging aims at (#558, #561).

### The grid advice: the charge

- On a run-out day the charge must come before the driving, so the room up to a full battery caps it, and its window starts after the day's own solar charging, so the charge limit never stops the sun (#553, #557).
- Of the days, the one whose charge brings the most wins, on a tie the latest (#553).
- When no day has room, a run-out gets no advice, as a grid charge cannot help (#553).
- An ordinary dip that no one window can fill gets the most one window can, and says it leaves the day short (#557, #40).
- A grid charge takes at least a quarter of an hour, also for an energy too small to fill one, as a window needs a length (#515).

### The grid advice: before or after the day's driving

- The plan has no time of day for the driving. A window counts before it when the room at its start holds its charge; otherwise after it, and then its charge limit is the day's end level plus the charge (#557).
- A window after the driving starts as late as it can, and not before the day's last absence ends, as that is when the car may be driven (#557).
- Known edge cases: charging hours that end in the morning can put a window after the driving that charges nothing on a full battery, and a limit after the driving can lie below what some cars let you set; the app does not know the car (#557).
- A window may run on past midnight when that brings more, and stops before the next day's absences and an hour before a departure (#40).
- A running announced window counts its grid charge in full, so the same dip gets no second advice; its sun counts only up to the target, as for a solar window the owner sets the car's limit to the target (#40).

### A departure with a distance

- A departure needs the minimum charge level plus the drive with a fixed surcharge, plus the daily distance of the days it covers; the old setting `car.tripSurchargePct` is ignored (ADR 0012).
- Its charge is done an hour before the departure. When no window can be, it charges at the highest current until the car leaves, and what is still short shows as km short (ADR 0012, #604).
- Its charge limit adds the daily distance of the days between the window and the departure, as the window charges after its own day's driving (#511).
- The days a departure covers get no advice of their own (ADR 0012).
- A departure that left after the battery level was entered keeps counting: its drive, and the daily distance of its days up to now, come off that level, so the next dip after the return gets its advice from the return on; an assumed level is taken as it is. The away file keeps such a departure until a level is entered after it, and the evening-before battery check quotes the level the plan starts from (#624).
- Before it, the departure's advice names the first day after the return, before the next departure, that ends below the minimum even with its charge, as text only; that day's charge waits for the departure (#558, #624).

### The charging hours

- Every grid charge starts within the charging hours and may run on after them; an end before the start spans midnight (#227).
