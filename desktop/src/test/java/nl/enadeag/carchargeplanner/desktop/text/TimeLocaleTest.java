package nl.enadeag.carchargeplanner.desktop.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class TimeLocaleTest {

    private static final Locale FORMAT = Locale.of("fr", "FR");

    /** LC_ALL, LC_TIME and LANG, null for one that is not set, and the locale expected. */
    static Stream<Arguments> environments() {
        return Stream.of(
                Arguments.of("en_US.UTF-8", "nl_NL.UTF-8", "nl_NL.UTF-8", Locale.US),
                Arguments.of(null, "en_US.UTF-8", "nl_NL.UTF-8", Locale.US),
                Arguments.of(null, null, "en_US.UTF-8", Locale.US),
                Arguments.of("", "en_US.UTF-8", "nl_NL.UTF-8", Locale.US),
                Arguments.of(null, "nl_NL@euro", null, Locale.of("nl", "NL")),
                Arguments.of(null, "de_DE.ISO-8859-1", null, Locale.of("de", "DE")),
                Arguments.of(null, "C.UTF-8", "en_US.UTF-8", FORMAT),
                Arguments.of("C", "en_US.UTF-8", "en_US.UTF-8", FORMAT),
                Arguments.of(null, "POSIX", null, FORMAT),
                Arguments.of(null, null, null, FORMAT));
    }

    @ParameterizedTest
    @MethodSource("environments")
    void theFirstVariableSetGivesTheLocaleAndWithoutOneTheFormatLocale(String all, String time, String lang,
            Locale expected) {
        var environment = new HashMap<String, String>();
        environment.put("LC_ALL", all);
        environment.put("LC_TIME", time);
        environment.put("LANG", lang);
        environment.values().removeIf(value -> value == null);

        assertThat(TimeLocale.of(environment, FORMAT)).isEqualTo(expected);
    }
}
