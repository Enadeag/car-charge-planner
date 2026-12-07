package nl.enadeag.carchargeplanner.engine.secrets;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Where the API keys are kept: in the system keychain when it can be used, else in the private file, when that is the
 * {@link KeyFallback fallback}. Values never appear in a log line or an error message.
 *
 * <p>While the file exists, the keys come from it. A save into a keychain that can be used stores the file's keys with
 * the owner's changes, so the keychain then holds exactly what the owner saw, and removes the file once every value
 * was written and read back; nothing moves the file otherwise. Only a missing keychain
 * ({@link KeychainException.Kind#UNAVAILABLE}, never after this store found one) sends a save to the file; a locked
 * keychain, one that does not answer or refuses, fails the save, and nothing goes to the file. With
 * {@link KeyFallback#NONE}, as on Android, the file is never read, written or removed, and a keychain that cannot be
 * used fails the load or the save.
 *
 * <p>The keychain is slow to ask, while the engine wants the keys every minute, so what it gave is kept until the next
 * save, and a keychain that failed is left alone for {@link #RETRY_AFTER}. Loads and saves take turns.
 */
public final class ApiKeys implements SecretsSource {

    /** How long a keychain that could not be used, or not be read, is left alone before it is asked again. */
    public static final Duration RETRY_AFTER = Duration.ofMinutes(5);

    private static final Logger LOG = LoggerFactory.getLogger(ApiKeys.class);

    private final KeychainEntries entries;
    private final SecretsFile file;
    private final KeyFallback fallback;
    private final Clock clock;
    /** What the keychain gave last; null when it must be asked. */
    private Secrets known;
    /** Why the keychain could not be read, while it is left alone; null when there was no usable keychain at all. */
    private SecretsProblem unreadable;
    /** Until when the keychain is left alone after it failed; null when it may be asked. */
    private Instant askAgainAt;
    /** Where the keys were kept when that was found last; null until then. */
    private KeyStorage where;
    /** Whether the keychain answered once, so it is not missing: from then on a save never goes to the file. */
    private boolean keychainFound;
    /** Whether the file holds old keys it could not be rid of after they went into the keychain, so it is ignored. */
    private boolean fileOutdated;

    /**
     * Makes the store; nothing is read or written yet. It takes a {@link Clock}, not an {@code InstantSource}, which
     * Android has only from Android 14 on and desugaring does not add (ADR 0010).
     *
     * @param keychain the system's keychain, or {@link NoKeychain} where there is none
     * @param file where the keys go when the keychain cannot be used and the fallback is the file
     * @param fallback where the keys go when the keychain cannot be used: the file, or nowhere; never null
     * @param clock tells when a keychain that failed may be asked again; only its instant is used; never null
     * @throws IllegalArgumentException when the fallback or the clock is null
     */
    public ApiKeys(Keychain keychain, SecretsFile file, KeyFallback fallback, Clock clock) {
        if (fallback == null) {
            throw new IllegalArgumentException("the fallback must not be null");
        }
        if (clock == null) {
            throw new IllegalArgumentException("the clock must not be null");
        }
        this.entries = new KeychainEntries(keychain);
        this.file = file;
        this.fallback = fallback;
        this.clock = clock;
    }

    /**
     * {@inheritDoc}
     *
     * <p>While the file exists, and is the fallback, the keys come from it. Otherwise asks the keychain the first time,
     * after a save, and once {@link #RETRY_AFTER} has passed since it failed; in between answers from memory. Without a
     * usable keychain and without a file there are no keys.
     *
     * @throws SecretsProblem when the file could not be read or holds a name that is not allowed, the keychain is
     *     locked or could not be read, or, without the file as fallback, the keychain cannot be used
     */
    @Override
    public synchronized Secrets load() throws SecretsProblem {
        if (fileInUse()) {
            keptIn(KeyStorage.FILE);
            return readFile();
        }
        if (known != null) {
            return known;
        }
        if (askAgainAt != null && clock.instant().isBefore(askAgainAt)) {
            if (unreadable != null) {
                throw unreadable;
            }
            return Secrets.NONE;
        }
        unreadable = null;
        try {
            var names = listed();
            if (names == null) {
                leaveAlone(null);
                keptIn(KeyStorage.FILE);
                return Secrets.NONE;
            }
            known = entries.read(names);
            askAgainAt = null;
            keptIn(KeyStorage.KEYCHAIN);
            return known;
        } catch (KeychainException e) {
            keptIn(KeyStorage.KEYCHAIN);
            LOG.warn("the API keys could not be read from the system keychain: " + e.getMessage());
            leaveAlone(new SecretsProblem(switch (e.kind()) {
                case LOCKED -> "The system keychain is locked, so the API keys could not be read. Unlock it.";
                case UNAVAILABLE -> "The system keychain cannot be used now, so the API keys could not be read.";
                case NO_ANSWER -> "The system keychain did not answer, so the API keys could not be read.";
                case REFUSED -> "The API keys in the system keychain could not be read. Enter them again.";
            }));
            throw unreadable;
        }
    }

    /**
     * Applies the owner's changes to the stored keys: every key they did not enter or empty stays as it is, also one
     * the keychain cannot read. Into the keychain when it can be used, with the file's keys, after which the file is
     * removed; when it cannot be removed, it is left as it was and ignored from then on, with a warning in the log, and
     * {@link #fileLeftBehind()} names it so the owner can remove it. Into the file only when there is no keychain at all and the file is the fallback.
     * Always asks the keychain. Blocks while it answers: call it away from the user interface's thread.
     *
     * @param changes what the owner entered and emptied
     * @throws SecretsProblem when nothing was stored: a name has characters that are not allowed; the file exists but
     *     cannot be read; the keychain is locked, does not answer, refused, or was found before and is gone now; the
     *     keychain refused a write or a delete, which never sends the keys to the file, and what it took before it
     *     failed stays; the file could not be written; or, without the file as fallback, the keychain cannot be used
     */
    public synchronized void applyChanges(KeyChanges changes) throws SecretsProblem {
        changes.entered().checkNames();
        known = null;
        unreadable = null;
        askAgainAt = null;
        var inFile = fileInUse() ? readFile() : null;
        List<String> listed;
        try {
            listed = listed();
        } catch (KeychainEntries.DamagedIndex e) {
            listed = List.of(); // its entries cannot be found anyway: a new index starts
        } catch (KeychainException e) {
            LOG.warn("the API keys were not stored: the system keychain could not be used: " + e.getMessage());
            throw new SecretsProblem(e.kind() == KeychainException.Kind.LOCKED
                    ? "The system keychain is locked. Unlock it and save again."
                    : "The system keychain cannot be used now, so the API keys were not stored.");
        }
        if (listed == null) {
            file.write(changes.applyTo(inFile == null ? Secrets.NONE : inFile));
            leaveAlone(null);
            keptIn(KeyStorage.FILE);
            return;
        }
        var stored = inFile == null ? null : changes.applyTo(inFile);
        try {
            entries.write(listed, stored == null ? changes : KeyChanges.entering(stored), stored != null);
        } catch (KeychainException e) {
            LOG.warn("the API keys could not be stored in the system keychain: " + e.getMessage());
            throw new SecretsProblem("The API keys could not be stored in the system keychain (" + e.getMessage()
                    + ").");
        }
        if (stored != null) {
            leaveTheFile();
        }
        keptIn(KeyStorage.KEYCHAIN);
    }

    /**
     * Removes the file once its keys are in the keychain. A file that cannot be removed is never written, so no newly
     * entered key lands on disk, and is ignored from now on, so a later save cannot lay its older keys over newer ones.
     */
    private void leaveTheFile() {
        try {
            file.delete();
            LOG.info("the API keys from " + file.path() + " are in the system keychain now; the file was removed");
        } catch (SecretsProblem notRemoved) {
            fileOutdated = true;
            LOG.warn("the API keys are in the system keychain now, but " + file.path() + " could not be removed: "
                    + "remove it by hand, or it gives older keys at the next start");
        }
    }

    /**
     * The file that still holds older keys after they went into the keychain, as it could not be removed; this store
     * ignores it, but after a restart it would be read again, so the owner should remove it by hand.
     *
     * @return the file; empty when there is none
     */
    public synchronized Optional<Path> fileLeftBehind() {
        return fileOutdated ? Optional.of(file.path()) : Optional.empty();
    }

    /**
     * Where the keys are kept now. Finds out as {@link #load()} does, so it asks the keychain only when a load would.
     *
     * @return the file while it exists or when there is no usable keychain, with the file as fallback; else the
     *     keychain
     */
    public synchronized KeyStorage storage() {
        try {
            load();
        } catch (SecretsProblem ignored) {
            // where they are kept is known all the same
        }
        return where;
    }

    /**
     * The file the keys go to without a keychain, when it is the fallback.
     *
     * @return the file this was made with, also when it is not the fallback
     */
    public SecretsFile file() {
        return file;
    }

    /**
     * @return the names the index lists; null when there is no keychain at all, none was found before, and the file
     *     is the fallback
     * @throws KeychainEntries.DamagedIndex when the index is damaged, or, without the file as fallback, refused
     * @throws KeychainException when the keychain is locked, does not answer, refuses, or is gone after it was found
     */
    private List<String> listed() throws KeychainException {
        try {
            var names = entries.index();
            keychainFound = true;
            return names;
        } catch (KeychainEntries.DamagedIndex e) {
            keychainFound = true;
            throw e;
        } catch (KeychainException e) {
            if (fallback == KeyFallback.NONE) {
                if (e.kind() == KeychainException.Kind.REFUSED) {
                    throw new KeychainEntries.DamagedIndex(); // lost for good: a save starts a new one
                }
                throw e;
            }
            if (e.kind() == KeychainException.Kind.UNAVAILABLE && !keychainFound) {
                return null; // such as no Secret Service, or no logon session for the Credential Manager
            }
            throw e;
        }
    }

    private boolean fileInUse() {
        return fallback == KeyFallback.PRIVATE_FILE && !fileOutdated && file.exists();
    }

    private Secrets readFile() throws SecretsProblem {
        var keys = file.read();
        keys.checkNames();
        return keys;
    }

    private void leaveAlone(SecretsProblem why) {
        unreadable = why;
        askAgainAt = clock.instant().plus(RETRY_AFTER);
    }

    /** Notes where the keys are kept, and logs it when that changed. */
    private void keptIn(KeyStorage storage) {
        if (where == storage) {
            return;
        }
        if (storage == KeyStorage.FILE) {
            LOG.warn("API keys are kept in " + file.path() + ", readable only by you: there is no usable system "
                    + "keychain, or the keys were stored in the file before");
        } else {
            LOG.info("API keys are kept in the system keychain");
        }
        where = storage;
    }
}
