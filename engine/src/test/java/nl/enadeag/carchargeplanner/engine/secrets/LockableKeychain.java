package nl.enadeag.carchargeplanner.engine.secrets;

import java.util.Optional;

/** A keychain in memory that can be locked, as a desktop keychain can; only the owner unlocks it. */
public class LockableKeychain extends MemoryKeychain {

    /** While true, every read, write and delete fails as locked. */
    public volatile boolean locked;

    @Override
    public Optional<String> read(String name) throws KeychainException {
        requireUnlocked();
        return super.read(name);
    }

    @Override
    public void write(String name, String value) throws KeychainException {
        requireUnlocked();
        super.write(name, value);
    }

    @Override
    public void delete(String name) throws KeychainException {
        requireUnlocked();
        super.delete(name);
    }

    private void requireUnlocked() throws KeychainException {
        if (locked) {
            throw new KeychainException(KeychainException.Kind.LOCKED, "the keychain is locked");
        }
    }
}
