package nl.enadeag.carchargeplanner.engine.away;

import nl.enadeag.carchargeplanner.engine.store.FileFormat;
import nl.enadeag.carchargeplanner.engine.store.FileVersion;
import nl.enadeag.carchargeplanner.engine.store.FormatProblem;
import nl.enadeag.carchargeplanner.engine.store.Moments;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import nl.enadeag.carchargeplanner.engine.store.Stored;
import nl.enadeag.carchargeplanner.engine.store.StoredFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Turns the trips of an older version's {@code trips.json} into away periods with a distance, once (ADR 0012): a trip
 * that has not returned yet becomes an away period from its departure to its return, with its distance there and back,
 * half of it when the owner could charge at the destination; a trip made without this car is dropped, as the car stays
 * at home and charges, and so is a trip that is over, and a damaged one, such as one beyond the bounds of an away period, is left out after a copy of
 * the trips file is kept. Only once the away file holds them, and records that it does, are {@code trips.json} and
 * the trips' notices file {@code trip-notices.json} removed, so a failure keeps the trips for the next start, and a
 * trips file that could not be removed is not converted again; a start without {@code trips.json} finds nothing to
 * do.
 */
public final class TripConversion {

    /** The name of the older version's trips file in the data folder. */
    public static final String TRIPS_FILE_NAME = "trips.json";

    /** The name of the older version's file of what was told about each trip. */
    public static final String TRIP_NOTICES_FILE_NAME = "trip-notices.json";

    private static final Logger LOG = LoggerFactory.getLogger(TripConversion.class);

    private static final FileVersion VERSION = new FileVersion(1, List.of());

    /** A trip as the older version stored it, as an away period; the return of a trip is the period's end. */
    private record Trips(List<OneOffAwayPeriod> periods, int damaged) {
    }

    private final StoredFile<Trips> trips;
    private final Path notices;
    private final AwayFile away;
    private final Clock clock;

    /**
     * Makes the conversion for one data folder; nothing is read yet.
     *
     * @param dataFolder the folder that may hold {@value #TRIPS_FILE_NAME} and {@value #TRIP_NOTICES_FILE_NAME}
     * @param files how the trips file is read and removed on this platform
     * @param away the away file the trips go to
     * @param clock the time that decides which trips are over
     */
    public TripConversion(Path dataFolder, PrivateFiles files, AwayFile away, Clock clock) {
        this.trips = new StoredFile<>(dataFolder.resolve(TRIPS_FILE_NAME), new Format(), files, clock);
        this.notices = dataFolder.resolve(TRIP_NOTICES_FILE_NAME);
        this.away = away;
        this.clock = clock;
    }

    /**
     * Converts the trips file when there is one, then removes it and the trips' notices file. A trips file that cannot
     * be used, or an away file that cannot be written, leaves the trips file as it is, logged, for the next try.
     *
     * @return true when there is no trips file any more
     */
    public synchronized boolean run() {
        var stored = trips.read();
        if (stored instanceof Stored.Absent<Trips>) {
            removeNotices();
            return true;
        }
        if (!(stored instanceof Stored.Found<Trips> found)) {
            LOG.warn(trips.path() + " could not be used, so its trips are not converted to away periods yet");
            return false;
        }
        if (!away.tripsConverted() && !convert(found.value())) {
            return false;
        }
        try {
            trips.delete();
        } catch (IOException e) {
            // the away file records the conversion, so the next try only removes the file
            LOG.warn(trips.path() + " could not be removed: " + e.getMessage());
            return false;
        }
        removeNotices();
        return true;
    }

    /** Stores the trips ahead as away periods, after a copy of a trips file with damaged trips is kept. */
    private boolean convert(Trips found) {
        try {
            if (found.damaged() > 0) {
                trips.keepCopy("holds " + found.damaged() + " damaged trips, which are not converted");
            }
            var now = clock.instant();
            var ahead = found.periods().stream().filter(period -> period.end().isAfter(now)).toList();
            away.addConvertedTrips(ahead, now);
            LOG.info("converted " + ahead.size() + " trips to away periods");
            return true;
        } catch (IOException e) {
            LOG.warn("the trips could not be stored as away periods, so " + trips.path() + " is kept: "
                    + e.getMessage());
            return false;
        }
    }

    private void removeNotices() {
        try {
            Files.deleteIfExists(notices);
        } catch (IOException e) {
            LOG.warn(notices + " could not be removed: " + e.getMessage());
        }
    }

    private static final class Format implements FileFormat<Trips> {

        @Override
        public Trips read(JsonNode root) throws FormatProblem {
            var rows = VERSION.upToDate(root).path("trips");
            if (!rows.isArray()) {
                throw new FormatProblem("trips: must be a list");
            }
            var periods = new ArrayList<OneOffAwayPeriod>();
            int damaged = 0;
            for (var row : rows.values()) {
                if (notWithThisCar(row)) {
                    continue; // the car stayed at home for it, so it is not away
                }
                var found = period(row);
                if (found.isPresent()) {
                    periods.add(found.get());
                } else {
                    damaged++;
                }
            }
            return new Trips(List.copyOf(periods), damaged);
        }

        @Override
        public ObjectNode write(Trips value) {
            throw new UnsupportedOperationException("the trips file is only read, then removed");
        }

        private static boolean notWithThisCar(JsonNode row) {
            var notWithThisCar = row.path("notWithThisCar");
            return notWithThisCar.isBoolean() && notWithThisCar.booleanValue();
        }

        private static Optional<OneOffAwayPeriod> period(JsonNode row) {
            var departure = row.path("departure");
            var back = row.path("return");
            var distance = row.path("distanceKm");
            var canCharge = row.path("canChargeAtDestination");
            var notWithThisCar = row.path("notWithThisCar");
            if (!departure.isString() || !back.isString() || !distance.isNumber() || !canCharge.isBoolean()
                    || !(notWithThisCar.isMissingNode() || notWithThisCar.isBoolean())) {
                return Optional.empty();
            }
            try {
                var start = Instant.parse(departure.stringValue());
                var end = Instant.parse(back.stringValue());
                double km = canCharge.booleanValue() ? distance.doubleValue() / 2 : distance.doubleValue();
                if (!Moments.within(start) || !Moments.within(end) || !(km > 0)) {
                    return Optional.empty();
                }
                return Optional.of(new OneOffAwayPeriod(start, end, OptionalInt.of((int) Math.ceil(km))));
            } catch (DateTimeException | IllegalArgumentException ignored) {
                return Optional.empty();
            }
        }
    }
}
