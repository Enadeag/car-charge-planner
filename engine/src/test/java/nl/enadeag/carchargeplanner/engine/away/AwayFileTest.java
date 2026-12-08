package nl.enadeag.carchargeplanner.engine.away;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import nl.enadeag.carchargeplanner.engine.store.FilePrivacy;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import nl.enadeag.carchargeplanner.engine.store.StoredJson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AwayFileTest {

    private static final PrivateFiles FILES = new PrivateFiles(FilePrivacy.NONE);

    private static final ZoneId TZ = ZoneId.of("Europe/Amsterdam");
    private static final LocalDate DAY = LocalDate.of(2026, 7, 3);
    private static final Instant NOW = DAY.atTime(7, 0).atZone(TZ).toInstant();
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    /** Enough changes from each of two threads that, without one change at a time, some overlap. */
    private static final int PERIODS_PER_THREAD = 40;

    @TempDir
    Path folder;

    private AwayFile file() {
        return new AwayFile(folder.resolve("data").resolve("away.json"), FILES, CLOCK);
    }

    @Test
    void periodsAreKeptInOrderOfTheirStartAndEachOnce() throws IOException {
        var later = OneOffAwayPeriod.allDay(LocalDate.of(2026, 7, 5), TZ);
        var sooner = OneOffAwayPeriod.on(LocalDate.of(2026, 7, 4), LocalTime.of(10, 0), LocalTime.of(16, 0), TZ);
        file().add(later, NOW, Optional.empty());
        file().add(sooner, NOW, Optional.empty());
        file().add(sooner, NOW, Optional.empty());

        assertThat(file().periods()).containsExactly(sooner, later);
    }

    @Test
    void periodsAddedFromTwoThreadsAtOnceAreAllKept() throws Exception {
        var shared = file();
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var mornings = pool.submit(adding(shared, start, LocalTime.of(8, 0)));
            var afternoons = pool.submit(adding(shared, start, LocalTime.of(14, 0)));
            start.countDown();
            mornings.get(30, TimeUnit.SECONDS);
            afternoons.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertThat(file().periods()).hasSize(2 * PERIODS_PER_THREAD);
    }

    /** Adds two-hour periods from one time of day, one per day, once the start is given. */
    private static Callable<Void> adding(AwayFile shared, CountDownLatch start, LocalTime from) {
        return () -> {
            start.await();
            for (int day = 1; day <= PERIODS_PER_THREAD; day++) {
                shared.add(OneOffAwayPeriod.on(DAY.plusDays(day), from, from.plusHours(2), TZ), NOW,
                        Optional.empty());
            }
            return null;
        };
    }

    @Test
    void periodsRemovedFromTwoThreadsAtOnceAreAllGone() throws Exception {
        var shared = file();
        var mornings = new ArrayList<OneOffAwayPeriod>();
        var afternoons = new ArrayList<OneOffAwayPeriod>();
        for (int day = 1; day <= PERIODS_PER_THREAD; day++) {
            mornings.add(OneOffAwayPeriod.on(DAY.plusDays(day), LocalTime.of(8, 0), LocalTime.of(10, 0), TZ));
            afternoons.add(OneOffAwayPeriod.on(DAY.plusDays(day), LocalTime.of(14, 0), LocalTime.of(16, 0), TZ));
        }
        for (var period : mornings) {
            shared.add(period, NOW, Optional.empty());
        }
        for (var period : afternoons) {
            shared.add(period, NOW, Optional.empty());
        }

        atOnce(removing(shared, mornings), removing(shared, afternoons));

        assertThat(file().periods()).isEmpty();
    }

    /** Removes the periods one by one. */
    private static Callable<Void> removing(AwayFile shared, List<OneOffAwayPeriod> periods) {
        return () -> {
            for (var period : periods) {
                shared.remove(period);
            }
            return null;
        };
    }

    /** Runs both from a thread of its own, starting them at once, and waits until both are done. */
    private static void atOnce(Callable<Void> one, Callable<Void> other) throws Exception {
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> {
                start.await();
                return one.call();
            });
            var second = pool.submit(() -> {
                start.await();
                return other.call();
            });
            start.countDown();
            first.get(30, TimeUnit.SECONDS);
            second.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aRemovedPeriodIsGone() throws IOException {
        var period = OneOffAwayPeriod.allDay(LocalDate.of(2026, 7, 4), TZ);
        file().add(period, NOW, Optional.empty());

        assertThat(file().remove(period)).isEmpty();
        assertThat(file().periods()).isEmpty();
    }

    @Test
    void periodsThatEndedMoreThanADayAgoAreDroppedWhenOneIsAdded() throws IOException {
        var old = OneOffAwayPeriod.allDay(LocalDate.of(2026, 6, 20), TZ);
        file().add(old, LocalDate.of(2026, 6, 19).atTime(7, 0).atZone(TZ).toInstant(), Optional.empty());
        var yesterday = OneOffAwayPeriod.on(DAY.minusDays(1), LocalTime.of(9, 0), LocalTime.of(17, 0), TZ);
        file().add(yesterday, NOW, Optional.empty());
        var next = OneOffAwayPeriod.allDay(LocalDate.of(2026, 7, 4), TZ);

        assertThat(file().add(next, NOW, Optional.empty())).containsExactly(yesterday, next);
    }

    @Test
    void aDriveThatLeftAfterTheEnteredLevelIsKeptUntilALevelIsEnteredAfterIt() throws IOException {
        // the plan takes the drive off a level entered before it, so it must stay until a later level holds it (#624)
        var drive = OneOffAwayPeriod.on(DAY.minusDays(3), LocalTime.of(9, 0), LocalTime.of(17, 0), TZ)
                .withDistance(400);
        var dayOff = OneOffAwayPeriod.on(DAY.minusDays(3), LocalTime.of(18, 0), LocalTime.of(20, 0), TZ);
        file().add(drive, NOW.minus(Duration.ofDays(4)), Optional.empty());
        file().add(dayOff, NOW.minus(Duration.ofDays(4)), Optional.empty());
        var next = OneOffAwayPeriod.allDay(DAY.plusDays(1), TZ);
        var enteredBefore = Optional.of(drive.start().minus(Duration.ofDays(1)));

        assertThat(file().add(next, NOW, enteredBefore)).containsExactly(drive, next);
        assertThat(file().add(next, NOW, Optional.of(drive.end()))).containsExactly(next);
    }

    @Test
    void aMissingOrDamagedFileHoldsNoPeriods() throws IOException {
        assertThat(file().periods()).isEmpty();
        var damaged = Files.writeString(folder.resolve("damaged.json"), "{oops");
        assertThat(new AwayFile(damaged, FILES, CLOCK).periods()).isEmpty();
    }

    @Test
    void aDamagedEntryIsLeftOutAndTheRestKept() throws IOException {
        var path = Files.writeString(folder.resolve("away.json"), """
                {"periods": [{"start": 1}, "junk",
                  {"start": "2026-07-04T08:00:00Z", "end": "2026-07-04T06:00:00Z"},
                  {"start": "2026-07-04T06:00:00Z", "end": "2026-07-04T08:00:00Z"}]}
                """);
        assertThat(new AwayFile(path, FILES, CLOCK).periods()).containsExactly(
                new OneOffAwayPeriod(Instant.parse("2026-07-04T06:00:00Z"), Instant.parse("2026-07-04T08:00:00Z")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\"start\": \"1969-12-31T23:59:59.999999999Z\", \"end\": \"1970-01-01T08:00:00Z\"",
        "\"start\": \"9999-12-31T06:00:00Z\", \"end\": \"+10000-01-01T00:00:00Z\""})
    void aPeriodOutsideTheRangeOfMomentsIsDamagedAndLeftOutAtTheNextChange(String entry) throws IOException {
        var path = Files.writeString(folder.resolve("away.json"), "{\"periods\": [{" + entry + "},"
                + " {\"start\": \"2026-07-04T06:00:00Z\", \"end\": \"2026-07-04T08:00:00Z\"}]}");
        var kept = new OneOffAwayPeriod(Instant.parse("2026-07-04T06:00:00Z"), Instant.parse("2026-07-04T08:00:00Z"));
        assertThat(new AwayFile(path, FILES, CLOCK).periods()).containsExactly(kept);

        var added = OneOffAwayPeriod.allDay(DAY, TZ);
        assertThat(new AwayFile(path, FILES, CLOCK).add(added, NOW, Optional.empty())).containsExactly(added, kept);
        assertThat(Files.readString(path)).doesNotContain(entry.substring(10, 20));
    }

    @Test
    void aChangeKeepsACopyOfAFileWithADamagedRowBeforeItDropsTheRow() throws IOException {
        var content = """
                {"periods": [{"start": "2026-07-04T06:00:00Z", "end": "2026-07-04T08:00:00Z", "distanceKm": 20001},
                  {"start": "2026-07-04T06:00:00Z", "end": "2026-07-04T08:00:00Z"}]}
                """;
        var path = Files.writeString(folder.resolve("away.json"), content);
        var kept = new OneOffAwayPeriod(Instant.parse("2026-07-04T06:00:00Z"), Instant.parse("2026-07-04T08:00:00Z"));
        var file = new AwayFile(path, FILES, CLOCK);
        assertThat(file.periods()).containsExactly(kept);

        var added = OneOffAwayPeriod.allDay(DAY, TZ);
        file.add(added, NOW, Optional.empty());
        file.remove(added);

        assertThat(file.periods()).containsExactly(kept);
        assertThat(Files.readString(path)).doesNotContain("20001");
        try (var files = Files.list(folder)) {
            assertThat(files.filter(other -> !other.equals(path)).toList())
                    .singleElement()
                    .satisfies(copy -> assertThat(copy.getFileName().toString()).startsWith("away.json.damaged-"))
                    .satisfies(copy -> assertThat(copy).hasContent(content));
        }
    }

    @Test
    void aDistanceIsKeptWithItsPeriodAndAPeriodWithoutOneHasNone() throws IOException {
        var drive = OneOffAwayPeriod.allDay(LocalDate.of(2026, 7, 4), TZ).withDistance(320);
        var away = OneOffAwayPeriod.allDay(LocalDate.of(2026, 7, 5), TZ);

        file().add(drive, NOW, Optional.empty());
        file().add(away, NOW, Optional.empty());

        assertThat(file().periods()).containsExactly(drive, away);
        assertThat(file().periods().get(1).distanceKm()).isEmpty();
    }

    @Test
    void periodsOnTheEdgesOfTheRangeOfMomentsAreKept() throws IOException {
        var path = Files.writeString(folder.resolve("away.json"), """
                {"periods": [{"start": "1970-01-01T00:00:00Z", "end": "1970-01-01T08:00:00Z"},
                  {"start": "9999-12-31T06:00:00Z", "end": "9999-12-31T23:59:59.999999999Z"}]}
                """);

        assertThat(new AwayFile(path, FILES, CLOCK).periods()).containsExactly(
                new OneOffAwayPeriod(Instant.parse("1970-01-01T00:00:00Z"), Instant.parse("1970-01-01T08:00:00Z")),
                new OneOffAwayPeriod(Instant.parse("9999-12-31T06:00:00Z"),
                        Instant.parse("9999-12-31T23:59:59.999999999Z")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1969-12-31T23:59:59.999999999Z | 1970-01-01T08:00:00Z",
        "9999-12-31T06:00:00Z | +10000-01-01T00:00:00Z"})
    void aPeriodOutsideTheRangeOfMomentsIsNotAdded(String entered) throws IOException {
        var path = folder.resolve("away.json");
        new AwayFile(path, FILES, CLOCK).add(OneOffAwayPeriod.allDay(DAY, TZ), NOW, Optional.empty());
        var before = Files.readString(path);
        var ends = entered.split(" \\| ");
        var period = new OneOffAwayPeriod(Instant.parse(ends[0]), Instant.parse(ends[1]));

        assertThatThrownBy(() -> new AwayFile(path, FILES, CLOCK).add(period, NOW, Optional.empty()))
                .isInstanceOf(IOException.class).message().doesNotContain(period.start().toString());
        assertThat(Files.readString(path)).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1969-12-31T23:59:59.999999999Z | 1970-01-01T08:00:00Z",
        "9999-12-31T06:00:00Z | +10000-01-01T08:00:00Z"})
    void theMessageOfAPeriodThatIsNotAddedLeavesTheOwnersTimesOut(String entered) throws IOException {
        var path = folder.resolve("away.json");
        var ends = entered.split(" \\| ");
        var period = new OneOffAwayPeriod(Instant.parse(ends[0]), Instant.parse(ends[1]));

        assertThatThrownBy(() -> new AwayFile(path, FILES, CLOCK).add(period, NOW, Optional.empty()))
                .isInstanceOf(IOException.class).message()
                .doesNotContain(period.start().toString()).doesNotContain(period.end().toString());
    }

    @Test
    void periodsOnTheEdgesOfTheRangeOfMomentsAreAdded() throws IOException {
        var now = Instant.parse("1970-01-01T01:00:00Z");
        var first = new OneOffAwayPeriod(Instant.parse("1970-01-01T00:00:00Z"), Instant.parse("1970-01-01T08:00:00Z"));
        var last = new OneOffAwayPeriod(Instant.parse("9999-12-31T06:00:00Z"),
                Instant.parse("9999-12-31T23:59:59.999999999Z"));

        assertThat(file().add(first, now, Optional.empty())).containsExactly(first);
        assertThat(file().add(last, now, Optional.empty())).containsExactly(first, last);
        assertThat(file().periods()).containsExactly(first, last);
    }

    @Test
    void aPeriodThatCannotBeSavedIsReported() throws IOException {
        Files.writeString(folder.resolve("data"), "a file where the folder should be");
        var period = OneOffAwayPeriod.allDay(DAY, TZ);

        assertThatThrownBy(() -> file().add(period, NOW, Optional.empty())).isInstanceOf(IOException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{oops", "{\"version\": 2, \"periods\": []}"})
    void aFileThatCannotBeReadWholeIsNeverOverwritten(String content) throws IOException {
        var path = Files.writeString(folder.resolve("away.json"), content);
        var period = OneOffAwayPeriod.allDay(DAY, TZ);

        assertThatThrownBy(() -> new AwayFile(path, FILES, CLOCK).add(period, NOW, Optional.empty()))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("left as it is");
        assertThatThrownBy(() -> new AwayFile(path, FILES, CLOCK).remove(period)).isInstanceOf(IOException.class);
        assertThat(path).hasContent(content);
    }

    @Test
    void aFileWithoutAVersionIsReadAndAWrittenOneHasVersionOne() throws IOException {
        var path = Files.writeString(folder.resolve("away.json"),
                "{\"periods\": [{\"start\": \"2026-07-04T06:00:00Z\", \"end\": \"2026-07-04T08:00:00Z\"}]}");
        var stored = new OneOffAwayPeriod(Instant.parse("2026-07-04T06:00:00Z"), Instant.parse("2026-07-04T08:00:00Z"));
        assertThat(new AwayFile(path, FILES, CLOCK).periods()).containsExactly(stored);

        var added = OneOffAwayPeriod.allDay(LocalDate.of(2026, 7, 5), TZ);
        new AwayFile(path, FILES, CLOCK).add(added, NOW, Optional.empty());

        assertThat(StoredJson.parse(Files.readString(path)).path("version").intValue()).isEqualTo(1);
        assertThat(new AwayFile(path, FILES, CLOCK).periods()).containsExactly(stored, added);
    }

    @Test
    void addingGivesThePeriodsInOrderOfTheirStart() throws IOException {
        var later = OneOffAwayPeriod.allDay(LocalDate.of(2026, 7, 5), TZ);
        var sooner = OneOffAwayPeriod.allDay(LocalDate.of(2026, 7, 4), TZ);
        file().add(later, NOW, Optional.empty());

        assertThat(file().add(sooner, NOW, Optional.empty())).containsExactly(sooner, later);
    }

    @Test
    void periodsWrittenOutOfOrderAreReadInOrderOfTheirStart() throws IOException {
        var path = Files.writeString(folder.resolve("away.json"), """
                {"periods": [{"start": "2026-07-05T06:00:00Z", "end": "2026-07-05T08:00:00Z"},
                  {"start": "2026-07-04T06:00:00Z", "end": "2026-07-04T08:00:00Z"}]}
                """);

        assertThat(new AwayFile(path, FILES, CLOCK).periods()).containsExactly(
                new OneOffAwayPeriod(Instant.parse("2026-07-04T06:00:00Z"), Instant.parse("2026-07-04T08:00:00Z")),
                new OneOffAwayPeriod(Instant.parse("2026-07-05T06:00:00Z"), Instant.parse("2026-07-05T08:00:00Z")));
    }

    @Test
    void removingGivesThePeriodsThatAreLeftAndAnUnknownOneChangesNothing() throws IOException {
        var first = OneOffAwayPeriod.allDay(LocalDate.of(2026, 7, 4), TZ);
        var second = OneOffAwayPeriod.allDay(LocalDate.of(2026, 7, 5), TZ);
        file().add(first, NOW, Optional.empty());
        file().add(second, NOW, Optional.empty());

        assertThat(file().remove(first)).containsExactly(second);
        assertThat(file().remove(first)).containsExactly(second);
        assertThat(file().periods()).containsExactly(second);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0})
    void aPeriodIsKeptUntilItEndedADayAgo(long secondsLater) throws IOException {
        var period = OneOffAwayPeriod.on(DAY.minusDays(1), LocalTime.of(9, 0), LocalTime.of(17, 0), TZ);
        file().add(period, NOW, Optional.empty());
        var now = period.end().plus(AwayFile.KEEP_AFTER_END).plusSeconds(secondsLater);
        var next = OneOffAwayPeriod.allDay(DAY.plusDays(1), TZ);

        assertThat(file().add(next, now, Optional.empty()))
                .isEqualTo(secondsLater < 0 ? List.of(period, next) : List.of(next));
    }
}
