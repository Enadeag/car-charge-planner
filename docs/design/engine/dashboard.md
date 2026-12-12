# Engine: the dashboard model

The reasons behind `engine.dashboard`, the model both apps show. What each record holds is in its Javadoc. The Android side is in [android/dashboard.md](../android/dashboard.md).

### The model

- The dashboard's rules are the engine's alone; each app keeps only the words and the drawing, so the two apps cannot disagree (#400, #401).
- Nothing in `engine.dashboard` reads the clock: "now" is the moment the plan was made (`theEngineReadsNoClock`) (#400).
- Flags such as `DashboardDay.kind()` are derived, not stored, so they cannot disagree with what they come from (#401).

### The solar chart

- Every day shares one kW scale (#400).
- Each app picks which ticks it marks and writes the words (#400).

### The day card

- A window's grid energy shows only from 0.05 kWh, as less is within the forecast's precision (#401).

### The footer

- A plan without days has no dashboard, so the footer is also made alone (`Footer.of`), the same as the dashboard's (#404).

### The coming one-off away periods

- All-day is midnight to midnight, also on a day of 23 or 25 hours. In a zone whose local date once ran backwards (America/St_Johns, 7 November 2010), a period whose end day is not after its start day is part of a day, so a valid stored period never fails (#404).
