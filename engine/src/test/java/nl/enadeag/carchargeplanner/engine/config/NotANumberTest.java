package nl.enadeag.carchargeplanner.engine.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import nl.enadeag.carchargeplanner.engine.store.FilePrivacy;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NotANumberTest {

    private static final Path EXAMPLE = Path.of("docs", "example-engine.json");

    @TempDir
    Path folder;

    @ParameterizedTest
    @ValueSource(strings = {"NaN", "Infinity", "-Infinity"})
    void aSettingsFileWithAValueThatIsNotANumberIsRefusedWhenRead(String value) throws IOException {
        var example = Files.readString(EXAMPLE);
        assertThat(example).contains("\"volts\": 230");
        var file = Files.writeString(folder.resolve("engine.json"),
                example.replace("\"volts\": 230", "\"volts\": \"" + value + "\""));

        assertThatThrownBy(() -> new ConfigFile(file, new PrivateFiles(FilePrivacy.NONE), Clock.systemUTC()).read())
                .isInstanceOf(ConfigProblem.class).hasMessageContaining("system.charger.volts: must be a number");
    }
}
