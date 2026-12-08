# Engine: the dashboard model

The reasons behind `engine.dashboard`, the model both apps show. What each record holds is in its Javadoc. The Android side is in [android/dashboard.md](../android/dashboard.md).

### The model

- The dashboard's rules are the engine's alone; each app keeps only the words and the drawing, so the two apps cannot disagree (#400, #401).
- Nothing in `engine.dashboard` reads the clock: "now" is the moment the plan was made (`theEngineReadsNoClock`) (#400).
- Flags such as `DashboardDay.kind()` and `showsBattery()` are derived, not stored, so they cannot disagree with what they come from (#401, #403).

### The solar chart

- Every day shares one kW scale (#400).
- Each app picks which ticks it marks and writes the words (#400).

### The day card

- A window's grid energy shows only from 0.05 kWh, as less is within the forecast's precision (#401).
- A day on which a grid charge starts for a later day says only "No charge window", without a sentence: no sentence would always be true, and "Charging not needed" would contradict the advice beside it (#460).
- A day is "Charging not needed" when the level it starts from, rounded as both apps show it, reaches the charge level the day aims at, rounded up as the grid advice rounds; otherwise "too little solar", which covers every cause the planner cannot tell apart (#460).
- Days without a window show no battery chip, as their heading says all and the Car battery card has the levels (#460).

### The grid advice

- The advice has no minimum of its own: the words read the plan's, not one made again (#402).
- The advice is shown on today only, as a plan made by the engine starts on today (#403).
- The tray's tooltip makes the dashboard without the away periods, as the grid advice does not depend on them; a test pins that (#402).

### The footer

- A plan without days has no dashboard, so the footer is also made alone (`Footer.of`), the same as the dashboard's (#404).

### The coming one-off away periods

- All-day is midnight to midnight, also on a day of 23 or 25 hours. In a zone whose local date once ran backwards (America/St_Johns, 7 November 2010), a period whose end day is not after its start day is part of a day, so a valid stored period never fails (#404).
