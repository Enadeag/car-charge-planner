package nl.enadeag.carchargeplanner.engine.plan;

import java.util.List;

/**
 * The plan for the coming days, and what it does for each trip in them.
 *
 * @param days one plan for each day from today to the last day of the forecast, in date order; empty when there is no
 *     forecast
 * @param trips the advice for each trip that departs after now and before the forecast ends, in order of departure;
 *     possibly none
 * @param carried the announced windows that started before today and still run, such as a grid charge through the
 *     night, with only their energy still to come; possibly none
 */
public record Plan(List<DayPlan> days, List<TripAdvice> trips, List<Window> carried) {

    /**
     * Copies the lists.
     *
     * @throws NullPointerException when a list is null or holds null
     */
    public Plan {
        days = List.copyOf(days);
        trips = List.copyOf(trips);
        carried = List.copyOf(carried);
    }

    /**
     * A plan without windows carried over from before today.
     *
     * @param days one plan for each day from today to the last day of the forecast, in date order; empty when there
     *     is no forecast
     * @param trips the advice for each trip that departs after now and before the forecast ends, in order of
     *     departure; possibly none
     * @throws NullPointerException when a list is null or holds null
     */
    public Plan(List<DayPlan> days, List<TripAdvice> trips) {
        this(days, trips, List.of());
    }
}
