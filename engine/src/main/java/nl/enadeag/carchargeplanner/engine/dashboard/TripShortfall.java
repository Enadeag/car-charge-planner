package nl.enadeag.carchargeplanner.engine.dashboard;

import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.plan.TripAdvice;

/**
 * Why the battery leaves under what a trip needs, with the levels that say it.
 *
 * @param reason why the battery leaves short, never null
 * @param departureLevelPct the battery level when the trip leaves, never null
 * @param requiredPct the battery level the trip needs at its departure, finite and above the departure level; above
 *     100 when even a full battery is not enough
 * @param minimumPct the minimum charge level, never null
 */
public record TripShortfall(TripAdvice.Shortfall reason, Percent departureLevelPct, double requiredPct,
        Percent minimumPct) {

    /**
     * Checks the required level against the departure level.
     *
     * @throws IllegalArgumentException when the required level is infinite, not a number, or not above the departure
     *     level
     */
    public TripShortfall {
        if (!(requiredPct > departureLevelPct.value()) || Double.isInfinite(requiredPct)) {
            throw new IllegalArgumentException("the required level must be finite and above the departure level of "
                    + departureLevelPct.value() + "%, not " + requiredPct + "%");
        }
    }
}
