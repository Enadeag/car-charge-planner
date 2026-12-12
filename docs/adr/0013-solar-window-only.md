---
status: accepted
---

# Solar window only: no battery level, no km, no grid advice

The plan used to ask for the battery level, the car's capacity and consumption, the minimum and target charge level, and the km of an away period, so that it could advise a grid charge and a charge limit. In real use that is too much admin: entering levels and km every time is work the owner does not keep up, and the car or the charger stops charging at its own limit anyway.

Decided with the maintainer on 2026-12-12 (#632).

## The decision

The app does one thing: it shows the **charge window**, the period with enough solar surplus while the car is home, however full the car is. The owner sets the charge current in the charger's app and the car or the charger stops at its own limit.

## Consequences

- **Goes:** the battery level and its entry, the car's capacity and consumption, the minimum and target charge level, the km on away periods, the daily distance, the grid advice with its charge limit and charging hours, and the battery check notification.
- **Reading the car** (its battery level through a car maker's service, the "official route") goes too, as nothing uses a level any more.
- **Stays:** the charger's settings and the advised charge current, the away periods without a distance (weekly and one-off), the planning margin, import tolerance, shortest window and lead time, the announcement.
- Settings and data files of 0.9.x still load: fields that no longer exist are ignored and dropped at the next save.
- ADR 0012 is superseded, and with it what was left of ADR 0009. The work follows in #633 (engine), #634 (desktop) and #635 (Android); until then the docs describe the target.
