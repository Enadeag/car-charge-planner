# Secrets: decisions

How the app keeps and removes the owner's API keys, where the code alone does not say why.

### Every keychain

- On Android the Keystore key needs no authentication by the owner: it protects the secrets because it never leaves the device, so there is nothing to unlock and the store never reports `LOCKED` (#268).
- Every keychain gives back exactly what was written, an empty value as empty, not missing; `KeychainContractTest` checks this for every store (#268).
- A keychain fails in four kinds (unavailable, no answer, locked, refused) and throws only a `KeychainException` (#268).

### Where the API keys are kept

- Whether the keys may fall back to `secrets.json` is a setting of `ApiKeys`: `PRIVATE_FILE` on the desktop, `NONE` on Android (#305).
- Only a missing keychain sends a save to the file. The app never asks to unlock a keychain, and a locked one, one that does not answer, a refusal or a keychain that was there before fails the save with "Not saved" and never sends a key to the file. A save into the file says so, and Settings stays open so the owner reads it.
- While the file exists its keys are read and the keychain is not. A save into the keychain stores the file's keys with the owner's changes and removes the other names, so the keychain holds exactly what the owner saw and a removed key does not come back; the file is removed once every value was written and read back.
- When the file cannot be removed, the save still counts, but the file is never written again: not with the keys, as a newly entered key would land on disk unseen, and not emptied, as an empty file would empty the keychain at the next save. The owner removes it by hand, because after a restart it would be read again and its older keys laid over the keychain's.
- A `secrets.json` that cannot be read fails the save and stays as it is, so the owner can look at it.
- With `NONE` the keys never end up unencrypted: `secrets.json` is never read, written or removed (#305).
- A save writes only what the owner entered or emptied, so an entry the keychain cannot read, such as one it can no longer decrypt, is left alone (#292).

### The Android keychain

- The keys are kept in one file, `keychain.json` in `noBackupFilesDir`, each value encrypted with AES-GCM under a key in the Android Keystore, with the entry's name as additional authenticated data, so an entry moved to another name fails its check (#306).
- The Keystore key needs no authentication, is usable while the phone is locked and is not in StrongBox (#306).
- The store's logic sits behind a seam for its keys (`KeychainKeys`), so `KeychainContractTest` runs on the JVM on every pull request and an instrumented test runs it on the real Keystore (#306).
- The store answers `REFUSED` only for what is lost for good, and `UNAVAILABLE` for a failure that may pass (#306).
- The store never removes a key or an entry. When the key in use is lost for good, the next write makes a new one under the next alias; the old entries stay, readable again should the key come back (#306).
- A file that is not this format is moved aside to `keychain.json.damaged` before the next write, so it can still be looked at; a file of a newer version is never overwritten or moved (#306).
- The keys never leave the phone: `noBackupFilesDir` is never backed up or transferred, so the keys must be entered again on the owner's next phone (#306, #397).

### Backup and transfer

- `allowBackup` is `true`, because Android 10 and 11 transfer an app's files to a new phone only with backup on. Both rule files name what moves, file by file; anything not named stays, and `no_backup/` never moves (#397).
- In the Android 10 and 11 rules every include requires `deviceToDeviceTransfer`, so a cloud or `adb backup` takes nothing; from Android 12 on, `cloud-backup` excludes every domain (#397).
- Accepted risk: on Android 10 and 11 the transfer flag is set by the maker's transport, so a maker's backup that sets it wrongly could take the settings and the away periods, never the keys. `adb restore` can put the listed files into the app, but needs the owner's unlocked phone with USB debugging and a confirming tap, and gives nothing Settings does not (#397).
- After a transfer the API key fields are empty and the app does not ask by itself, as the settings file does not record that a key existed; a notice of its own is #500 (#397).

### The API key on screen

- The Android API key field gives accessibility services its text, flagged as a password, as a platform password field does. It is marked `isSensitiveData`, so from Android 14 only services that declare themselves accessibility tools get it (#582).
