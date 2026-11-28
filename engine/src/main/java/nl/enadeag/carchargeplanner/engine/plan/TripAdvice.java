package nl.enadeag.carchargeplanner.engine.plan;

import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.trip.Trip;
import java.util.List;
import java.util.Optional;

/**
 * What the plan does so the car can make a trip: solar power before the departure first, the grid for the rest.
 *
 * @param trip the trip
 * @param neededPct the battery level to charge to by the departure, at most 100: the minimum charge level, the trip's
 *     energy with the trip surcharge, the daily distance of the days from the departure to the return, and what the
 *     trips after it need that the time between them cannot charge
 * @param solarWindows the charge windows on solar power from now or the return of the trip before, up to the departure,
 *     in time order; possibly none
 * @param solarLevelPct the battery level at the departure on solar power alone
 * @param grid the grid charge for the rest; empty when solar power is enough, or the car is not at home before the
 *     departure
 * @param departureLevelPct the battery level at the departure with the grid charge
 * @param kmShort how many km of the trip the battery cannot hold at the departure, measured against the required
 *     level: more than 0 when the battery leaves more than 1 percentage point under it, 0 when the car can make it
 * @param returnLevelPct the battery level left on return, before the daily distance of the days the trip lasts; 0 when
 *     the car is short
 * @param requiredPct the battery level the trip itself needs at its departure: the minimum charge level, the trip's
 *     energy with the trip surcharge and the daily distance of the days from the departure to the return; finite and 0
 *     or more, above 100 when even a full battery is not enough
 * @param chargeLimitPct the charge limit to set in the car or the charger, in whole percent: the level the charge must
 *     end at, which is the needed level plus the daily distance of the days between a grid charge on an earlier day
 *     and the departure, rounded up and at most 100
 * @param shortfall why the battery leaves more than 1 percentage point under what the trip needs; empty when it does
 *     not, or when the reason is too little time to charge or the car not being at home
 */
public record TripAdvice(
        Trip trip,
        Percent neededPct,
        List<Window> solarWindows,
        Percent solarLevelPct,
        Optional<TripGridCharge> grid,
        Percent departureLevelPct,
        double kmShort,
        Percent returnLevelPct,
        double requiredPct,
        Percent chargeLimitPct,
        Optional<Shortfall> shortfall) {

    /**
     * Copies the list of solar windows and checks the required level and the reason for a shortfall.
     *
     * @throws NullPointerException when the windows are null or hold null
     * @throws IllegalArgumentException when the required level is negative, infinite or not a number, or when there is
     *     a reason for a shortfall while the car is not short
     */
    public TripAdvice {
        solarWindows = List.copyOf(solarWindows);
        if (!(requiredPct >= 0) || Double.isInfinite(requiredPct)) {
            throw new IllegalArgumentException("the required level must be finite and 0 or more, not " + requiredPct);
        }
        if (shortfall.isPresent() && !(kmShort > 0)) {
            throw new IllegalArgumentException("a reason for a shortfall needs km short, not " + kmShort + " km");
        }
    }

    /** Why the battery leaves under what a trip needs, when charging in time is not the reason. */
    public enum Shortfall {
        /** The trip needs more than a full battery: the minimum charge level, its energy and its days' driving. */
        BEYOND_A_FULL_BATTERY,
        /**
         * The daily distance alone takes more than the battery holds above the minimum charge level, so no trip fits
         * in a full battery.
         */
        DAILY_DISTANCE_BEYOND_THE_BATTERY,
        /**
         * The grid charge runs on an earlier day, and the driving of the days between it and the departure would take
         * it above a full battery.
         */
        DRIVING_AFTER_THE_CHARGE,
        /** The trip before it also charges for this one, as the time between them cannot, and uses that charge. */
        TRIP_BEFORE_USES_THE_CHARGE
    }
}
