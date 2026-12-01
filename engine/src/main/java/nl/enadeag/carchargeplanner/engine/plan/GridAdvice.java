package nl.enadeag.carchargeplanner.engine.plan;

import nl.enadeag.carchargeplanner.engine.config.Percent;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Advice to charge from the grid: the battery would end a day below the minimum charge level.
 *
 * @param day the day that would end furthest below the minimum, on a tie the earlier, of the days from the first that
 *     would up to the first after it that keeps nothing of an earlier charge, and up to and including the first whose
 *     driving runs the car out; an earlier day may end below the minimum too, and a later one is left to a later advice
 * @param endLevelPct the level at the end of that day without the grid charge; below 0 when the driving needs more than
 *     the battery holds
 * @param deficitPct how far that is below the minimum
 * @param energyKwh the wall-side energy to charge: what brings the end of that day up to the minimum, or less when a
 *     day whose driving runs the car out needs more than the battery can take before it, when no window can deliver
 *     what the day needs, or when the days from the window to that day would not keep all of it, as a day keeps
 *     nothing above a full battery and, with solar charging, nothing above what that charging aims at, also on the
 *     window's own day when its sun comes after the window; then as much as can be charged for that day
 * @param chargedEndLevelPct the level at the end of that day with the grid charge: the minimum, or below it when the
 *     energy is less than the day needs; 0 or below when even the charge does not keep that day from running empty
 * @param window the window to charge in, starting within the charging hours: on or before the first day that would
 *     end below the minimum when a window fits there, so it lifts that day too, otherwise on that day or a day before
 *     it; of those days on the one whose window brings the most, the latest on a tie; before its day's driving when
 *     the battery has room for the charge there, otherwise after it, starting as late as it can; for a day whose
 *     driving runs the car out, on that day itself before its driving and after its solar charging; empty when no day
 *     has room
 * @param chargeLimitPct the charge limit to set in the car or the charger, so the charge stops when the window's energy
 *     is in: the level the window starts from plus its charge, rounded up to a whole percentage; present exactly when
 *     the window is
 */
public record GridAdvice(LocalDate day, double endLevelPct, double deficitPct, double energyKwh,
        double chargedEndLevelPct, Optional<Window> window, Optional<Percent> chargeLimitPct) {

    /**
     * Checks that the charge limit goes with the window, and that the charged end level lies between the end level and
     * the minimum.
     *
     * @throws IllegalArgumentException when there is a window without a charge limit, or a charge limit without one,
     *     or when the charged end level is NaN, below the end level or above the end level plus the deficit
     */
    public GridAdvice {
        if (window.isPresent() != chargeLimitPct.isPresent()) {
            throw new IllegalArgumentException("a grid advice has a charge limit exactly when it has a window");
        }
        if (!(chargedEndLevelPct >= endLevelPct && chargedEndLevelPct <= endLevelPct + deficitPct)) {
            throw new IllegalArgumentException("the charged end level must be from the end level of " + endLevelPct
                    + "% up by at most the deficit of " + deficitPct + "%, not " + chargedEndLevelPct + "%");
        }
    }

    /**
     * Whether the battery still ends that day more than 1 percentage point below the minimum with the grid charge, as
     * the battery or the free time cannot take what the day needs; less is noise.
     *
     * @return true when the charged end level is more than 1 point below the end level plus the deficit
     */
    public boolean leavesShort() {
        return chargedEndLevelPct < endLevelPct + deficitPct - GridAdvisor.MIN_DEFICIT_PCT;
    }
}
