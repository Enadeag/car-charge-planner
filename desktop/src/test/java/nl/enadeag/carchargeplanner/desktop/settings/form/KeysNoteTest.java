package nl.enadeag.carchargeplanner.desktop.settings.form;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.secrets.KeyStorage;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class KeysNoteTest {

    private static final Messages ENGLISH = new Messages(Language.ENGLISH);
    private static final Path FILE = Path.of("keys.json");
    private static final String IN_KEYCHAIN = "API keys are kept in the system keychain, not in the settings files.";

    @Test
    void theNoteSaysWhereTheKeysAreKept() {
        assertThat(KeysNote.of(KeyStorage.KEYCHAIN, false, FILE, ENGLISH)).isEqualTo(IN_KEYCHAIN);
        assertThat(KeysNote.of(KeyStorage.FILE, false, FILE, ENGLISH))
                .isEqualTo("API keys are kept in keys.json, which only you can read.");
    }

    @Test
    void keysThatCouldNotBeReadAreSaidFirstWithoutTheEnginesWords() {
        assertThat(KeysNote.of(KeyStorage.KEYCHAIN, true, FILE, ENGLISH)).isEqualTo("Your saved API keys could not "
                + "be read. Unlock your keychain, or enter them again and save. " + IN_KEYCHAIN);
    }

    @Test
    void theProblemIsSaidInTheOwnersLanguage() {
        var dutch = new Messages(Language.DUTCH);

        assertThat(KeysNote.of(KeyStorage.FILE, true, FILE, dutch)).isEqualTo(dutch.text(TextKey.KEYS_PROBLEM) + " "
                + dutch.text(TextKey.KEYS_IN_FILE, "keys.json"));
    }
}
