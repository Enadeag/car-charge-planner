package nl.enadeag.carchargeplanner.engine.store;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * The range of moments the engine reads from its files and its providers: a moment outside it is not one the owner or a
 * provider gave, and turning one near the end of what an {@link Instant} holds into a date can fail.
 */
public final class Moments {

    /** The earliest moment: a stored moment before it is not one the owner entered. */
    public static final Instant EARLIEST = Instant.EPOCH;

    /**
     * The first moment that is not allowed, so the range's end is exclusive: the start of the year 10000 in UTC, well
     * before the end of what a date can hold.
     */
    public static final Instant END = LocalDate.of(10_000, 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant();

    private Moments() {
    }

    /**
     * Whether a moment lies in the range.
     *
     * @param moment the moment, never null
     * @return true from {@link #EARLIEST} on and before {@link #END}
     */
    public static boolean within(Instant moment) {
        return !moment.isBefore(EARLIEST) && moment.isBefore(END);
    }
}
