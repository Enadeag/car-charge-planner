package nl.enadeag.carchargeplanner.engine.dashboard;

import java.time.Instant;
import java.util.Optional;

/**
 * The deadline of a grid advice for a departure with a distance: the level it needs must be in by then (ADR 0012).
 *
 * @param day the deadline's day, in the home's time zone, never null
 * @param by the moment, an hour before the departure, never null
 * @param kmShort how many km of the drive even the advised charge leaves short, more than 0 when it leaves more than 1
 *     percentage point short, such as when the drive needs more than a full battery; 0 otherwise
 * @param shortAfterReturn the first day after the return that needs another charge once the car is back, as the
 *     battery ends it below the minimum even with the advised charge (#624); empty when none does; never null
 */
public record Deadline(DayName day, Instant by, double kmShort, Optional<DayName> shortAfterReturn) {

    /**
     * Checks the km short.
     *
     * @throws IllegalArgumentException when the km short are negative or not finite
     */
    public Deadline {
        if (!(kmShort >= 0) || Double.isInfinite(kmShort)) {
            throw new IllegalArgumentException("the km short must be finite and 0 or more, not " + kmShort);
        }
    }
}
