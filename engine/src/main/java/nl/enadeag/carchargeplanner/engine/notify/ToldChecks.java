package nl.enadeag.carchargeplanner.engine.notify;

import nl.enadeag.carchargeplanner.engine.store.FileFormat;
import nl.enadeag.carchargeplanner.engine.store.FormatProblem;
import nl.enadeag.carchargeplanner.engine.store.Moments;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import nl.enadeag.carchargeplanner.engine.store.StoredFile;
import nl.enadeag.carchargeplanner.engine.store.StoredJson;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

/**
 * The departures the owner was asked to check the battery level for, by their start, in a file, so a restart does not
 * ask again: {@code ["2026-07-04T06:00:00Z"]}. A file that cannot be used counts as empty, and is kept as
 * {@code <name>.damaged-<time>} when the checks are saved; one that cannot be written does not stop planning, and at
 * worst the owner is asked once more after a restart.
 */
public final class ToldChecks {

    private static final Logger LOG = LoggerFactory.getLogger(ToldChecks.class);

    private final StoredFile<List<Instant>> file;

    /**
     * Makes the store; nothing is read or written yet.
     *
     * @param file the file the departures are kept in; it and its folder are made when the first one is saved
     * @param files how the file and its folders are written privately on this platform
     * @param clock the time a file that cannot be used is renamed with; never null
     */
    public ToldChecks(Path file, PrivateFiles files, Clock clock) {
        this.file = new StoredFile<>(file, new Format(), files, clock);
    }

    /**
     * The departures asked about so far.
     *
     * @return their starts; empty when there is no file or it cannot be used
     */
    List<Instant> load() {
        return file.read().orElse(List.of());
    }

    /**
     * Replaces the departures in the file; one that cannot be written is left as it is, logged, without an error.
     *
     * @param departures the starts to keep, possibly none
     */
    void save(List<Instant> departures) {
        try {
            file.write(List.copyOf(departures));
        } catch (IOException e) {
            // kept for this run all the same: at worst the owner is asked once more after a restart
            LOG.warn(file.path() + " could not be written: " + e.getMessage());
        }
    }

    private static final class Format implements FileFormat<List<Instant>> {

        @Override
        public List<Instant> read(JsonNode rows) throws FormatProblem {
            if (!rows.isArray()) {
                throw new FormatProblem("the file must hold a list of moments");
            }
            var departures = new ArrayList<Instant>();
            for (var row : rows.values()) {
                try {
                    var moment = row.isString() ? Instant.parse(row.stringValue()) : null;
                    if (moment == null || !Moments.within(moment)) {
                        throw new FormatProblem("entry " + (departures.size() + 1) + " is not a moment");
                    }
                    departures.add(moment);
                } catch (DateTimeException e) {
                    throw new FormatProblem("entry " + (departures.size() + 1) + " is not a moment");
                }
            }
            return List.copyOf(departures);
        }

        @Override
        public JsonNode write(List<Instant> departures) {
            var rows = StoredJson.array();
            departures.forEach(departure -> rows.add(departure.toString()));
            return rows;
        }
    }
}
