package nl.enadeag.carchargeplanner.desktop.settings.store;

/** What pressing Save came to. */
public sealed interface SaveOutcome {

    /**
     * Everything was stored.
     *
     * @param keysInFile whether the API keys went to the private file, as no system keychain could be used
     * @param fileNotRemoved whether the API keys went into the keychain but the private file with the older keys could
     *     not be removed, so the owner removes it by hand
     */
    record Saved(boolean keysInFile, boolean fileNotRemoved) implements SaveOutcome {
    }

    /**
     * The system refused to start the app at login, or to stop it; nothing after it was stored.
     *
     * @param detail the system's reason, as it gave it
     */
    record StartAtLoginRefused(String detail) implements SaveOutcome {
    }

    /**
     * The API keys could not be stored, such as while the keychain is locked; nothing after them was stored. The
     * reason, in English, is in the log.
     */
    record KeysNotSaved() implements SaveOutcome {
    }

    /**
     * A file could not be written, or the work failed; what was stored before that stays stored.
     *
     * @param detail the system's error, as it gave it
     */
    record Failed(String detail) implements SaveOutcome {
    }
}
