package nl.enadeag.carchargeplanner.start;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.LogCapture;
import nl.enadeag.carchargeplanner.desktop.app.Background;
import nl.enadeag.carchargeplanner.desktop.dashboard.UnsavedChange;
import nl.enadeag.carchargeplanner.desktop.system.PosixFilePrivacy;
import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.engine.Engine;
import nl.enadeag.carchargeplanner.engine.away.AwayFile;
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.battery.BatteryFile;
import nl.enadeag.carchargeplanner.engine.battery.BatteryReading;
import nl.enadeag.carchargeplanner.engine.config.ConfigFile;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastCache;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastService;
import nl.enadeag.carchargeplanner.engine.forecast.Providers;
import nl.enadeag.carchargeplanner.engine.notify.AnnouncedWindows;
import nl.enadeag.carchargeplanner.engine.notify.Announcer;
import nl.enadeag.carchargeplanner.engine.notify.ToldTrips;
import nl.enadeag.carchargeplanner.engine.secrets.ApiKeys;
import nl.enadeag.carchargeplanner.engine.secrets.KeyFallback;
import nl.enadeag.carchargeplanner.engine.secrets.NoKeychain;
import nl.enadeag.carchargeplanner.engine.secrets.SecretsFile;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import nl.enadeag.carchargeplanner.engine.trip.Trip;
import nl.enadeag.carchargeplanner.engine.trip.TripFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DashboardChangesTest {

    private static final PrivateFiles FILES = new PrivateFiles(new PosixFilePrivacy());

    private static final Instant NOW = Instant.parse("2026-07-03T06:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final OneOffAwayPeriod AWAY = new OneOffAwayPeriod(NOW.plus(Duration.ofHours(2)), NOW.plus(Duration.ofHours(12)));

    @TempDir
    Path folder;

    /** The saving thread, run by hand: what it was handed, in order. */
    private final List<Runnable> handedOn = new ArrayList<>();
    private final List<UnsavedChange> unsaved = new ArrayList<>();
    private DashboardChanges changes;

    @BeforeEach
    void makeTheEngine() {
        var providers = new Providers(List.of());
        var apiKeys = new ApiKeys(new NoKeychain(), new SecretsFile(folder.resolve("secrets.json"), FILES, CLOCK),
                KeyFallback.PRIVATE_FILE, Clock.systemUTC());
        var engine = new Engine(new ConfigFile(folder.resolve("engine.json"), FILES, CLOCK),
                new ForecastService(providers, new ForecastCache(folder.resolve("cache"), FILES, CLOCK), apiKeys),
                providers,
                apiKeys,
                new AwayFile(folder.resolve("away.json"), FILES, CLOCK),
                new TripFile(folder.resolve("trips.json"), FILES, CLOCK),
                new BatteryFile(folder.resolve("battery.json"), FILES, CLOCK), CLOCK,
                new Announcer(new AnnouncedWindows(folder.resolve("announced.json"), FILES, CLOCK),
                        new ToldTrips(folder.resolve("trip-notices.json"), FILES, CLOCK), _ -> { }));
        changes = new DashboardChanges(engine, new Background(handedOn::add, Runnable::run), unsaved::add);
    }

    private void runTheSavingThread() {
        handedOn.forEach(Runnable::run);
        handedOn.clear();
    }

    @Test
    void theChangesAreSavedOnTheSavingThreadInTheOrderTheyWereMade() {
        changes.setBatteryLevel(new Percent(60));
        changes.addAwayPeriod(AWAY);
        changes.setBatteryLevel(new Percent(72));
        changes.removeAwayPeriod(AWAY);
        assertThat(Files.exists(folder.resolve("battery.json"))).isFalse();

        runTheSavingThread();

        assertThat(new BatteryFile(folder.resolve("battery.json"), FILES, CLOCK).reading().map(BatteryReading::level))
                .contains(new Percent(72));
        assertThat(Files.exists(folder.resolve("away.json"))).isTrue();
        assertThat(new AwayFile(folder.resolve("away.json"), FILES, CLOCK).periods()).isEmpty();
        assertThat(unsaved).isEmpty();
    }

    @Test
    void tripsAreAddedChangedAndRemovedOnTheSavingThreadInOrder() {
        var trip = new Trip(NOW.plus(Duration.ofHours(2)), NOW.plus(Duration.ofHours(12)), 300, false);
        var changed = new Trip(trip.departure(), trip.returnTime(), 300, true, true);
        var other = new Trip(NOW.plus(Duration.ofDays(1)), NOW.plus(Duration.ofDays(2)), 80, false);
        changes.addTrip(trip);
        changes.addTrip(other);
        changes.changeTrip(trip, changed);
        changes.removeTrip(other);
        assertThat(Files.exists(folder.resolve("trips.json"))).isFalse();

        runTheSavingThread();

        assertThat(new TripFile(folder.resolve("trips.json"), FILES, CLOCK).trips(NOW)).containsExactly(changed);
        assertThat(unsaved).isEmpty();
    }

    @Test
    void aChangeThatCannotBeSavedDoesNotStopTheNextOne() throws Exception {
        Files.createDirectory(folder.resolve("battery.json"));

        try (var log = LogCapture.of(Background.class)) {
            changes.setBatteryLevel(new Percent(72));
            changes.addAwayPeriod(AWAY);
            runTheSavingThread();

            assertThat(log.lines()).containsExactly(
                    "WARNING failed in the background: saving the battery level (UncheckedIOException)");
        }
        assertThat(new AwayFile(folder.resolve("away.json"), FILES, CLOCK).periods()).containsExactly(AWAY);
    }

    @Test
    void aChangeThatCannotBeSavedIsReportedWithTheSystemsReason() throws Exception {
        Files.createDirectory(folder.resolve("battery.json"));

        try (var log = LogCapture.of(Background.class)) {
            changes.setBatteryLevel(new Percent(72));
            runTheSavingThread();

            assertThat(log.lines()).singleElement().satisfies(line -> assertThat(line)
                    .endsWith("(UncheckedIOException)").doesNotContain("battery.json"));
        }

        assertThat(unsaved).singleElement().satisfies(change -> {
            assertThat(change.kind()).isEqualTo(UnsavedChange.Kind.BATTERY_LEVEL);
            // the system's own message, which differs per system, names the file
            assertThat(change.reason(new Messages(Language.ENGLISH)))
                    .contains(folder.resolve("battery.json").toString());
        });
    }

    @Test
    void aRemovalThatCannotBeSavedIsReportedAsARemoval() throws Exception {
        var trip = new Trip(NOW.plus(Duration.ofHours(2)), NOW.plus(Duration.ofHours(12)), 300, false);
        changes.addTrip(trip);
        runTheSavingThread();
        Files.delete(folder.resolve("trips.json"));
        Files.createDirectory(folder.resolve("trips.json"));

        changes.removeTrip(trip);
        runTheSavingThread();

        assertThat(unsaved).extracting(UnsavedChange::kind).containsExactly(UnsavedChange.Kind.TRIP_REMOVAL);
    }
}
