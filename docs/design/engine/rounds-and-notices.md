# Engine: rounds and notices

Decisions about the engine's planning rounds and what they tell: the stored forecast, a provider's answers and waits, a refused API key, the notices, telling the apps of a change, and fetching from the web. Each says what holds now and ends with the issue that settled it.

- [Rounds](#rounds)
- [The stored forecast and its freshness](#the-stored-forecast-and-its-freshness)
- [A forecast's moments and a provider's wait](#a-forecasts-moments-and-a-providers-wait)
- [A refused API key](#a-refused-api-key)
- [Notices](#notices)
- [Telling of a change](#telling-of-a-change)
- [Fetching from the web](#fetching-from-the-web)

How the Android app posts the notices and wakes for them is in [android/notifications.md](../android/notifications.md).

### Rounds

- `Engine.round(ForecastUse)` is one planning round in public. The desktop's schedule calls it with `ASK_PROVIDERS` every minute and soon after each change the owner makes (#359, #392).
- `STORED_ONLY` is used only by the Android app's background work. It never asks a provider and reads no API key: it plans from the primary's stored forecast while that is still useful, else the fallback's, and does not wait for a provider being asked. When the Android app makes which round is in [android/notifications.md](../android/notifications.md#rounds-in-the-background) (#359).

### The stored forecast and its freshness

- Each provider's forecast cache file also keeps whether the provider failed when last asked (`refreshFailed`): written with the file, cleared by its next answer, not by a settings save. Every failed ask counts, a cool-down and a missing required setting included (#359).
- Only a stored-only round reads `refreshFailed`, also when another process wrote it, and then tells that forecast as stale, so nothing is announced; the desktop's rounds, which ask, read no such mark. `Engine.preview` (the set-up and Settings check) never writes it (#359).

### A forecast's moments and a provider's wait

- `StepRules` holds a forecast to the range of moments (`store.Moments`), every step from 1970-01-01T00:00Z on and ending before 10000-01-01T00:00Z, and to a span of at most 16 days from the start of its first step to the end of its last, 16 days included (`StepRules.MAX_SPAN`) (#408).
- So the planner never goes through more than 16 days and a moment can always be turned into a date. The app asks Open-Meteo for 4 days and Forecast.Solar gives 2, so no real answer is refused (#408).
- A provider's answer that breaks these rules is a bad answer, with the rule in English as its reason, as for the other rules of a step. In the forecast cache, steps that break them or a fetch moment outside the range make the stored forecast missing, so it is fetched again; a cool-down outside the range is ignored and leaves the stored forecast as it is (#408).
- A provider's time to wait before it is asked again counts for at most 24 hours from now (`ProviderError.RateLimited.MAX_RETRY_AFTER`), whether it comes in an answer or from the cache, so the provider is asked again after a day at the latest. A later one is cut to that, not refused (#408).
- A wait from the cache is cut in the file too, or the cut wait would move on with the clock. The 24 hours is a choice, not measured against what a provider sends (#408).
- No provider is asked while the clock is before 1970 or at the year 10000 or later (`ProviderAttempt`): the forecast saved with such a moment would read back as missing, so the provider would be asked every round. The stored forecast is used when it is still useful, else there is no forecast, with the clock as the English reason (#408).

### A refused API key

- A 401 or 403 from a provider is `ProviderError.KeyRefused`. `Outlook.NoForecast.keyRefusedBy` and `ForecastSource.keyRefusedBy` name the providers that refused their key, also while a fallback answered or an older forecast is still used, until the provider answers again or the keys or settings are saved. A stored-only round never says so, as it asks nobody (#359).
- Both apps read `keyRefusedBy` for a separate warning on the dashboard, also while a fallback or an older forecast still gives a plan (#359, #391). Neither the desktop's tray icon nor its notifications say it (#391).
- The Android app's Problems notification counts a refused key as a problem ([android/notifications.md](../android/notifications.md#problems-notification)) (#361).
- The desktop shows the provider's own refusal message as the detail under "No forecast" (`OutlookMapper`, `ProviderAttempt`) and in the connection check (the engine's `ConnectionCheck`, which the Android set-up and Settings use too), not while a plan is still given (#359).
- The desktop's dashboard warns above the day card on every day's tab, or above "No forecast" (also for a forecast without days), in Android's words: one card with a line per provider, in the order they were asked, named as `ProviderInfo` names it (by its id when the app does not know it) (#391).
- Before the first plan and without a usable set-up there is no such warning. Set-up's preview of the dashboard leaves it out, as its words point to Settings while the owner is still in set-up (#391).

### Notices

- No notice the engine decides is told while the forecast is stale or more than 6 hours old (`Announcer.MAX_FORECAST_AGE`): not an announcement nor a battery check, as the owner would act on a plan that may be wrong (#231, #359).
- A charge window, the grid advice's window among them, is announced once, the notification lead time before it starts, with what to set in the charger's app. A window that overlaps one announced before counts as announced, as a newer forecast can move a start by a few minutes. A click on an announcement, a tap on Android, opens the dashboard (settled before the issue tracker).
- `Engine.nextNoticeDue(Outlook)` gives the earliest moment at which a window not announced yet (its start minus the lead time) is due, by the rules a round tells them, leaving out a moment at which the forecast would be too old by the rule above (#359).
- The battery check is not part of `nextNoticeDue`, as they wait for the rounds that come anyway. Only the Android app calls it, to set its alarm (#359).
- A notification lead time of 0 tells a window when a round first sees it begun: a running solar window begins at each round's moment, so it is told as soon as it is seen, also after a while (#360).
- Where the start is fixed, a grid charge's window, a lead of 0 tells it from the start for 10 minutes at most (`AT_START_GRACE`: a round or Android's alarm may be late), never past the window's end. `nextNoticeDue` gives the start while it is to come and now inside that time; leads above 0 get no grace (#360).
- A window in `announced.json` is read only when its figures are finite and not negative, its power at most 96 kW, its energy within what that power delivers over its length (plus the small allowance for the planner's rounding), its moments within the range of moments, its end not before its start and its length at most `StepRules.MAX_SPAN` (#408).
- Otherwise the file is unusable, as for a row that cannot be read, and the app never writes such a window (#408).
- The battery check is asked once per departure with a distance, from 19:00 (`Announcer.EVENING`) on the day before it until that day ends, when no battery level was entered that day; a departure asked about is kept in `battery-checks.json` until it leaves, so a restart asks nothing again (ADR 0012).
- A click on the battery check opens the entry of today's battery level; on Android a tap or its action **Enter battery level** does ([android/notifications.md](../android/notifications.md#notifications)) (#231, #361).

### Telling of a change

- The engine tells its `ChangeListener`s after each change of what the plan depends on: `saveConfig`, `setConfigAside`, `setBatteryLevel`, the changes to the away periods, `saveApiKeys` and `applyKeyChanges`, also after one that failed, as a failed write may have left part of it (#392).
- A listener carries nothing: something changed, read what is stored. Both apps do the same for every kind of change, so a kind would be a second list to keep (#392).
- It runs on the caller's thread right after the change and must not block: the desktop hands a round to its planning thread, Android a refresh of the work in the background to the app's scope (#392).
- A listener that throws an exception (not an `Error`) is logged by the engine through slf4j, by its class only, and neither fails the change nor keeps the others from being told (#392).
- Each app adds its listeners once, in its composition root, and they live as long as the engine: an instance list, no removal, no static state (ADR 0005) (#392).
- `EngineChangeListenerTest` sorts every public method of `Engine` into a read or a change by reflection and fails on one in neither list, so a new change cannot forget to tell (#392).
- The desktop's timer coalesces: changes while a round runs or waits get at most one more round, which reads what they stored, instead of one round each, as Android's `RoundWork.once` does (#392).

### Fetching from the web

- Every request of either app carries `HttpGet.USER_AGENT` as its User-Agent: the app's name and its home page, one text in the engine, so the services see one app, without a device or a version (#309).
- A body that ends before its `Content-Length` is an `IOException` in both apps, as soon as the server hangs up, never a shorter body as if it were whole; `HttpGetContractTest` checks it with a plain socket, as `com.sun.net.httpserver` cannot send such an answer (#309).
- A 1xx, 204 or 304 answer with a `Content-Length` is not part of the contract: Java's client refuses such a 204 before `JdkHttpGet` sees it, a final 1xx reaches neither client, and no provider sends a conditional request. `AndroidHttpGet` keeps its own rule, an empty body for them, with its own test (#309).
- Where a typed server address may use plain http is the client's choice, a `PlainHttp` that `ServerAddress.parse` and `SettingFormat.accepts` take without a default, so a form that forgets it does not compile (#509).
- The desktop passes `TO_THIS_COMPUTER`: plain http only to a loopback address (`localhost`, `127.0.0.1`, `[::1]`). Android passes `NEVER`, as its network security configuration refuses plain http even to the phone itself. A request reads an address under the record's own rule, https or plain http to this computer, and leaves the rest to the client's network rules (#509).
- No address on the owner's own network may use plain http yet, and Settings labels nothing as not encrypted; allowing a private address, for which Android would need the local network permission, is #505 (#509).
