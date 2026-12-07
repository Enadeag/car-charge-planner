package nl.enadeag.carchargeplanner.engine.plan;

import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import java.time.Duration;
import java.time.Instant;

/**
 * A departure with a distance in the plan: the start of a one-off away period with a distance (ADR 0012), which the
 * battery must hold by its deadline.
 *
 * @param away the away period, with its distance there and back
 * @param drivePct the part of the battery the drive there and back takes, with the drive surcharge, 0 or more
 * @param requiredPct the level the departure needs: the minimum charge level, the drive, and the daily distance of the
 *     days from the departure to the return; above 100 when even a full battery is not enough
 * @param levelPct the battery level at the departure in the plan, on solar power and the running windows alone
 */
public record Departure(OneOffAwayPeriod away, double drivePct, double requiredPct, Percent levelPct) {

    /** A charge for a departure is done this long before it, so an early departure still finds it done. */
    public static final Duration DONE_BEFORE = Duration.ofHours(1);

    /**
     * Checks the drive and the required level.
     *
     * @throws IllegalArgumentException when the away period has no distance, or the drive or the required level is
     *     negative, infinite or not a number
     */
    public Departure {
        if (away.distanceKm().isEmpty()) {
            throw new IllegalArgumentException("a departure is of an away period with a distance");
        }
        if (!(drivePct >= 0) || !(requiredPct >= 0) || Double.isInfinite(drivePct) || Double.isInfinite(requiredPct)) {
            throw new IllegalArgumentException("the drive and the required level must be finite and 0 or more, not "
                    + drivePct + " and " + requiredPct);
        }
    }

    /**
     * The moment the battery must hold what the departure needs: {@link #DONE_BEFORE} before it.
     *
     * @return an hour before the away period's start
     */
    public Instant deadline() {
        return away.start().minus(DONE_BEFORE);
    }
}
