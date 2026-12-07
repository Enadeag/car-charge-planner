package nl.enadeag.carchargeplanner.engine.secrets;

/** The keychain is missing, locked or failed; {@link #kind()} says which. The message never holds a value. */
public class KeychainException extends Exception {

    /** What kind of failure it is; what the engine does with each is in {@link ApiKeys}. */
    public enum Kind {
        /**
         * There is no keychain the app can use, such as no Secret Service on the desktop or no logon session for the
         * Credential Manager; on Android, the store cannot be used now.
         */
        UNAVAILABLE,
        /** The keychain is there but did not answer in time, or the call was given up on or interrupted. */
        NO_ANSWER,
        /**
         * The keychain is there but locked: the keys are not available until the owner unlocks it. Only a keychain
         * that can be locked reports it.
         */
        LOCKED,
        /** The keychain answered and refused, did not keep what was written to it, or cannot decrypt a value. */
        REFUSED
    }

    private final Kind kind;

    /**
     * Makes the exception.
     *
     * @param kind what kind of failure it is; never null
     * @param message what went wrong, without any value
     * @throws IllegalArgumentException when the kind is null
     */
    public KeychainException(Kind kind, String message) {
        super(message);
        if (kind == null) {
            throw new IllegalArgumentException("the kind must not be null");
        }
        this.kind = kind;
    }

    /**
     * Makes the exception, keeping the failure underneath.
     *
     * @param kind what kind of failure it is; never null
     * @param message what went wrong, without any value
     * @param cause the library's or the system's own failure
     * @throws IllegalArgumentException when the kind is null
     */
    public KeychainException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        if (kind == null) {
            throw new IllegalArgumentException("the kind must not be null");
        }
        this.kind = kind;
    }

    /**
     * What kind of failure it is.
     *
     * @return unavailable, no answer, locked or refused
     */
    public Kind kind() {
        return kind;
    }
}
