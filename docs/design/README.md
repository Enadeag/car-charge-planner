# Design documents

Each folder here is one area of the app and holds the decisions about its behaviour (its defaults, edge cases and errors) that the code alone does not explain, grouped by subject. Each bullet is one rule that says what holds now, with the issue or pull request that settled it; the history is in the issues and the CHANGELOG, and what a class holds is in its Javadoc. `secrets/`, `settings-window/` and `trips/` keep their decisions in one **`decisions.md`**; `engine/` and `android/` in a file per topic, each opening with an index of its sections. It is where the maintainer's review process records such a decision. Where a document and the code disagree, the code is right.

| Folder | What it covers |
| --- | --- |
| `secrets/` | Decisions about keeping and removing API keys and links |
| `settings-window/` | Decisions about the desktop's Settings and set-up: how a number field reads, steps and checks what is typed against the engine's rules |
| `android/` | Decisions about the Android app: [set-up](android/setup.md), [the home and dashboard](android/dashboard.md), [Settings](android/settings.md), [notifications and the work in the background](android/notifications.md), [every screen](android/screens.md), and [build, tests and CI](android/build.md) |
| `engine/` | Decisions about the engine that both apps share, indexed in [engine/decisions.md](engine/decisions.md): [files and settings](engine/files-and-settings.md), [rounds and notices](engine/rounds-and-notices.md), [the plan's rules](engine/plan.md), [the dashboard model](engine/dashboard.md), and [the factory and the architecture tests](engine/factory.md) |
| `battery-level/` | [Research](battery-level/research.md) (2026-12-07, #422) on needing the battery level less often by hand: projecting it with the plan, chargers, the car makers' routes and Android Auto |
| `trips/` | Decisions about trips entered by hand that ADR 0009 does not carry: the charging hours' edge cases and the trip notices |

The design documents of the Python version (specs, reviews and tickets) were removed on 2026-11-10 and are in the git history before that date.

Words such as *charge window*, *away period* and *set-up* are defined in `CONTEXT.md`.

## Findings worth knowing about

Found in the Python version; the Java version meets the same problems with other libraries.

- **D-Bus integer types:** a desktop notification over D-Bus needs its id as an unsigned integer, and a library that sends it as a signed one makes the call fail.
- **Single instance race:** listening on a socket path that another live server holds can succeed and take over its socket, so two simultaneous starts can both believe they are the first.
