package nl.enadeag.carchargeplanner.engine.secrets;

import java.util.Optional;

/**
 * The system's keychain (the Secret Service on Linux, the Credential Manager on Windows, on Android a store encrypted
 * with a key from the Android Keystore), holding one text per name. The engine reaches it only through this interface;
 * each system's client lives on the platform's side, so the engine needs no system's API (ADR 0010). A client may keep
 * a connection open between calls; whoever made it closes it when the app ends.
 *
 * <p>What every store guarantees, which {@code KeychainContractTest} in the engine's tests checks:
 * <ul>
 *   <li><b>Exactly what was written.</b> A read gives every text exactly as it was written: any Unicode, quotes,
 *       backslashes, line ends of any kind, an empty text (read back as empty text, not as no entry) and a long one;
 *       there is no hard size limit, and a store takes at least 2 KB of UTF-8 per value. A write replaces the value
 *       under that name; a name never written, or deleted, reads as no entry.</li>
 *   <li><b>The engine's names.</b> A name is made of {@code a-z}, {@code 0-9}, {@code /}, {@code _} and {@code -},
 *       such as {@code forecast/open-meteo/api_key}. The entry {@code index}, which lists the others, is kept like any
 *       other entry; a store cannot be asked for its names.</li>
 *   <li><b>Failures are a {@link KeychainException}, never a runtime exception.</b> Its kind says what went wrong.
 *       {@link KeychainException.Kind#UNAVAILABLE UNAVAILABLE}: there is no store to use, such as no keychain on the
 *       system. {@link KeychainException.Kind#NO_ANSWER NO_ANSWER}: the store is there but did not answer in time, or
 *       the call was given up on. {@link KeychainException.Kind#LOCKED LOCKED}: only a store that can
 *       be locked, while it is; the owner unlocks it outside the app. {@link KeychainException.Kind#REFUSED REFUSED}:
 *       the store answered and failed, such as a value it cannot decrypt or one it did not keep. What the engine does
 *       with each kind is in {@link ApiKeys}. A store used without the file as fallback ({@link KeyFallback#NONE})
 *       gives {@code REFUSED} only for what is lost for good, and {@code UNAVAILABLE} for a failure that may pass. A
 *       null name or value is the caller's mistake, not a failure of the store.</li>
 *   <li><b>Threads.</b> A store is safe to use from several threads at once; of writes to one name at the same time,
 *       one value is kept whole, never a mix of them. A call may block for a while (on Linux up to about 5 seconds
 *       for a call), so it is never made on the user interface's thread.
 *       On a thread that is interrupted, a call either works or ends with a {@code KeychainException}, and the thread
 *       stays interrupted.</li>
 *   <li><b>Closing.</b> {@link #close()} may be called more than once. A call after it works as before: the store
 *       opens again what it needs, which a later close lets go of again.</li>
 * </ul>
 */
public interface Keychain extends AutoCloseable {

    /**
     * Reads one entry.
     *
     * @param name the entry's name, such as "forecast/open-meteo/api_key"; never null
     * @return its value, or empty when there is no such entry
     * @throws KeychainException when there is no keychain, it is locked, or it failed
     */
    Optional<String> read(String name) throws KeychainException;

    /**
     * Stores one entry, replacing the value when the name is there already.
     *
     * @param name the entry's name, which the app keeps unique, such as "forecast/open-meteo/api_key"; never null
     * @param value the text to keep, which may be empty; never null, and it never appears in a message
     * @throws KeychainException when there is no keychain, it is locked, or it refused
     */
    void write(String name, String value) throws KeychainException;

    /**
     * Removes one entry; nothing happens when the name is not there.
     *
     * @param name the name the entry was written under; never null
     * @throws KeychainException when there is no keychain, it is locked, or it failed
     */
    void delete(String name) throws KeychainException;

    /**
     * Lets go of what the client keeps between calls, such as a connection; most keep nothing. Never throws, and may
     * be called again; a later call opens again what it needs.
     */
    @Override
    default void close() {
        // nothing is kept between calls
    }
}
