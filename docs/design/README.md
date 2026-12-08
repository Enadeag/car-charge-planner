# Design documents

Each folder here is one area of the app and holds the decisions about its behaviour that the code and the tests do not explain: the why of a choice, with the issue that settled it. Where a document and the code disagree, the code is right. Words such as *charge window* and *set-up* are defined in `CONTEXT.md`.

| Folder | What it covers |
| --- | --- |
| `engine/` | The engine both apps share, indexed in [engine/decisions.md](engine/decisions.md) |
| `android/` | The Android app: [set-up](android/setup.md), [the home](android/dashboard.md), [Settings and every screen](android/settings.md), [notifications and background work](android/notifications.md), [build, tests and CI](android/build.md) |
| `settings-window/` | The desktop's Settings and set-up: typed numbers and times |
| `secrets/` | Keeping and removing API keys |
| `battery-level/` | [Research](battery-level/research.md) for #422 on needing the battery level less often by hand |
