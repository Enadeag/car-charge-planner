package nl.enadeag.carchargeplanner.engine.plan;

import java.util.List;

/**
 * The plan for the coming days, and the departures with a distance in them.
 *
 * @param days one plan for each day from today to the last day of the forecast, in date order; empty when there is no
 *     forecast
 * @param departures each departure with a distance after now and before the plan ends, in time order; possibly none
 * @param carried the announced windows that started before today and still run, such as a grid charge through the
 *     night, with only their energy still to come; possibly none
 */
public record Plan(List<DayPlan> days, List<Departure> departures, List<Window> carried) {

    /**
     * Copies the lists.
     *
     * @throws NullPointerException when a list is null or holds null
     */
    public Plan {
        days = List.copyOf(days);
        departures = List.copyOf(departures);
        carried = List.copyOf(carried);
    }

    /**
     * A plan without windows carried over from before today.
     *
     * @param days one plan for each day from today to the last day of the forecast, in date order
     * @param departures each departure with a distance after now and before the plan ends, in time order
     * @throws NullPointerException when a list is null or holds null
     */
    public Plan(List<DayPlan> days, List<Departure> departures) {
        this(days, departures, List.of());
    }
}
