package nl.enadeag.carchargeplanner.engine.secrets;

/** Where the API keys are kept now, so the app can tell the owner. */
public enum KeyStorage {
    /** The system's keychain. */
    KEYCHAIN,
    /**
     * A file readable only by the owner: there is no usable keychain, or the keys were stored there before. Only with
     * {@link KeyFallback#PRIVATE_FILE}.
     */
    FILE
}
