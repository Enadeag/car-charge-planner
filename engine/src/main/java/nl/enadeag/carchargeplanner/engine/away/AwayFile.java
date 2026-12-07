package nl.enadeag.carchargeplanner.engine.away;

import nl.enadeag.carchargeplanner.engine.store.FileFormat;
import nl.enadeag.carchargeplanner.engine.store.FileVersion;
import nl.enadeag.carchargeplanner.engine.store.FormatProblem;
import nl.enadeag.carchargeplanner.engine.store.Moments;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import nl.enadeag.carchargeplanner.engine.store.Stored;
import nl.enadeag.carchargeplanner.engine.store.StoredFile;
import nl.enadeag.carchargeplanner.engine.store.StoredJson;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The away periods the owner entered by hand for specific days, in a JSON file the engine keeps:
 * {@code {"version": 1, "periods": [{"start": "2026-07-04T06:00:00Z", "end": "2026-07-04T16:00:00Z",
 * "distanceKm": 300}]}}, where a file without a version is version 1 and a period without a distance has no
 * {@code distanceKm}. A file that is missing or cannot be used holds none, and a damaged entry is left out, so a bad
 * file never stops planning; an entry that starts or ends outside the engine's {@linkplain Moments range of moments},
 * or whose distance is not a whole number of km more than 0, counts as damaged. A change drops the damaged entries
 * and logs that it did, so one bad entry never blocks the others (#534); nothing is added to or removed from a file
 * that cannot be used at all, as that would lose what it holds. The periods are kept in memory until the file changes
 * on disk. Every method may be called from any thread: a change reads, changes and writes the file as one step, so
 * two changes at the same time both count.
 */
public final class AwayFile {

    static final Duration KEEP_AFTER_END = Duration.ofDays(1);

    /** The shape this app writes, and where the migrations from older shapes go: none yet, 1 is the first. */
    private static final FileVersion VERSION = new FileVersion(1, List.of());

    private static final Logger LOG = LoggerFactory.getLogger(AwayFile.class);

    /** The periods in the file, and how many entries were left out as damaged. */
    private record Entries(List<OneOffAwayPeriod> periods, int damaged) {
    }

    private final StoredFile<Entries> file;

    /**
     * Makes the store for one file; nothing is read or written yet.
     *
     * @param path where the file is, or should be; it and its folder are made when the first period is added
     * @param files how the file and its folders are written privately on this platform
     * @param clock the time a file is renamed with when it turns out unusable while a change is written; never null
     */
    public AwayFile(Path path, PrivateFiles files, Clock clock) {
        this.file = new StoredFile<>(path, new Format(), files, clock);
    }

    /**
     * The stored periods.
     *
     * @return the periods in order of their start, each once; empty when the file is missing or cannot be used
     */
    public List<OneOffAwayPeriod> periods() {
        return file.read().orElse(new Entries(List.of(), 0)).periods();
    }

    /**
     * Stores one more period; one that is stored already is kept once. Periods that ended more than a day before now
     * are dropped at the same time.
     *
     * @param period the period to add
     * @param now the current moment, which decides which periods are old
     * @return the stored periods after the change, in order of their start
     * @throws IOException when the period starts or ends outside the engine's range of moments, so reading it back
     *     would count it as damaged, when the file could not be written, or when it exists but could not be used; it
     *     is then left as it was
     */
    public synchronized List<OneOffAwayPeriod> add(OneOffAwayPeriod period, Instant now) throws IOException {
        return addAll(List.of(period), now);
    }

    /**
     * Stores more periods in one write; one that is stored already is kept once. Periods that ended more than a day
     * before now are dropped at the same time.
     *
     * @param added the periods to add, possibly none
     * @param now the current moment, which decides which periods are old
     * @return the stored periods after the change, in order of their start
     * @throws IOException as {@link #add(OneOffAwayPeriod, Instant)}; nothing is added then
     */
    public synchronized List<OneOffAwayPeriod> addAll(List<OneOffAwayPeriod> added, Instant now) throws IOException {
        for (var period : added) {
            if (!withinRange(period.start(), period.end())) {
                throw new IOException("an away period must start at " + Moments.EARLIEST + " or later and end before "
                        + Moments.END + ", so it is not added to " + file.path());
            }
        }
        var keepFrom = now.minus(KEEP_AFTER_END);
        var periods = new ArrayList<>(storedForChange().stream()
                .filter(stored -> stored.end().isAfter(keepFrom) && !added.contains(stored))
                .toList());
        added.stream().distinct().forEach(periods::add);
        periods.sort(Comparator.comparing(OneOffAwayPeriod::start));
        file.write(new Entries(List.copyOf(periods), 0));
        return List.copyOf(periods);
    }

    /**
     * Forgets one period.
     *
     * @param period the period to remove; one that is not stored changes nothing
     * @return the stored periods after the change, in order of their start
     * @throws IOException when the file could not be written, or it exists but could not be used; it is then left as
     *     it was
     */
    public synchronized List<OneOffAwayPeriod> remove(OneOffAwayPeriod period) throws IOException {
        var periods = storedForChange().stream().filter(stored -> !stored.equals(period)).toList();
        file.write(new Entries(periods, 0));
        return periods;
    }

    /** Whether a period from start to end lies within the engine's range of moments, as a stored period must. */
    private static boolean withinRange(Instant start, Instant end) {
        return Moments.within(start) && Moments.within(end);
    }

    /**
     * The stored periods to write back: without the damaged entries, which the write drops, as they would otherwise
     * block every change (#534); none when there is no file.
     */
    private List<OneOffAwayPeriod> storedForChange() throws IOException {
        var stored = file.read();
        if (stored instanceof Stored.Absent<?>) {
            return List.of();
        } else if (stored instanceof Stored.Unusable<Entries> unusable) {
            throw new IOException(
                    file.path() + " could not be read, so it is left as it is: " + unusable.detail());
        } else if (stored instanceof Stored.Found<Entries> found) {
            if (found.value().damaged() > 0) {
                LOG.warn(file.path() + " held " + found.value().damaged()
                        + " damaged entries, which this change leaves out");
            }
            return found.value().periods();
        } else {
            throw new IllegalStateException("unknown kind of stored value: " + stored);
        }
    }

    private static final class Format implements FileFormat<Entries> {

        @Override
        public Entries read(JsonNode root) throws FormatProblem {
            var rows = VERSION.upToDate(root).path("periods");
            if (!rows.isArray()) {
                throw new FormatProblem("periods: must be a list");
            }
            var periods = new ArrayList<OneOffAwayPeriod>();
            int damaged = 0;
            for (var row : rows.values()) {
                var found = period(row);
                if (found.isEmpty()) {
                    damaged++;
                } else if (!periods.contains(found.get())) {
                    periods.add(found.get());
                }
            }
            periods.sort(Comparator.comparing(OneOffAwayPeriod::start));
            return new Entries(List.copyOf(periods), damaged);
        }

        @Override
        public ObjectNode write(Entries entries) {
            var body = StoredJson.object();
            var rows = body.putArray("periods");
            entries.periods().forEach(period -> {
                var row = rows.addObject()
                        .put("start", period.start().toString())
                        .put("end", period.end().toString());
                period.distanceKm().ifPresent(km -> row.put("distanceKm", km));
            });
            return VERSION.stamped(body);
        }

        private static Optional<OneOffAwayPeriod> period(JsonNode row) {
            var start = row.path("start");
            var end = row.path("end");
            var distance = row.path("distanceKm");
            if (!start.isString() || !end.isString()
                    || !(distance.isMissingNode() || distance.isIntegralNumber() && distance.canConvertToInt())) {
                return Optional.empty();
            }
            try {
                var from = Instant.parse(start.stringValue());
                var to = Instant.parse(end.stringValue());
                if (!withinRange(from, to)) {
                    return Optional.empty();
                }
                var km = distance.isMissingNode() ? OptionalInt.empty() : OptionalInt.of(distance.intValue());
                return Optional.of(new OneOffAwayPeriod(from, to, km));
            } catch (DateTimeException | IllegalArgumentException ignored) {
                return Optional.empty();
            }
        }
    }
}
