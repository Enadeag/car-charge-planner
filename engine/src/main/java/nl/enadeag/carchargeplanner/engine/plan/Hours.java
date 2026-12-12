package nl.enadeag.carchargeplanner.engine.plan;

import java.time.Duration;
import java.time.Instant;

/**
 * Time arithmetic on instants, so a daylight saving switch never changes how long something lasts. The planner and the
 * dashboard's model share it.
 */
public final class Hours {

    private static final double NANOS_PER_HOUR = 3_600e9;

    private Hours() {
    }

    /**
     * The real time between two moments.
     *
     * @param start the moment to count from
     * @param end the moment to count to, usually the later one
     * @return the hours from start to end; negative when end is before start
     */
    public static double between(Instant start, Instant end) {
        return Duration.between(start, end).toNanos() / NANOS_PER_HOUR;
    }

    static Instant earliest(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }
}
