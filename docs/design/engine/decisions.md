# Engine: decisions

The decisions about the engine that both apps share, the desktop app and the Android app, that the code alone does not explain, are in one file per topic. Where the whole decision is in `docs/design/android/`, the rule in these files gives the part that holds for the desktop too and points there.

| File | What it covers |
| --- | --- |
| [files-and-settings.md](files-and-settings.md) | Files of a newer version and damaged files, setting the settings file aside, an older version's trips, panel arrays and the place name, the bounds of every setting, the house's use, typical values, the charge power at home, the notification lead time |
| [rounds-and-notices.md](rounds-and-notices.md) | Rounds, the stored forecast and its freshness, a forecast's moments and a provider's wait, a refused API key, the notices, telling the apps of a change, fetching from the web |
| [plan.md](plan.md) | The plan's rules: its horizon, a day's levels, the grid advice, a departure with a distance and the charging hours |
| [dashboard.md](dashboard.md) | The dashboard model: the solar chart, the day card and its battery levels, the grid advice as shown, the footer and the coming away periods |
| [factory.md](factory.md) | The engine factory |
