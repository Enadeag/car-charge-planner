package nl.enadeag.carchargeplanner.engine.plan;

import nl.enadeag.carchargeplanner.engine.config.Percent;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Advice to charge from the grid: the battery would end a day below the minimum charge level, or would not hold what a
 * departure with a distance needs by its deadline.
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
 *     is in: the level the window starts from plus its charge, rounded up to a whole percentage; for a departure, what
 *     it needs plus the daily distance of the days between the window's day and the departure's, at most 100; present
 *     exactly when the window is
 * @param departure the departure with a distance whose deadline the advice is for; empty for a day's advice. For a
 *     departure's advice {@code day} is the departure's day, {@code endLevelPct} the level the car would be back with
 *     without the charge (the departure level less the drive and the daily distance of the days away), so it is below
 *     the minimum, and {@code deficitPct} how far, so the charged end level is below the minimum exactly when the
 *     battery cannot hold the drive
 * @param kmShort how many km of the departure's drive the battery cannot hold even with the charge, more than 0 when
 *     it leaves more than 1 percentage point short, as when the departure needs more than a full battery; 0 otherwise
 *     and for a day's advice
 * @param shortAfterReturn for a departure's advice, the first day after the return, before the next departure, that
 *     ends more than 1 percentage point below the minimum even with the advised charge, so it needs another charge
 *     once the car is back; that charge is advised once the departure has left (#624). Empty when there is none and
 *     for a day's advice
 */
public record GridAdvice(LocalDate day, double endLevelPct, double deficitPct, double energyKwh,
        double chargedEndLevelPct, Optional<Window> window, Optional<Percent> chargeLimitPct,
        Optional<Departure> departure, double kmShort, Optional<LocalDate> shortAfterReturn) {

    /**
     * Checks that the charge limit goes with the window, that the charged end level lies between the end level and
     * the minimum, and that only a departure's advice has km short.
     *
     * @throws IllegalArgumentException when there is a window without a charge limit, or a charge limit without one,
     *     when the charged end level is NaN, below the end level or above the end level plus the deficit, or when the
     *     km short are negative, not finite, or more than 0 without a departure, or when there is a day short after
     *     the return without a departure
     */
    public GridAdvice {
        if (!(kmShort >= 0) || Double.isInfinite(kmShort) || kmShort > 0 && departure.isEmpty()) {
            throw new IllegalArgumentException("only a departure's advice has km short, finite and 0 or more, not "
                    + kmShort);
        }
        if (shortAfterReturn.isPresent() && departure.isEmpty()) {
            throw new IllegalArgumentException("only a departure's advice has a day short after the return");
        }
        if (window.isPresent() != chargeLimitPct.isPresent()) {
            throw new IllegalArgumentException("a grid advice has a charge limit exactly when it has a window");
        }
        if (!(chargedEndLevelPct >= endLevelPct && chargedEndLevelPct <= endLevelPct + deficitPct)) {
            throw new IllegalArgumentException("the charged end level must be from the end level of " + endLevelPct
                    + "% up by at most the deficit of " + deficitPct + "%, not " + chargedEndLevelPct + "%");
        }
    }

    /**
     * A day's advice, without a departure.
     *
     * @param day the day that would end furthest below the minimum, as the record describes it
     * @param endLevelPct the level at the end of that day without the grid charge
     * @param deficitPct how far that is below the minimum
     * @param energyKwh the wall-side energy to charge
     * @param chargedEndLevelPct the level at the end of that day with the grid charge
     * @param window the window to charge in; empty when no day has room
     * @param chargeLimitPct the charge limit to set, present exactly when the window is
     * @throws IllegalArgumentException as the record's checks
     */
    public GridAdvice(LocalDate day, double endLevelPct, double deficitPct, double energyKwh,
            double chargedEndLevelPct, Optional<Window> window, Optional<Percent> chargeLimitPct) {
        this(day, endLevelPct, deficitPct, energyKwh, chargedEndLevelPct, window, chargeLimitPct, Optional.empty(), 0,
                Optional.empty());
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
