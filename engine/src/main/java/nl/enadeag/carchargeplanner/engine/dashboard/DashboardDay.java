package nl.enadeag.carchargeplanner.engine.dashboard;

import nl.enadeag.carchargeplanner.engine.plan.Window;
import java.util.List;
import java.util.Optional;

/**
 * One day of the plan as the dashboard shows it, in the home's time zone.
 *
 * @param name how the day is named, never null; it also holds the day's date, in the home's time zone
 * @param main the day's first charge window with its figures; never null, empty when the day has none, as there is
 *     too little solar power while the car is home
 * @param later the day's other charge windows, in time order; never null, empty when it has one or none
 * @param chart the day's expected solar power, the baseload and the charge windows, never null
 */
public record DashboardDay(DayName name, Optional<MainCharge> main, List<Window> later, DayChart chart) {

    /**
     * Keeps a copy of the later windows and checks that they come with a main one.
     *
     * @throws IllegalArgumentException when the day has later windows without a main one
     */
    public DashboardDay {
        later = List.copyOf(later);
        if (main.isEmpty() && !later.isEmpty()) {
            throw new IllegalArgumentException("a day without a main window has no later ones, not " + later);
        }
    }
}
