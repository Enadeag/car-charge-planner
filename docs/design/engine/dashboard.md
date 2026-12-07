# Engine: the dashboard model

Decisions about what the engine's dashboard model, `engine.dashboard`, gives both apps to show: the days, the solar chart, the day card and its battery levels, the grid advice, the footer and the list of away periods. Each says what holds now and ends with the issue that settled it. What each record holds is in its Javadoc; the assumption checks behind the model are comments on #341 and #404. The Android side is in [android/dashboard.md](../android/dashboard.md).

- [The model](#the-model)
- [The solar chart](#the-solar-chart)
- [The day card](#the-day-card)
- [The battery levels](#the-battery-levels)
- [The grid advice](#the-grid-advice)
- [The footer](#the-footer)
- [The coming one-off away periods](#the-coming-one-off-away-periods)

### The model

- The dashboard's rules are the engine's alone, in `engine.dashboard`; each app keeps only the words and the drawing. A client writes its words from the view alone (#400, #401).
- Nothing in `engine.dashboard` reads the clock: "now" is the moment the plan was made (`theEngineReadsNoClock`). Hours are reckoned with the public `plan.Hours`, as the planner does (#400).
- A day is named once, as a `DayName` (today, tomorrow or another day, each with its date), from the day the plan was made in the home's zone; the desktop's `Messages` and Android's words, notices and entries take it (#400).
- These flags and kinds are derived from their components, not stored, so they cannot disagree with them: `DashboardDay.kind()` and `showsBattery()` (#401, #403).

### The solar chart

- The package-private `ChartBuilder` makes each day's `DayChart`, with private constants. The hours shown run from the hour before the first sun to the hour after the last within the day (more than 0.01 kW is sun), or 06:00 to 20:00 (real hours from the day's start) for a day without sun or without a forecast (#400).
- Every day shares one kW scale: the whole kW above the highest sun or the baseload, and at least 1 (#400).
- "Now" is on today only, within the hours shown, their edges included. Every whole clock hour is a tick, by real hours from the day's start (23 or 25 on a clock change day, without the hour the clocks skip). The peak is the first of equal ones (#400).
- Each app picks which ticks it marks (the desktop every third hour, Android as many as fit) and writes the words (#400).
- The desktop's `SolarChartModel` holds the engine's `DayChart` with only its words and none of its records or checks; `SolarChart` and `CurvePoints` draw from the `DayChart`. Which step an hour falls in (`stepAt`) and a step's middle stay the desktop's, as Android has its own (#405).
- The apps' code calls the chart's dashed line the baseload, while its legend and sentence keep "House" ("Huis") (#405).

### The day card

- A day's main window is the plan's first `Window` of the day; its grid energy shows only from 0.05 kWh up, as less is within the forecast's precision (#401).
- The package-private `DayBuilder` gives why a day has no window, the first that holds: the grid advice's day (`GRID`); a day a grid charge starts on (`GRID_CHARGE_STARTS`); then `NOT_NEEDED` or `TOO_LITTLE_SOLAR`. A departure with a distance has no reason of its own: its day is an ordinary day, and the grid advice names its deadline (#401, #460, ADR 0012).
- `GRID_CHARGE_STARTS` is a day the grid advice's window starts on, in the home's time zone, when its window lies on a day before the one it is about ([plan.md](plan.md#the-grid-advice-which-day)) (#460, #558).
- A `GRID_CHARGE_STARTS` card says only "No charge window" and shows the battery chip, and gives no sentence, as none is always true: a full battery has no use for the sun, the day's own driving may be what makes the grid charge needed, and "Charging not needed" would contradict the advice beside it (#460).
- The `GRID_CHARGE_STARTS` rule reads the advice the plan already hands over, so `DayPlan` carries nothing more for it (#460).
- Any other day without a window is `NOT_NEEDED` when the level it starts from, rounded half up as both apps show it, is at or above `DayPlan.wholeChargeToPct()`; otherwise `TOO_LITTLE_SOLAR`. The level after charging is not compared (#460).
- `wholeChargeToPct()` is `chargeToPct` rounded up to a whole percentage, as the grid advice rounds its charge limit, with the plan's millionth of a point of rounding. So 79.6 % with a target of 80 % needs no charging (#460).
- `TOO_LITTLE_SOLAR` covers every cause the planner cannot tell apart: the sun is gone for today, the car is away in the sun hours, no stretch is long or strong enough for the charger, or the forecast is weak. `DayKind` stays `NONE` for it, `NOT_NEEDED` and `GRID_CHARGE_STARTS`; notifications and the tray do not read the reason (#460).
- The day card shows the day's battery levels as `DashboardDay.showsBattery()` says: not for `NOT_NEEDED` and `TOO_LITTLE_SOLAR`, whose heading says all and beside which the Car battery card has the levels. Android's `SourceFigure` calls it for every day and the desktop's `DayMapper` for a day without a window, as a day with one always shows them (#460).
- Whether a level can be entered follows from the day's `DayName` (today) (#401).
- The desktop's `DayMapper` and `BatteryMapper` take the view and use the engine's `DayKind`. Android's screens take `DashboardDay`, and after an away change the app makes the engine's dashboard again at once from the plan it shows (#401).

### The battery levels

- `DayBuilder` hands the first departure's level (`DayPlan.departureLevelPcts`) to `BatteryLevels.departurePct`, on the days a departure with a distance leaves; both apps add it as one more line of the battery card (ADR 0012).

### The grid advice

- When the advice leaves the day short, both apps add a sentence between the why and what to set: when the end level with the charge is above 0, the day still ends below the minimum ("Even with it, the battery ends today at 28%, below the minimum of 30%."); when it is 0 or less, the day runs empty (#553).
- The runs-empty sentence names a reason only when the advice day's driving is more than a full battery (`GridAdviceView.drivingExceedsBattery`, from `DayPlan.drivingPct` above 100, so exactly 100 fits): "Even with it, the battery runs empty today: that day's driving is more than a full battery holds." Otherwise the charge is short for another reason, such as the room or the free time before it, and the sentence has none: "Even with it, the battery runs empty today." (#565).
- The grid charge's announcement carries `fillsBattery`, from `leavesShort()`, set whenever the charge is more than the 1-point floor less than the deficit, whether the room or the free time caps it; its notification then says "as much as can be charged for that day" instead of the minimum it cannot keep (#553).
- The tray's tooltip reads the same advice as the day card (#553).
- The advice has no minimum of its own: the words read the plan's (`DashboardView.levels().minimumPct()`), not one made again from the end level and the deficit (#402).
- The desktop's `GridAdviceMapper` takes the home's zone and the plan's levels and maps the view, also for the tray's tooltip, which makes the dashboard without the stored away periods, as the grid advice does not depend on them; a test pins that, with away periods on the advice's day (#402).

- A departure's advice carries a `Deadline`: its day, the moment an hour before the departure, and the km the charge leaves short. Each app rounds the km up to whole km (#403, ADR 0012).
- `EnergySource` (solar, grid, car) is the engine's, and both apps colour their chips and figures by it. Android's `SourceFigure.kt`, which uses no rule of the dashboard's, is in `ui/home` (#403); no list of model files is kept, as `home/Dashboard.kt` holds no rule either (#405).
- `gridAdviceOn(day)` gives the grid advice only on the day named `DayName.Today`, so the desktop too shows it, in the today wording, only on that day; a plan made by the engine starts on today (#403).

### The footer

- `DashboardView.footer` holds the providers that refused their API key, `keyRefusedBy`, as that is where the forecast came from and it reaches a plan without days too; each app only resolves the names (#404).
- A plan without days has no dashboard, so the footer is also made alone, `Footer.of(ForecastSource, madeAt)` and `Outlook.Planned.footer()`, the same as the dashboard's; the desktop's `OutlookMapper` writes it. The provider is busy only while its cool-down ends after the moment the plan was made (#404).

### The coming one-off away periods

- `DashboardView.away` lists, as `ComingAway`, the stored one-off away periods that end after the moment the plan was made, strictly, in their stored order (#404).
- All-day is the period from one local midnight to the next (23 or 25 hours on a clock change day, and 24 hours from midnight then are not all-day); part of a day starts and ends on the same local day; any other is over days, also one that ends at midnight. The days are `DayName`s from the plan's today in the home's zone (#404).
- A valid stored period never makes `Days` refuse: in a zone whose local date once ran backwards (America/St_Johns on 7 November 2010, from 00:01 back to 23:01 the day before), a period whose end day is not after its start day is `PartOfDay` (#404).
- The package-private `ListBuilder` makes the list. Its tests hold the boundaries: an away period ending at the moment the plan was made and a second after, a cool-down ending at that moment, all-day on 29 March and 25 October, an away period ending at midnight, a zone that is not UTC's, the footer of a plan without days, describing a period that ended (#404).
- On the desktop `OneOffAwayMapper` takes the engine's rows; neither `OneOffAwayModel` nor `OneOffAwayMapper` keeps the moment the plan was made (#404).
