package nl.enadeag.carchargeplanner;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * The licence files the packaging scripts put in the packages: one for every runtime library. The app's own modules
 * ({@code nl.enadeag:*}) are under the app's licence, so they need no file of their own.
 */
class PackagingTest {

    private static final Path LEGAL = Path.of("src", "packaging", "legal");
    private static final Pattern RESOLVED = Pattern.compile("^\\s+([^:\\s]+:[^:\\s]+):", Pattern.MULTILINE);
    private static final String OWN_GROUP = "nl.enadeag:";
    private static final Pattern NAMED = Pattern.compile("^Artifact: (\\S+)$", Pattern.MULTILINE);

    @Test
    void theLegalFilesNameExactlyTheRuntimeLibraries() throws IOException {
        // written by dependency:list in the build (desktop/pom.xml, list-runtime-libraries) before the tests run
        var runtime = groups(Files.readString(Path.of("desktop", "target", "runtime-libraries.txt")), RESOLVED).stream()
                .filter(library -> !library.startsWith(OWN_GROUP)).collect(Collectors.toSet());
        var named = new HashSet<String>();
        try (var files = Files.newDirectoryStream(LEGAL)) {
            for (var file : files) {
                named.addAll(groups(Files.readString(file), NAMED));
            }
        }

        assertThat(named).as("the libraries named by an 'Artifact:' line in %s", LEGAL)
                .containsExactlyInAnyOrderElementsOf(runtime);
    }

    private static Set<String> groups(String text, Pattern pattern) {
        return pattern.matcher(text).results().map(match -> match.group(1)).collect(Collectors.toSet());
    }
}
