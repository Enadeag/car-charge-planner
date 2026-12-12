# Engine: the plan's rules

How the planner makes a plan, where the code alone does not say why: its horizon. The plan has only solar windows, while the car is home, however full the car is ([ADR 0013](../../adr/0013-solar-window-only.md)). The tests in `engine/plan` hold the examples. How the dashboard shows the plan is in [dashboard.md](dashboard.md).

### The horizon

- The planner plans at most 16 days, as a forecast spans no more ([rounds-and-notices.md](rounds-and-notices.md#a-forecasts-moments-and-a-providers-wait)); no provider gives more than four (#408).
- The number of away periods has no bound, so a hand-edited file with thousands of them can keep a round busy; accepted (#408).
