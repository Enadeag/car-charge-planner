package nl.enadeag.carchargeplanner;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/** The Android build's Gradle wrapper downloads Gradle only from Gradle, and checks what it got (#577). */
class AndroidGradleWrapperTest {

    @Test
    void theWrapperDownloadsGradleFromGradleWithARecordedChecksumIntoGradlesHome() throws IOException {
        var wrapper = new Properties();
        try (var in = Files.newInputStream(Path.of("android", "gradle", "wrapper", "gradle-wrapper.properties"))) {
            wrapper.load(in);
        }
        assertThat(wrapper.getProperty("distributionUrl"))
                .matches("https://services[.]gradle[.]org/distributions/gradle-[0-9.]+-bin[.]zip");
        assertThat(wrapper.getProperty("distributionSha256Sum")).matches("[0-9a-f]{64}");
        assertThat(wrapper.getProperty("distributionBase")).isEqualTo("GRADLE_USER_HOME");
        assertThat(wrapper.getProperty("zipStoreBase")).isEqualTo("GRADLE_USER_HOME");
        assertThat(wrapper.getProperty("distributionPath")).isEqualTo("wrapper/dists");
        assertThat(wrapper.getProperty("zipStorePath")).isEqualTo("wrapper/dists");
    }
}
