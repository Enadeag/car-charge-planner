# Engine: rounds and notices

The reasons behind the engine's planning rounds and what they tell. How the Android app posts the notices and wakes for them is in [android/notifications.md](../android/notifications.md).

### Rounds

- `Engine.round(ForecastUse)` is one planning round. `STORED_ONLY` is for the Android app's background work only: it never asks a provider, reads no API key and does not wait for a provider being asked (#359).

### The stored forecast and its freshness

- Each provider's forecast cache also keeps whether the provider failed when last asked (`refreshFailed`). A stored-only round reads it, also when another process wrote it, and then tells that forecast as stale, so nothing is announced on a forecast the app could not refresh (#359). A round whose cache answers within the minimum refresh interval reads it too, as a refresh the owner asked for may have failed in that interval; a refused key is told then as well (#629).
- The owner's Refresh asks the provider at once (`ForecastUse.REFRESH`): the owner sees the result of a new try, not of the wait. A cool-down still holds: it is the provider's word (#629).
- Why the last refresh failed is kept in memory only, so a stale forecast that another process, or a run before a restart, could not refresh is told without a reason (#629).

### A forecast's moments and a provider's wait

- A forecast is held to at most 16 days and to the range of moments a date can be made from, so the planner never goes through more and a moment can always be turned into a date; no real provider gives more than four days (#408).
- A provider's wait counts for at most 24 hours, so the provider is asked again after a day at the latest; the 24 hours is a choice, not measured. A wait from the cache is cut in the file too, or the cut wait would move on with the clock (#408).
- No provider is asked while the clock is outside the range of moments, as the forecast saved would read back as missing and the provider would be asked every round (#408).

### A refused API key

- A 401 or 403 is a refused key, named (`keyRefusedBy`) until the provider answers again or the keys or settings are saved, also while a fallback or an older forecast gives a plan: a refused key does not fix itself (#359).
- Both apps warn of it on the dashboard; neither the desktop's tray nor its notifications say it (#391). Set-up's preview leaves the warning out, as its words point to Settings (#391).

### Notices

- No notice is told while the forecast is stale or more than 6 hours old, as the owner would act on a plan that may be wrong (#231, #359).
- A window that overlaps one announced before counts as announced, as a newer forecast can move a start by a few minutes.
- A lead of 0 tells a grid charge's window from its start for at most 10 minutes, as a round or Android's alarm may be late; a solar window begins at each round's moment, so it is told as soon as it is seen (#360).
- The battery check is not part of `nextNoticeDue`: it waits for the rounds that come anyway (#359).
- A departure asked about by a battery check is kept in `battery-checks.json` until it leaves, so a restart asks nothing again (ADR 0012).

### Telling of a change

- A `ChangeListener` carries nothing: something changed, read what is stored. Both apps do the same for every kind of change, so a kind would be a second list to keep (#392).
- The engine tells after a change that failed too, as a failed write may have left part of it (#392).
- `EngineChangeListenerTest` sorts every public method of `Engine` into a read or a change, so a new change cannot forget to tell (#392).
- The desktop's timer coalesces changes that come while a round runs into one more round (#392).

### Fetching from the web

- Every request carries one User-Agent, the app's name and home page, without a device or a version (#309).
- A body that ends before its `Content-Length` is an `IOException`, never a shorter body as if it were whole (#309).
- Where a typed server address may use plain http is the client's choice, a `PlainHttp` without a default, so a form that forgets it does not compile. The desktop allows it only to this computer; Android never, as its network security configuration refuses it (#509).
- No address on the owner's own network may use plain http yet; that is #505.
