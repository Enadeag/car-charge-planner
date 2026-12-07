package nl.enadeag.carchargeplanner.engine.away;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.engine.store.FilePrivacy;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TripConversionTest {

    private static final PrivateFiles FILES = new PrivateFiles(FilePrivacy.NONE);
    private static final Instant NOW = Instant.parse("2026-07-03T06:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    /** One trip of each kind: an ordinary one, one with charging at the destination, one without this car, one over. */
    private static final String TRIPS = """
            {"version": 1, "trips": [
              {"departure": "2026-07-04T07:00:00Z", "return": "2026-07-04T18:00:00Z", "distanceKm": 250.4,
               "canChargeAtDestination": false},
              {"departure": "2026-07-05T07:00:00Z", "return": "2026-07-06T18:00:00Z", "distanceKm": 301,
               "canChargeAtDestination": true},
              {"departure": "2026-07-07T07:00:00Z", "return": "2026-07-07T18:00:00Z", "distanceKm": 120,
               "canChargeAtDestination": false, "notWithThisCar": true},
              {"departure": "2026-07-01T07:00:00Z", "return": "2026-07-02T18:00:00Z", "distanceKm": 80,
               "canChargeAtDestination": false}]}
            """;

    @TempDir
    Path folder;

    private AwayFile away() {
        return new AwayFile(folder.resolve("data").resolve("away.json"), FILES, CLOCK);
    }

    private TripConversion conversion() {
        return new TripConversion(folder, FILES, away(), CLOCK);
    }

    private static OneOffAwayPeriod period(String start, String end) {
        return new OneOffAwayPeriod(Instant.parse(start), Instant.parse(end));
    }

    @Test
    void eachTripAheadBecomesAnAwayPeriodWithItsDistanceAndTheTripsFilesGo() throws IOException {
        Files.writeString(folder.resolve("trips.json"), TRIPS);
        Files.writeString(folder.resolve("trip-notices.json"), "{}");

        assertThat(conversion().run()).isTrue();

        assertThat(away().periods()).containsExactly(
                period("2026-07-04T07:00:00Z", "2026-07-04T18:00:00Z").withDistance(251),
                period("2026-07-05T07:00:00Z", "2026-07-06T18:00:00Z").withDistance(151),
                period("2026-07-07T07:00:00Z", "2026-07-07T18:00:00Z"));
        assertThat(folder.resolve("trips.json")).doesNotExist();
        assertThat(folder.resolve("trip-notices.json")).doesNotExist();
    }

    @Test
    void theConversionRunsOnce() throws IOException {
        Files.writeString(folder.resolve("trips.json"), TRIPS);
        conversion().run();
        var periods = away().periods();
        var removed = period("2026-07-04T07:00:00Z", "2026-07-04T18:00:00Z").withDistance(251);
        away().remove(removed);

        assertThat(conversion().run()).isTrue();

        assertThat(away().periods()).hasSize(periods.size() - 1).doesNotContain(removed);
    }

    @Test
    void whenTheAwayFileCannotBeWrittenTheTripsAreKept() throws IOException {
        Files.writeString(folder.resolve("trips.json"), TRIPS);
        Files.writeString(folder.resolve("data"), "a file where the folder should be");

        assertThat(conversion().run()).isFalse();

        assertThat(folder.resolve("trips.json")).hasContent(TRIPS);
    }

    @Test
    void aTripsFileThatCouldNotBeRemovedIsNotConvertedAgain() throws IOException {
        Files.createDirectories(folder.resolve("data"));
        Files.writeString(folder.resolve("data").resolve("away.json"), "{\"periods\": [], \"tripsConverted\": true}");
        Files.writeString(folder.resolve("trips.json"), TRIPS);

        assertThat(conversion().run()).isTrue();

        assertThat(away().periods()).isEmpty();
        assertThat(folder.resolve("trips.json")).doesNotExist();
    }

    @Test
    void theAwayFileKeepsThatTheTripsWereConvertedThroughLaterChanges() throws IOException {
        Files.writeString(folder.resolve("trips.json"), TRIPS);
        conversion().run();

        away().remove(away().periods().get(0));
        away().add(period("2026-07-10T07:00:00Z", "2026-07-10T18:00:00Z"), NOW);

        assertThat(away().tripsConverted()).isTrue();
    }

    @Test
    void aDamagedTripIsLeftOutAfterACopyOfTheTripsFileIsKept() throws IOException {
        var trips = TRIPS.replace("\"distanceKm\": 80,", "\"distanceKm\": 40001,");
        Files.writeString(folder.resolve("trips.json"), trips.replace("2026-07-01T07", "2026-07-08T07")
                .replace("2026-07-02T18", "2026-07-08T18"));

        assertThat(conversion().run()).isTrue();

        assertThat(away().periods()).hasSize(3);
        try (var files = Files.list(folder)) {
            assertThat(files.map(file -> file.getFileName().toString()).toList())
                    .anySatisfy(name -> assertThat(name).startsWith("trips.json.damaged-"));
        }
    }
}
