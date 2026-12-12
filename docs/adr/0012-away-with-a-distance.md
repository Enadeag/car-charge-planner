---
status: superseded by ADR 0013 (2026-12-12)
---

# One "away" with an optional distance replaces trips

ADR 0009 layer 1 made a trip its own concept beside the away periods: a departure, a return, a distance, two choices ("I can charge at the destination", "Not with this car"), and its own planning. That planning grew a grid charge of its own beside the grid advice, chains of trips that charge for each other, four reasons why a trip leaves short, three notices with their own file, four wordings for the departure day, and many rules on how the trip's charge and the grid advice keep out of each other's way (#511, #553, #557, #558). For an app made for its maintainer and a handful of owners like them, that is more than the question needs: "to how much, and by when?"

Superseded by [ADR 0013](0013-solar-window-only.md): the distance, the grid advice and the battery level are gone.

Decided with the maintainer on 2026-12-07, when the project went back to the basics.

## The decision

- **One concept: away.** A one-off away period gets an optional **distance there and back**. With a distance it does what a trip did: the battery must hold it at the departure. Without one it is time only, as now. Trips as a concept of their own go.
- **The entry** is a start, an end and the optional distance. An owner who can charge at the destination types only the way there; a drive in another car is an away period without a distance. The trip surcharge is a fixed 15% in the engine, without a setting.
- **One grid advice for everything.** A departure with a distance is a deadline for the existing grid advice: the level it needs (the drive, the daily distance of the days away, and the minimum charge level) by an hour before the departure, starting within the charging hours. The trip's own grid charge, its advice with reasons, the chains and the trip notices go.
- **Solar power before a departure** may charge above the target charge level, up to what the departure needs and at most 100%, on the departure day and the day before. The rest comes from the grid.
- **The daily distance** keeps counting on every day, away or not. **Weekly away periods** stay time only.
- **The dashboard** shows the ordinary battery card, with one more line on the departure day: the level at the departure. The grid advice names the deadline ("Charge to 85% before Friday 08:00"); when even a full battery is not enough it names the km short and says to plan a charging stop.
- **Notices:** the grid advice's "start charging", and one battery check on the evening before a departure with a distance, when no battery level was entered that day.
- **Existing trips** are converted once, on both apps: a trip ahead becomes an away period with its distance (half of it when the owner could charge at the destination; none when it was not with this car); trips that are over are dropped. `trips.json` and `trip-notices.json` are removed afterwards.

## Considered options

- **Keep trips, but smaller:** a trip advice with a charge limit and the km short, without chains or reasons. Still two mechanisms that must keep out of each other's way, which is where the hard rules came from.
- **No distances at all:** away periods only, and the owner raises the target before a long drive. Simple, but the plan would no longer see the drives that empty the battery.

## Consequences

- ADR 0009 layer 1 is replaced by this record; layer 2 was withdrawn by ADR 0010 already.
- `engine/plan` loses `TripGridCharge`, `TripAdvice` and the trip notices; the grid advice gains a deadline. This is the heaviest change of the rework and gets the separate Test and Security reviews.
- The trip entries, the Trips card and the departure-day wordings of both apps go; the away entry gains a distance field.

Note, 2026-12-07: a trip that was not with this car is dropped in the conversion, not turned into an away period: away means the car is not at home.
