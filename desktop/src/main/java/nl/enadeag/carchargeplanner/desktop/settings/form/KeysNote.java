package nl.enadeag.carchargeplanner.desktop.settings.form;

import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.secrets.KeyStorage;
import java.nio.file.Path;

/** What the forecast page says about where the API keys are kept, and whether they could be read. */
public final class KeysNote {

    private KeysNote() {
    }

    /**
     * The note, in the owner's language: the engine's own words about a problem are English, for the log.
     *
     * @param storage where the keys are kept now
     * @param unreadable true when the stored keys could not be read
     * @param keysFile the file the keys are kept in when there is no usable keychain
     * @param messages the texts, in the owner's language
     * @return where the keys are kept, after the problem when they could not be read
     */
    public static String of(KeyStorage storage, boolean unreadable, Path keysFile, Messages messages) {
        var where = switch (storage) {
            case KEYCHAIN -> messages.text(TextKey.KEYS_IN_KEYCHAIN);
            case FILE -> messages.text(TextKey.KEYS_IN_FILE, keysFile.toString());
        };
        return unreadable ? messages.text(TextKey.KEYS_PROBLEM) + " " + where : where;
    }
}
