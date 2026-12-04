package nl.enadeag.carchargeplanner.desktop.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import org.junit.jupiter.api.Test;

class UnsavedChangeTest {

    private static final Messages ENGLISH = new Messages(Language.ENGLISH);

    @Test
    void aFailureThatIsNotAboutAFileShowsOnlyItsKindNeverItsMessage() {
        var change = new UnsavedChange(UnsavedChange.Kind.TRIP, new IllegalStateException("secret"));

        assertThat(change.reason(ENGLISH)).contains("IllegalStateException").doesNotContain("secret");
    }

    @Test
    void aFileFailureWithoutAMessageShowsNull() {
        var change = new UnsavedChange(UnsavedChange.Kind.TRIP, new UncheckedIOException(new IOException()));

        assertThat(change.reason(ENGLISH)).isEqualTo("null");
    }

    @Test
    void eachKindHasItsOwnSentence() {
        var expected = Map.of(
                UnsavedChange.Kind.BATTERY_LEVEL, "Not saved: the battery level could not be written.",
                UnsavedChange.Kind.AWAY_PERIOD, "Not saved: the away time could not be written.",
                UnsavedChange.Kind.AWAY_PERIOD_REMOVAL, "Not removed: the away time could not be written.",
                UnsavedChange.Kind.TRIP, "Not saved: the trip could not be written.",
                UnsavedChange.Kind.TRIP_REMOVAL, "Not removed: the trip could not be written.");

        for (var kind : UnsavedChange.Kind.values()) {
            assertThat(ENGLISH.text(kind.sentence())).isEqualTo(expected.get(kind));
        }
    }
}
