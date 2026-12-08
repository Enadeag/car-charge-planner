# Android: notifications and the work in the background

The reasons behind the notifications, their channels and permission, and the rounds in the background. The engine's part is in [engine/rounds-and-notices.md](../engine/rounds-and-notices.md).

### Notifications

- The battery check's channel id stays `battery_trip_checks` since trips went, as Android keeps the owner's choices under the id (#361).
- Every notification is `VISIBILITY_PRIVATE`: the lock screen shows only "Charge window soon", or the battery check's title (#361).
- Taps go through an explicit, immutable `PendingIntent` to the non-exported alias `.NoticeTap`, so only the app's own intents can take a notification away or open the battery entry (#382).
- The battery check's tap opens the entry only on the home; in set-up or Settings it only brings the app forward (#361).
- The words are made when posted, in the app's language and the phone's clock (#361).
- Away and window times are logged at DEBUG only (#382).

### Problems notification

- An unusable or newer settings file, or a refused key, is a problem; a plan, or no settings file, ends an episode. An episode starts only on a round that asked the providers, so a stored-only round neither starts nor ends one, and the dashboard ends one after it shows the plan, so a slow disk does not hold the plan back (#361).

### Permission card

- The Dutch button is "Instellingen voor meldingen openen", as "Meldingsinstellingen openen" does not fit at 200% on a narrow phone (#361).

### Preferences on the phone

- Two DataStore files: `settings` ("Wi-Fi only"), which moves with a device transfer, and `state`, which stays on the phone (#361, #397).

### Rounds in the background

- One `Mutex` per process keeps rounds apart (#362).
- A failure ends the round as a success. A round without an outlook sets the alarm 9 minutes on, doubling to at most 60 minutes, so the alarm never stops coming (#362).
- The alarm uses the fixed request code 362, so each alarm replaces the last; its receiver runs the round for at most 8 seconds, below the 10 Android gives a broadcast (#362).
- A lead under about 10 minutes is best effort: Android 12 and later may delay the alarm while saving battery (#360, #362).

### WorkManager

- The hourly work and the round now never wait for the battery, and their names never change after a release, or old work is orphaned on phones (#362).
- WorkManager's database lies in `no_backup/`, which Android never backs up or transfers (#362, #397).

### Permissions and manifest

- `RECEIVE_BOOT_COMPLETED` is the app's one permission for the background work; WorkManager's foreground service is removed, as the app never runs work in the foreground (#362).
- `MergedManifestTest` holds the release build's merged manifest to its permissions, exported parts and backup settings, as a library could merge others in (#362, #397).
