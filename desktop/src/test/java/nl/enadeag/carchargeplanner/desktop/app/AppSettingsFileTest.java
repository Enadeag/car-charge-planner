package nl.enadeag.carchargeplanner.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import nl.enadeag.carchargeplanner.desktop.system.PosixFilePrivacy;
import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import nl.enadeag.carchargeplanner.engine.store.StoredJson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AppSettingsFileTest {

    private static final PrivateFiles FILES = new PrivateFiles(new PosixFilePrivacy());

    private static final Clock CLOCK = Clock.systemUTC();

    private static final AppSettings FOLLOWING = AppSettings.following();

    @TempDir
    Path folder;

    private AppSettingsFile file() {
        return new AppSettingsFile(folder.resolve("app.json"), FILES, CLOCK);
    }

    private AppSettings read(String content) throws IOException {
        Files.writeString(folder.resolve("app.json"), content);
        return file().read();
    }

    @Test
    void chosenSettingsAreKept() throws IOException {
        assertThat(read("{\"language\": \"nl\", \"mode\": \"window\"}"))
                .isEqualTo(new AppSettings(Optional.of(Language.DUTCH), DisplayMode.WINDOW, Appearance.SYSTEM));
    }

    @ParameterizedTest
    @ValueSource(strings = {"imperial", "metric"})
    void theUnitsAnOlderVersionWroteAreIgnoredAndDroppedOnTheNextSave(String units) throws IOException {
        var settings = read("{\"version\": 1, \"language\": \"nl\", \"units\": \"" + units
                + "\", \"mode\": \"window\"}");

        assertThat(settings)
                .isEqualTo(new AppSettings(Optional.of(Language.DUTCH), DisplayMode.WINDOW, Appearance.SYSTEM));
        file().write(settings);
        assertThat(StoredJson.parse(Files.readString(folder.resolve("app.json"))).has("units")).isFalse();
    }

    @Test
    void withoutAFileTheAppFollowsTheSystem() {
        assertThat(file().read()).isEqualTo(FOLLOWING);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"language\": \"system\"}", "{}", "{\"language\": \"tlh\"}", "not json",
        "{\"mode\": \"hologram\"}", "{\"appearance\": \"sepia\"}",
        "{\"appearance\": \"system\"}", "{\"version\": 2, \"language\": \"nl\"}"})
    void aFileThatChoosesNothingTheAppHasFollowsTheSystem(String content) throws IOException {
        assertThat(read(content)).isEqualTo(FOLLOWING);
    }

    @Test
    void oneUnknownValueLeavesTheOthersAsChosen() throws IOException {
        assertThat(read("{\"language\": \"tlh\", \"mode\": \"tray\"}"))
                .isEqualTo(new AppSettings(Optional.empty(), DisplayMode.TRAY, Appearance.SYSTEM));
    }

    @Test
    void anAppearanceChosenIsKept() throws IOException {
        assertThat(read("{\"appearance\": \"light\"}").appearance()).isEqualTo(Appearance.LIGHT);
    }

    @Test
    void writtenSettingsAreReadBack() throws IOException {
        var chosen = new AppSettings(Optional.of(Language.ENGLISH), DisplayMode.WINDOW, Appearance.DARK);
        var file = new AppSettingsFile(folder.resolve("new", "app.json"), FILES, CLOCK);

        file.write(chosen);

        assertThat(file.read()).isEqualTo(chosen);
    }

    @Test
    void followingTheSystemsLanguageIsReadBackAsSuch() throws IOException {
        file().write(new AppSettings(Optional.empty(), DisplayMode.TRAY, Appearance.SYSTEM));

        assertThat(new AppSettingsFile(folder.resolve("app.json"), FILES, CLOCK).read().language())
                .isEmpty();
    }

    @Test
    void aFileThatCannotBeWrittenIsLeftAsItWas() throws IOException {
        Files.writeString(folder.resolve("app.json"), "{\"language\": \"nl\"}");
        Files.createDirectory(folder.resolve("app.json.tmp"));

        assertThatThrownBy(() -> file().write(FOLLOWING)).isInstanceOf(IOException.class);
        assertThat(file().read().language()).contains(Language.DUTCH);
    }

    @Test
    void aDamagedFileIsSetAsideUnderTheTimeOfTheClockItWasGiven() throws IOException {
        Files.writeString(folder.resolve("app.json"), "{oops");
        var clock = Clock.fixed(Instant.parse("2026-10-17T14:30:00Z"), ZoneOffset.UTC);

        new AppSettingsFile(folder.resolve("app.json"), FILES, clock).write(FOLLOWING);

        assertThat(folder.resolve("app.json.damaged-20261017-143000")).hasContent("{oops");
    }

    @Test
    void aWrittenFileHasVersionOneAndAFileWithoutOneIsReadAsBefore() throws IOException {
        assertThat(read("{\"language\": \"nl\"}").language()).contains(Language.DUTCH);

        file().write(FOLLOWING);

        assertThat(StoredJson.parse(Files.readString(folder.resolve("app.json"))).path("version").intValue())
                .isEqualTo(1);
    }

    @Test
    void aFileOfANewerVersionIsNotWrittenOverWhenTheSettingsAreSaved() throws IOException {
        var newer = "{\"version\": 2, \"language\": \"nl\"}";
        Files.writeString(folder.resolve("app.json"), newer);

        assertThatThrownBy(() -> file().write(FOLLOWING)).isInstanceOf(IOException.class)
                .hasMessageContaining("written by a newer version of the app");

        assertThat(folder.resolve("app.json")).hasContent(newer);
        try (var kept = Files.list(folder)) {
            assertThat(kept).containsExactly(folder.resolve("app.json"));
        }
    }
}
